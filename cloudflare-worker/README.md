# Fasal Drishti AI — 20 MB AI Data Backup Worker

Serverless Cloudflare Worker that securely stores per-user structured JSON backups (AI Tool Reports, AI Chat History text, Farm Reminders) in Layerbase Cloud with a hard **20 MB per-user limit**.

## 1. Deploy (1-time)
```bash
cd cloudflare-worker
npx wrangler login
npx wrangler secret put LAYERBASE_API_KEY
npx wrangler secret put SUPABASE_URL
npx wrangler secret put SUPABASE_ANON_KEY
npx wrangler deploy
```

## 2. Connect to Android App
Copy the deployed Worker URL (e.g. `https://fasal-drishti-ai-backup.<your-subdomain>.workers.dev`) and set it inside **Settings → Cloud Backup → AI Data Backup Endpoint** (or pass it in `BuildConfig` / `CloudBackupPreferences`).

## Routes
- `GET /health`
- `GET /ai-backup/quota`
- `POST /ai-backup/sync` *(max 20 MB per user)*
- `GET /ai-backup/restore`
- `DELETE /ai-backup/clear`
