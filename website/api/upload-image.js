import crypto from 'node:crypto';

export const config = {
  api: {
    bodyParser: false,
  },
};

const MAX_BYTES = 5 * 1024 * 1024; // 5 MB safety limit

async function readRawBody(req) {
  const chunks = [];
  let total = 0;
  for await (const chunk of req) {
    total += chunk.length;
    if (total > MAX_BYTES) {
      throw new Error('Image payload exceeds 5 MB limit');
    }
    chunks.push(chunk);
  }
  return Buffer.concat(chunks);
}

export default async function handler(req, res) {
  res.setHeader('Access-Control-Allow-Origin', '*');
  res.setHeader('Access-Control-Allow-Methods', 'POST, OPTIONS');
  res.setHeader('Access-Control-Allow-Headers', 'Content-Type, X-File-Name');

  if (req.method === 'OPTIONS') {
    return res.status(204).end();
  }

  if (req.method !== 'POST') {
    return res.status(405).json({ error: 'Method not allowed' });
  }

  const keyId = (process.env.B2_KEY_ID || '').trim();
  const appKey = (process.env.B2_APP_KEY || '').trim();
  const bucketId = (process.env.B2_BUCKET_ID || '').trim();
  const bucketName = (process.env.B2_BUCKET_NAME || '').trim();

  if (!keyId || !appKey || !bucketId || !bucketName) {
    return res.status(500).json({ error: 'Backblaze B2 environment variables not configured on Vercel' });
  }

  try {
    const buffer = await readRawBody(req);
    if (!buffer.length) {
      return res.status(400).json({ error: 'Empty image body' });
    }

    const rawName = String(req.headers['x-file-name'] || `scan_${Date.now()}.jpg`);
    const safeName = rawName.replace(/[^a-zA-Z0-9._/-]/g, '_').replace(/^\/+/, '');
    const objectKey = safeName.startsWith('scans/') ? safeName : `scans/${safeName}`;

    // 1. Authorize with Backblaze B2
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

    // 2. Get Upload URL for Bucket
    const urlResp = await fetch(`${authData.apiUrl}/b2api/v2/b2_get_upload_url`, {
      method: 'POST',
      headers: {
        Authorization: authData.authorizationToken,
        'Content-Type': 'application/json',
      },
      body: JSON.stringify({ bucketId }),
    });

    if (!urlResp.ok) {
      const errText = await urlResp.text();
      return res.status(502).json({ error: 'B2 get_upload_url failed', detail: errText });
    }
    const uploadInfo = await urlResp.json();

    // 3. Upload Image Binary to Backblaze B2
    const sha1 = crypto.createHash('sha1').update(buffer).digest('hex');
    const contentType = req.headers['content-type'] || 'image/jpeg';

    const putResp = await fetch(uploadInfo.uploadUrl, {
      method: 'POST',
      headers: {
        Authorization: uploadInfo.authorizationToken,
        'X-Bz-File-Name': encodeURIComponent(objectKey).replace(/%2F/g, '/'),
        'Content-Type': contentType,
        'Content-Length': String(buffer.length),
        'X-Bz-Content-Sha1': sha1,
      },
      body: buffer,
    });

    if (!putResp.ok) {
      const errText = await putResp.text();
      return res.status(502).json({ error: 'B2 file upload failed', detail: errText });
    }

    const uploaded = await putResp.json();
    const host = req.headers['x-forwarded-host'] || req.headers.host || 'fasaldrishti-ai.vercel.app';
    const proto = req.headers['x-forwarded-proto'] || 'https';
    const publicUrl = process.env.B2_PUBLIC_BASE_URL
      ? `${process.env.B2_PUBLIC_BASE_URL.replace(/\/+$/, '')}/file/${bucketName}/${uploaded.fileName}`
      : `${proto}://${host}/api/image?file=${encodeURIComponent(uploaded.fileName)}`;

    return res.status(200).json({
      success: true,
      url: publicUrl,
      fileId: uploaded.fileId,
      fileName: uploaded.fileName,
      sizeBytes: Number(uploaded.contentLength || buffer.length),
    });
  } catch (err) {
    return res.status(500).json({ error: err.message || 'Upload failed' });
  }
}
