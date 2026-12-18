export default async function handler(req, res) {
  res.setHeader('Access-Control-Allow-Origin', '*');
  res.setHeader('Access-Control-Allow-Methods', 'GET, OPTIONS');

  if (req.method === 'OPTIONS') {
    return res.status(204).end();
  }

  if (req.method !== 'GET') {
    return res.status(405).json({ error: 'Method not allowed' });
  }

  const keyId = (process.env.B2_KEY_ID || '').trim();
  const appKey = (process.env.B2_APP_KEY || '').trim();
  const bucketName = (process.env.B2_BUCKET_NAME || '').trim();

  if (!keyId || !appKey || !bucketName) {
    return res.status(500).json({ error: 'Backblaze B2 environment variables not configured' });
  }

  const rawFile = Array.isArray(req.query?.file) ? req.query.file[0] : req.query?.file;
  const fileName = String(rawFile || '').replace(/^\/+/, '');

  if (!fileName || !fileName.startsWith('scans/') || fileName.includes('..')) {
    return res.status(400).json({ error: 'Invalid file path' });
  }

  try {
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

    const encodedPath = fileName.split('/').map(encodeURIComponent).join('/');
    const fileUrl = `${authData.downloadUrl}/file/${encodeURIComponent(bucketName)}/${encodedPath}`;

    const fileResp = await fetch(fileUrl, {
      method: 'GET',
      headers: { Authorization: authData.authorizationToken },
    });

    if (!fileResp.ok) {
      return res.status(fileResp.status).json({ error: 'Image fetch failed' });
    }

    const contentType = fileResp.headers.get('content-type') || 'image/jpeg';
    const arrayBuffer = await fileResp.arrayBuffer();

    res.setHeader('Content-Type', contentType);
    res.setHeader('Cache-Control', 'public, max-age=31536000, immutable');
    return res.status(200).send(Buffer.from(arrayBuffer));
  } catch (err) {
    return res.status(500).json({ error: err.message || 'Image proxy failed' });
  }
}
