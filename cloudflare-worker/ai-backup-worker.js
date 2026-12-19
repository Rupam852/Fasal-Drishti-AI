/**
 * Fasal Drishti AI — Serverless AI Data Backup Worker (Cloudflare Workers)
 *
 * Stores ONLY structured JSON text backups (AI Tool Reports, Chat Sessions text, Farm Reminders)
 * in a Layerbase Cloud MongoDB-compatible Document DB with a strict 20 MB per-user quota.
 *
 * Required Secrets / Vars (configure via `wrangler secret put` or Cloudflare Dashboard):
 *   - LAYERBASE_API_KEY     (Secret)  Layerbase database API key (sk_...)
 *   - LAYERBASE_QUERY_URL   (Var)     https://cedar.cloud.layerbase.dev/v1/databases/<db-id>/query
 *   - SUPABASE_URL          (Var)     https://<project>.supabase.co
 *   - SUPABASE_ANON_KEY     (Var)     Supabase anon/publishable key (for JWT verification)
 *
 * Routes:
 *   GET    /ai-backup/quota    -> { usedBytes, maxBytes, updatedAt, counts }
 *   POST   /ai-backup/sync     -> saves full JSON snapshot (enforces 20 MB limit)
 *   GET    /ai-backup/restore  -> returns saved JSON snapshot
 *   DELETE /ai-backup/clear    -> deletes only the authenticated user's cloud backup
 */

const COLLECTION = "ai_data_backups";
const MAX_AI_BACKUP_BYTES = 20 * 1024 * 1024; // 20 MB hard per-user limit
const QUERY_TIMEOUT_MS = 12_000;

const CORS_HEADERS = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Methods": "GET, POST, DELETE, OPTIONS",
  "Access-Control-Allow-Headers": "Authorization, Content-Type",
};

function jsonResponse(data, status = 200) {
  return new Response(JSON.stringify(data), {
    status,
    headers: {
      "Content-Type": "application/json",
      ...CORS_HEADERS,
    },
  });
}

async function verifySupabaseUser(request, env) {
  const authHeader = request.headers.get("Authorization") || "";
  if (!authHeader.startsWith("Bearer ")) {
    return null;
  }
  const token = authHeader.slice(7).trim();
  if (!token) return null;

  const supabaseUrl = (env.SUPABASE_URL || "").replace(/\/+$/, "");
  const anonKey = env.SUPABASE_ANON_KEY || "";
  if (!supabaseUrl || !anonKey) {
    throw new Error("Worker auth env vars not configured");
  }

  const res = await fetch(`${supabaseUrl}/auth/v1/user`, {
    headers: {
      Authorization: `Bearer ${token}`,
      apikey: anonKey,
    },
  });

  if (!res.ok) return null;
  const user = await res.json();
  return user && user.id ? user : null;
}

async function runLayerbaseCommand(env, commandObj, attempt = 1) {
  const url = env.LAYERBASE_QUERY_URL;
  const apiKey = env.LAYERBASE_API_KEY;
  if (!url || !apiKey) {
    throw new Error("Layerbase env vars not configured");
  }

  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(), QUERY_TIMEOUT_MS);

  try {
    const res = await fetch(url, {
      method: "POST",
      headers: {
        Authorization: `Bearer ${apiKey}`,
        "Content-Type": "application/json",
      },
      body: JSON.stringify({ query: JSON.stringify(commandObj) }),
      signal: controller.signal,
    });

    if (!res.ok) {
      // Cold-start wake-up retry once on transient 5xx
      if (attempt < 2 && res.status >= 500) {
        await new Promise((r) => setTimeout(r, 600));
        return runLayerbaseCommand(env, commandObj, attempt + 1);
      }
      const errText = await res.text();
      throw new Error(`Layerbase HTTP ${res.status}: ${errText}`);
    }

    return await res.json();
  } catch (err) {
    // Retry once on abort / cold-start network hiccup
    if (attempt < 2) {
      await new Promise((r) => setTimeout(r, 600));
      return runLayerbaseCommand(env, commandObj, attempt + 1);
    }
    throw err;
  } finally {
    clearTimeout(timer);
  }
}

function extractFirstDoc(result) {
  const rows = result && Array.isArray(result.rows) ? result.rows : [];
  if (rows.length === 0) return null;
  const doc = rows[0];
  if (doc && doc.error) {
    throw new Error(String(doc.error));
  }
  return doc;
}

function byteLengthUtf8(str) {
  return new TextEncoder().encode(str).length;
}

export default {
  async fetch(request, env) {
    if (request.method === "OPTIONS") {
      return new Response(null, { status: 204, headers: CORS_HEADERS });
    }

    const url = new URL(request.url);
    const path = url.pathname.replace(/\/+$/, "");

    if (path === "/health") {
      return jsonResponse({ ok: true, maxBytes: MAX_AI_BACKUP_BYTES });
    }

    if (!path.startsWith("/ai-backup/")) {
      return jsonResponse({ error: "Not found" }, 404);
    }

    let user;
    try {
      user = await verifySupabaseUser(request, env);
    } catch (err) {
      return jsonResponse({ error: err.message || "Auth configuration error" }, 500);
    }

    if (!user) {
      return jsonResponse({ error: "Unauthorized" }, 401);
    }

    const userId = String(user.id);

    try {
      // GET /ai-backup/quota
      if (request.method === "GET" && path === "/ai-backup/quota") {
        const res = await runLayerbaseCommand(env, {
          find: COLLECTION,
          filter: { user_id: userId },
          projection: {
            _id: 0,
            user_id: 1,
            size_bytes: 1,
            updated_at: 1,
            counts: 1,
          },
          limit: 1,
        });
        const doc = extractFirstDoc(res);
        return jsonResponse({
          usedBytes: doc && typeof doc.size_bytes === "number" ? doc.size_bytes : 0,
          maxBytes: MAX_AI_BACKUP_BYTES,
          updatedAt: doc && doc.updated_at ? doc.updated_at : 0,
          counts: (doc && doc.counts) || { toolReports: 0, chatMessages: 0, reminders: 0 },
        });
      }

      // POST /ai-backup/sync
      if (request.method === "POST" && path === "/ai-backup/sync") {
        const rawBody = await request.text();
        const sizeBytes = byteLengthUtf8(rawBody);

        if (sizeBytes > MAX_AI_BACKUP_BYTES) {
          return jsonResponse(
            {
              error: "QUOTA_EXCEEDED",
              message: "20 MB AI Data Backup limit reached. Clear old tool reports or chats to free space.",
              usedBytes: sizeBytes,
              maxBytes: MAX_AI_BACKUP_BYTES,
            },
            413
          );
        }

        let payload;
        try {
          payload = JSON.parse(rawBody);
        } catch {
          return jsonResponse({ error: "Invalid JSON payload" }, 400);
        }

        const toolReports = Array.isArray(payload.toolReports) ? payload.toolReports : [];
        const chatSessions = payload.chatSessions && typeof payload.chatSessions === "object" ? payload.chatSessions : {};
        const reminders = Array.isArray(payload.reminders) ? payload.reminders : [];

        const chatMessagesCount = Object.values(chatSessions).reduce(
          (sum, list) => sum + (Array.isArray(list) ? list.length : 0),
          0
        );

        const now = Date.now();
        const doc = {
          user_id: userId,
          tool_reports: toolReports,
          chat_sessions: chatSessions,
          reminders,
          counts: {
            toolReports: toolReports.length,
            chatMessages: chatMessagesCount,
            reminders: reminders.length,
          },
          size_bytes: sizeBytes,
          updated_at: now,
        };

        await runLayerbaseCommand(env, {
          update: COLLECTION,
          updates: [
            {
              q: { user_id: userId },
              u: { $set: doc },
              upsert: true,
              multi: false,
            },
          ],
        });

        return jsonResponse({
          ok: true,
          usedBytes: sizeBytes,
          maxBytes: MAX_AI_BACKUP_BYTES,
          updatedAt: now,
          counts: doc.counts,
        });
      }

      // GET /ai-backup/restore
      if (request.method === "GET" && path === "/ai-backup/restore") {
        const res = await runLayerbaseCommand(env, {
          find: COLLECTION,
          filter: { user_id: userId },
          projection: { _id: 0 },
          limit: 1,
        });
        const doc = extractFirstDoc(res);
        if (!doc) {
          return jsonResponse({
            found: false,
            toolReports: [],
            chatSessions: {},
            reminders: [],
            usedBytes: 0,
            maxBytes: MAX_AI_BACKUP_BYTES,
            updatedAt: 0,
          });
        }
        return jsonResponse({
          found: true,
          toolReports: Array.isArray(doc.tool_reports) ? doc.tool_reports : [],
          chatSessions: doc.chat_sessions || {},
          reminders: Array.isArray(doc.reminders) ? doc.reminders : [],
          usedBytes: doc.size_bytes || 0,
          maxBytes: MAX_AI_BACKUP_BYTES,
          updatedAt: doc.updated_at || 0,
          counts: doc.counts || { toolReports: 0, chatMessages: 0, reminders: 0 },
        });
      }

      // DELETE /ai-backup/clear
      if (request.method === "DELETE" && path === "/ai-backup/clear") {
        await runLayerbaseCommand(env, {
          delete: COLLECTION,
          deletes: [
            {
              q: { user_id: userId },
              limit: 0,
            },
          ],
        });
        return jsonResponse({
          ok: true,
          usedBytes: 0,
          maxBytes: MAX_AI_BACKUP_BYTES,
        });
      }

      return jsonResponse({ error: "Method not allowed" }, 405);
    } catch (err) {
      return jsonResponse(
        { error: "BACKUP_ERROR", message: err && err.message ? err.message : "Database error" },
        502
      );
    }
  },
};
