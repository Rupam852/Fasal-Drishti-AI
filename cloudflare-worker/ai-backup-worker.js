/**
 * Fasal Drishti AI — Serverless AI Data Backup Worker (Cloudflare Workers)
 *
 * Stores structured JSON text backups (AI Tool Reports, Chat Sessions text, Farm Reminders)
 * in a Layerbase Cloud MongoDB-compatible Document DB with a strict 20 MB per-user quota.
 *
 * IMPORTANT: Layerbase's HTTP `/query` console enforces a 10,240-char max query length.
 * To support full backups up to 20 MB reliably with zero failures, this Worker splits
 * each user's JSON snapshot into compact 5,500-char UTF-8-safe Base64 chunks stored as
 * separate documents under the user's `user_id`, indexed by a tiny `meta` document.
 *
 * Required Secrets / Vars (configure via Cloudflare Dashboard or `wrangler secret put`):
 *   - LAYERBASE_API_KEY     (Secret)  Layerbase database API key (sk_...)
 *   - LAYERBASE_QUERY_URL   (Var)     https://cedar.cloud.layerbase.dev/v1/databases/<db-id>/query
 *   - SUPABASE_URL          (Var)     https://<project>.supabase.co
 *   - SUPABASE_ANON_KEY     (Var)     Supabase anon/publishable key (for JWT / user verification)
 *
 * Routes:
 *   GET    /health             -> { ok, maxBytes, chunkSize }
 *   POST   /ai/proxy           -> authenticated Default AI proxy (Gemini, Groq, Cloudflare AI, NVIDIA NIM)
 *   POST   /ai/diagnostic      -> authenticated Default AI health check (returns latency & status)
 *   GET    /ai-backup/quota    -> { usedBytes, maxBytes, updatedAt, counts }
 *   POST   /ai-backup/sync     -> saves full JSON snapshot in safe chunks (enforces 20 MB limit)
 *   GET    /ai-backup/restore  -> reassembles and returns saved JSON snapshot
 *   DELETE /ai-backup/clear    -> deletes only the authenticated user's meta + chunk docs
 */

const COLLECTION = "ai_data_backups";
const MAX_AI_BACKUP_BYTES = 20 * 1024 * 1024; // 20 MB hard per-user limit
const CHUNK_CHARS = 5_500; // Stays comfortably under Layerbase's 10,240-char query limit
const QUERY_TIMEOUT_MS = 20_000;

const CORS_HEADERS = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Methods": "GET, POST, DELETE, OPTIONS",
  "Access-Control-Allow-Headers": "Authorization, Content-Type, X-User-Id",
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

function byteLengthUtf8(str) {
  return new TextEncoder().encode(str).length;
}

function utf8ToBase64(str) {
  const bytes = new TextEncoder().encode(str);
  let binary = "";
  const step = 0x8000;
  for (let i = 0; i < bytes.length; i += step) {
    binary += String.fromCharCode.apply(null, bytes.subarray(i, i + step));
  }
  return btoa(binary);
}

function base64ToUtf8(b64) {
  const binary = atob(b64);
  const bytes = new Uint8Array(binary.length);
  for (let i = 0; i < binary.length; i++) {
    bytes[i] = binary.charCodeAt(i);
  }
  return new TextDecoder().decode(bytes);
}

async function verifySupabaseUser(request, env) {
  const supabaseUrl = (env.SUPABASE_URL || "").replace(/\/+$/, "");
  const anonKey = env.SUPABASE_ANON_KEY || "";
  if (!supabaseUrl || !anonKey) {
    throw new Error("Worker auth env vars not configured");
  }

  // 1. Preferred: Verify Supabase OAuth JWT access token when provided
  const authHeader = request.headers.get("Authorization") || "";
  if (authHeader.startsWith("Bearer ")) {
    const token = authHeader.slice(7).trim();
    if (token) {
      const res = await fetch(`${supabaseUrl}/auth/v1/user`, {
        headers: {
          Authorization: `Bearer ${token}`,
          apikey: anonKey,
        },
      });
      if (res.ok) {
        const user = await res.json();
        if (user && user.id) return user;
      }
    }
  }

  // 2. Native Google Sign-In fallback: verify X-User-Id exists in Supabase public.users
  const fallbackUserId = (request.headers.get("X-User-Id") || "").trim();
  if (fallbackUserId && /^[a-zA-Z0-9._:@-]{4,128}$/.test(fallbackUserId)) {
    const encoded = encodeURIComponent(fallbackUserId);
    const res = await fetch(`${supabaseUrl}/rest/v1/users?id=eq.${encoded}&select=id&limit=1`, {
      headers: {
        apikey: anonKey,
        Authorization: `Bearer ${anonKey}`,
      },
    });
    if (res.ok) {
      const rows = await res.json();
      if (Array.isArray(rows) && rows.length > 0 && rows[0].id) {
        return { id: String(rows[0].id) };
      }
    }
  }

  return null;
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
      if (attempt < 2 && res.status >= 500) {
        await new Promise((r) => setTimeout(r, 700));
        return runLayerbaseCommand(env, commandObj, attempt + 1);
      }
      const errText = await res.text();
      throw new Error(`Layerbase HTTP ${res.status}: ${errText}`);
    }

    return await res.json();
  } catch (err) {
    if (attempt < 2 && (!err.message || !err.message.includes("Layerbase HTTP 4"))) {
      await new Promise((r) => setTimeout(r, 700));
      return runLayerbaseCommand(env, commandObj, attempt + 1);
    }
    throw err;
  } finally {
    clearTimeout(timer);
  }
}

function extractRows(result) {
  const rows = result && Array.isArray(result.rows) ? result.rows : [];
  if (rows.length > 0 && rows[0] && rows[0].error) {
    throw new Error(String(rows[0].error));
  }
  return rows;
}

const DEFAULT_AI_MODELS = {
  gemini: "gemini-3.5-flash-lite",
  groq: "qwen/qwen3.8-27b",
  cloudflare: "@cf/meta/llama-4-scout-17b-16e-instruct",
  nvidia: "nvidia/nemotron-3.5-super-vl-120b-a12b",
};

async function forwardAiProviderCall(env, provider, requestedModel, payload) {
  const p = String(provider || "").toLowerCase().trim();
  const model = (requestedModel && String(requestedModel).trim()) || DEFAULT_AI_MODELS[p];
  if (!model) {
    return { status: 400, body: JSON.stringify({ error: `Unsupported AI provider: ${provider}` }) };
  }

  let upstreamUrl = "";
  const headers = { "Content-Type": "application/json" };
  let upstreamPayload = payload && typeof payload === "object" ? { ...payload } : {};

  if (p === "gemini") {
    const key = (env.GEMINI_API_KEY || "").trim();
    if (!key) return { status: 503, body: JSON.stringify({ error: "GEMINI_API_KEY not configured on Worker" }) };
    const safeModel = model.replace(/[^a-zA-Z0-9._-]/g, "");
    upstreamUrl = `https://generativelanguage.googleapis.com/v1beta/models/${safeModel}:generateContent?key=${encodeURIComponent(key)}`;
  } else if (p === "groq") {
    const key = (env.GROQ_API_KEY || "").trim();
    if (!key) return { status: 503, body: JSON.stringify({ error: "GROQ_API_KEY not configured on Worker" }) };
    upstreamUrl = "https://api.groq.com/openai/v1/chat/completions";
    headers["Authorization"] = `Bearer ${key}`;
    if (!upstreamPayload.model) upstreamPayload.model = model;
  } else if (p === "cloudflare") {
    const accountId = (env.CF_ACCOUNT_ID || "").trim();
    const token = (env.CF_API_TOKEN || "").trim();
    if (!accountId || !token) return { status: 503, body: JSON.stringify({ error: "CF_ACCOUNT_ID / CF_API_TOKEN not configured on Worker" }) };
    const cleanModel = model.startsWith("@") ? model : `@cf/meta/llama-4-scout-17b-16e-instruct`;
    upstreamUrl = `https://api.cloudflare.com/client/v4/accounts/${encodeURIComponent(accountId)}/ai/run/${cleanModel}`;
    headers["Authorization"] = `Bearer ${token}`;
  } else if (p === "nvidia") {
    const key = (env.NVIDIA_API_KEY || "").trim();
    if (!key) return { status: 503, body: JSON.stringify({ error: "NVIDIA_API_KEY not configured on Worker" }) };
    upstreamUrl = "https://integrate.api.nvidia.com/v1/chat/completions";
    headers["Authorization"] = `Bearer ${key}`;
    if (!upstreamPayload.model) upstreamPayload.model = model;
  } else {
    return { status: 400, body: JSON.stringify({ error: `Unsupported AI provider: ${provider}` }) };
  }

  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(), 35_000);
  try {
    const res = await fetch(upstreamUrl, {
      method: "POST",
      headers,
      body: JSON.stringify(upstreamPayload),
      signal: controller.signal,
    });
    const text = await res.text();
    return { status: res.status, body: text };
  } finally {
    clearTimeout(timer);
  }
}

export default {
  async fetch(request, env) {
    if (request.method === "OPTIONS") {
      return new Response(null, { status: 204, headers: CORS_HEADERS });
    }

    const url = new URL(request.url);
    const path = url.pathname.replace(/\/+$/, "");

    if (path === "/health") {
      return jsonResponse({ ok: true, maxBytes: MAX_AI_BACKUP_BYTES, chunkChars: CHUNK_CHARS });
    }

    if (!path.startsWith("/ai-backup/") && path !== "/ai/proxy" && path !== "/ai/diagnostic") {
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
      // POST /ai/proxy — forwards Default Mode AI calls using Worker Secrets
      if (request.method === "POST" && path === "/ai/proxy") {
        const body = await request.json();
        const provider = body && body.provider;
        const model = body && body.model;
        const payload = body && body.payload;
        if (!provider || !payload) {
          return jsonResponse({ error: "Missing provider or payload" }, 400);
        }
        const upstream = await forwardAiProviderCall(env, provider, model, payload);
        return new Response(upstream.body, {
          status: upstream.status,
          headers: {
            "Content-Type": "application/json",
            ...CORS_HEADERS,
          },
        });
      }

      // POST /ai/diagnostic — tests Default Mode providers using Worker Secrets
      if (request.method === "POST" && path === "/ai/diagnostic") {
        const body = await request.json();
        const p = String((body && body.provider) || "").toLowerCase().trim();
        const model = (body && body.model) || DEFAULT_AI_MODELS[p] || "";
        const start = Date.now();
        let testPayload = {};
        if (p === "gemini") {
          testPayload = { contents: [{ parts: [{ text: "Reply with OK only." }] }] };
        } else if (p === "cloudflare") {
          testPayload = { messages: [{ role: "user", content: "Reply with OK only." }], max_tokens: 15 };
        } else {
          testPayload = {
            model,
            messages: [{ role: "user", content: "Reply with OK only." }],
            max_tokens: 20,
          };
        }
        const upstream = await forwardAiProviderCall(env, p, model, testPayload);
        const latencyMs = Date.now() - start;
        const ok =
          upstream.status >= 200 &&
          upstream.status < 300 &&
          (upstream.body.includes("candidates") ||
            upstream.body.includes("choices") ||
            upstream.body.includes('"success":true'));
        let message = ok ? `Active via Worker Proxy (${latencyMs} ms)` : `HTTP ${upstream.status}`;
        if (!ok) {
          try {
            const parsed = JSON.parse(upstream.body);
            message =
              (parsed.error && (parsed.error.message || parsed.error)) ||
              parsed.detail ||
              parsed.message ||
              message;
          } catch (_) {}
        }
        return jsonResponse({ ok, provider: p, model, latencyMs, message: String(message) }, 200);
      }

      // GET /ai-backup/quota
      if (request.method === "GET" && path === "/ai-backup/quota") {
        // Check new chunked meta doc first, then legacy single doc
        const metaRes = await runLayerbaseCommand(env, {
          find: COLLECTION,
          filter: { user_id: userId, kind: "meta" },
          projection: { _id: 0, size_bytes: 1, updated_at: 1, counts: 1 },
          limit: 1,
        });
        let doc = extractRows(metaRes)[0] || null;

        if (!doc) {
          const legacyRes = await runLayerbaseCommand(env, {
            find: COLLECTION,
            filter: { user_id: userId },
            projection: { _id: 0, size_bytes: 1, updated_at: 1, counts: 1, kind: 1 },
            limit: 1,
          });
          const cand = extractRows(legacyRes)[0] || null;
          if (cand && cand.kind !== "chunk") doc = cand;
        }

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
        const chatSessions =
          payload.chatSessions && typeof payload.chatSessions === "object" ? payload.chatSessions : {};
        const reminders = Array.isArray(payload.reminders) ? payload.reminders : [];

        const chatMessagesCount = Object.values(chatSessions).reduce(
          (sum, list) => sum + (Array.isArray(list) ? list.length : 0),
          0
        );
        const counts = {
          toolReports: toolReports.length,
          chatMessages: chatMessagesCount,
          reminders: reminders.length,
        };

        const canonicalJson = JSON.stringify({ toolReports, chatSessions, reminders });
        const b64 = utf8ToBase64(canonicalJson);
        const version = `${Date.now()}-${Math.random().toString(36).slice(2, 8)}`;
        // Batch 2 x 4,500-char chunks per Layerbase call to stay under both 10,240 query char limit and Worker subrequest limit
        const SAFE_CHUNK_CHARS = 4500;
        const safeChunkList = [];
        for (let i = 0; i < b64.length; i += SAFE_CHUNK_CHARS) {
          safeChunkList.push(b64.slice(i, i + SAFE_CHUNK_CHARS));
        }

        for (let i = 0; i < safeChunkList.length; i += 2) {
          const updates = [];
          for (let j = i; j < Math.min(i + 2, safeChunkList.length); j++) {
            updates.push({
              q: { user_id: userId, kind: "chunk", version, idx: j },
              u: {
                $set: {
                  user_id: userId,
                  kind: "chunk",
                  version,
                  idx: j,
                  data: safeChunkList[j],
                },
              },
              upsert: true,
              multi: false,
            });
          }
          await runLayerbaseCommand(env, {
            update: COLLECTION,
            updates,
          });
        }

        // Write tiny metadata doc after all chunks succeed so restore sees a complete snapshot
        const now = Date.now();
        await runLayerbaseCommand(env, {
          update: COLLECTION,
          updates: [
            {
              q: { user_id: userId, kind: "meta" },
              u: {
                $set: {
                  user_id: userId,
                  kind: "meta",
                  version,
                  chunks: safeChunkList.length,
                  size_bytes: sizeBytes,
                  updated_at: now,
                  counts,
                },
              },
              upsert: true,
              multi: false,
            },
          ],
        });

        // Clean up older chunk versions and legacy unversioned docs after meta commit
        await runLayerbaseCommand(env, {
          delete: COLLECTION,
          deletes: [{ q: { user_id: userId, version: { $ne: version } }, limit: 0 }],
        });

        return jsonResponse({
          ok: true,
          usedBytes: sizeBytes,
          maxBytes: MAX_AI_BACKUP_BYTES,
          updatedAt: now,
          counts,
          chunks: safeChunkList.length,
        });
      }

      // GET /ai-backup/restore
      if (request.method === "GET" && path === "/ai-backup/restore") {
        const metaRes = await runLayerbaseCommand(env, {
          find: COLLECTION,
          filter: { user_id: userId, kind: "meta" },
          projection: { _id: 0 },
          limit: 1,
        });
        const meta = extractRows(metaRes)[0] || null;

        if (meta && typeof meta.chunks === "number") {
          const totalChunks = meta.chunks;
          let fullB64 = "";
          if (totalChunks > 0) {
            const chunkFilter = meta.version
              ? { user_id: userId, kind: "chunk", version: meta.version }
              : { user_id: userId, kind: "chunk" };
            const chunksRes = await runLayerbaseCommand(env, {
              find: COLLECTION,
              filter: chunkFilter,
              projection: { _id: 0, idx: 1, data: 1 },
              sort: { idx: 1 },
              limit: Math.max(totalChunks + 10, 50),
            });
            const rows = extractRows(chunksRes).sort((a, b) => (a.idx || 0) - (b.idx || 0));
            if (rows.length !== totalChunks) {
              return jsonResponse(
                { error: `Incomplete backup snapshot (${rows.length}/${totalChunks} chunks)` },
                500
              );
            }
            for (const row of rows) {
              if (typeof row.data === "string") fullB64 += row.data;
            }
          }
          const decoded = fullB64 ? JSON.parse(base64ToUtf8(fullB64)) : {};
          return jsonResponse({
            found: true,
            toolReports: Array.isArray(decoded.toolReports) ? decoded.toolReports : [],
            chatSessions: decoded.chatSessions || {},
            reminders: Array.isArray(decoded.reminders) ? decoded.reminders : [],
            usedBytes: meta.size_bytes || 0,
            maxBytes: MAX_AI_BACKUP_BYTES,
            updatedAt: meta.updated_at || 0,
            counts: meta.counts || { toolReports: 0, chatMessages: 0, reminders: 0 },
          });
        }

        // Legacy single-document fallback (for any small backup saved before chunking)
        const legacyRes = await runLayerbaseCommand(env, {
          find: COLLECTION,
          filter: { user_id: userId },
          projection: { _id: 0 },
          limit: 1,
        });
        const doc = extractRows(legacyRes)[0] || null;
        if (!doc || doc.kind === "chunk") {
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
          deletes: [{ q: { user_id: userId }, limit: 0 }],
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
