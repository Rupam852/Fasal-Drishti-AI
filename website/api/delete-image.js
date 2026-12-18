export default async function handler(req, res) {
  res.setHeader('Access-Control-Allow-Origin', '*');
  res.setHeader('Access-Control-Allow-Methods', 'POST, OPTIONS');
  res.setHeader('Access-Control-Allow-Headers', 'Content-Type');

  if (req.method === 'OPTIONS') {
    return res.status(204).end();
  }

  if (req.method !== 'POST') {
    return res.status(405).json({ error: 'Method not allowed' });
  }

  const keyId = (process.env.B2_KEY_ID || '').trim();
  const appKey = (process.env.B2_APP_KEY || '').trim();

  if (!keyId || !appKey) {
    return res.status(500).json({ error: 'Backblaze B2 environment variables not configured' });
  }

  try {
    const body = typeof req.body === 'string' ? JSON.parse(req.body) : (req.body || {});
    const fileId = String(body.fileId || '').trim();
    const rawName = String(body.fileName || '').replace(/^\/+/, '').trim();

    if (!fileId || !rawName || !rawName.startsWith('scans/') || rawName.includes('..')) {
      return res.status(400).json({ error: 'Valid fileId and scans/ fileName are required' });
    }

    const basicAuth = Buffer.from(`${keyId}:${appKey}`).toString('base64');
    const authResp = await fetch('https://api.backblazeb2.com/b2api/v2/b2_authorize_account', {
      method: 'GET',
      headers: { Authorization: `Basic ${basicAuth}` },
    });

    if (!authResp.ok) {
      const errText = await authResp.text();
      return res.status(502).json({ error: 'B2 auth failed', detail: errText });
    }
    const authData = await authResp.json();

    const delResp = await fetch(`${authData.apiUrl}/b2api/v2/b2_delete_file_version`, {
      method: 'POST',
      headers: {
        Authorization: authData.authorizationToken,
        'Content-Type': 'application/json',
      },
      body: JSON.stringify({ fileId, fileName: rawName }),
    });

    if (!delResp.ok) {
      const errText = await delResp.text();
      // Treat already-deleted file as success so client cleanup doesn't get stuck
      if (delResp.status === 400 && errText.includes('file_not_present')) {
        return res.status(200).json({ success: true, alreadyDeleted: true });
      }
      return res.status(502).json({ error: 'B2 delete failed', detail: errText });
    }

    return res.status(200).json({ success: true });
  } catch (err) {
    return res.status(500).json({ error: err.message || 'Delete failed' });
  }
}
