const fs = require('fs');
const path = require('path');
const crypto = require('crypto');

const uploadsDir = path.join(__dirname, '..', '..', 'uploads');
if (!fs.existsSync(uploadsDir)) fs.mkdirSync(uploadsDir, { recursive: true });

const ALLOWED_EXTS = new Set([
  '.png', '.jpg', '.jpeg', '.webp', '.gif',
  '.pdf', '.txt', '.zip',
  '.webm', '.ogg', '.m4a', '.mp3', '.wav', '.aac',
]);
const IMAGE_EXTS = new Set(['.png', '.jpg', '.jpeg', '.webp', '.gif']);
const AUDIO_EXTS = new Set(['.webm', '.ogg', '.m4a', '.mp3', '.wav', '.aac']);

function isCloudinaryEnabled() {
  return Boolean(
    process.env.CLOUDINARY_CLOUD_NAME &&
      process.env.CLOUDINARY_API_KEY &&
      process.env.CLOUDINARY_API_SECRET
  );
}

async function uploadToCloudinary({ dataUri, resourceType, ext, fileName }) {
  const cloudName = process.env.CLOUDINARY_CLOUD_NAME.trim();
  const apiKey = process.env.CLOUDINARY_API_KEY.trim();
  const apiSecret = process.env.CLOUDINARY_API_SECRET.trim();
  const folder = (process.env.CLOUDINARY_FOLDER || 'pulselink').trim();
  const timestamp = Math.floor(Date.now() / 1000);
  // Deterministic unique public_id avoids collisions & broken Unicode/space URLs
  const uniqueId = crypto.randomUUID();
  const publicId = resourceType === 'raw' ? `${uniqueId}${ext}` : uniqueId;

  // Signature parameters MUST be sorted alphabetically
  const toSign = `folder=${folder}&public_id=${publicId}&timestamp=${timestamp}${apiSecret}`;
  const signature = crypto.createHash('sha1').update(toSign).digest('hex');

  const form = new FormData();
  form.append('file', dataUri);
  form.append('api_key', apiKey);
  form.append('timestamp', String(timestamp));
  form.append('folder', folder);
  form.append('public_id', publicId);
  form.append('signature', signature);

  const endpoint = `https://api.cloudinary.com/v1_1/${encodeURIComponent(cloudName)}/${resourceType}/upload`;
  const res = await fetch(endpoint, { method: 'POST', body: form });
  const data = await res.json().catch(() => ({}));
  if (!res.ok || !data.secure_url) {
    throw new Error(data?.error?.message || `Cloudinary HTTP ${res.status} (${fileName})`);
  }
  return data.secure_url;
}

const MIME_BY_EXT = {
  '.png': 'image/png',
  '.jpg': 'image/jpeg',
  '.jpeg': 'image/jpeg',
  '.webp': 'image/webp',
  '.gif': 'image/gif',
  '.webm': 'audio/webm',
  '.ogg': 'audio/ogg',
  '.m4a': 'audio/mp4',
  '.mp3': 'audio/mpeg',
  '.wav': 'audio/wav',
  '.aac': 'audio/aac',
  '.pdf': 'application/pdf',
  '.txt': 'text/plain',
  '.zip': 'application/zip',
};

const MediaController = {
  uploadsDir,
  async upload(req, res) {
    try {
      const { fileName, base64 } = req.body || {};
      if (!base64 || !fileName) {
        return res.status(400).json({ error: 'Fayl ma’lumoti yetishmayapti' });
      }
      const safeOriginalName = path.basename(String(fileName)).trim();
      const ext = path.extname(safeOriginalName).toLowerCase();
      if (!ALLOWED_EXTS.has(ext)) {
        return res.status(400).json({
          error: 'Ruxsat etilmagan fayl turi. Faqat PNG, JPG, WEBP, GIF, PDF, TXT, ZIP, WEBM, OGG, M4A, MP3, WAV, AAC yuklash mumkin.',
        });
      }

      const rawBase64 = String(base64);
      const cleanBase64 = rawBase64.includes(',') ? rawBase64.split(',')[1] : rawBase64;
      const buffer = Buffer.from(cleanBase64, 'base64');
      if (buffer.length === 0) {
        return res.status(400).json({ error: 'Bo‘sh fayl yuklab bo‘lmaydi' });
      }
      if (buffer.length > 5 * 1024 * 1024) {
        return res.status(413).json({ error: 'Fayl hajmi 5 MB dan oshmasligi kerak' });
      }

      const mediaType = IMAGE_EXTS.has(ext)
        ? 'image'
        : AUDIO_EXTS.has(ext)
        ? 'audio'
        : 'file';

      if (isCloudinaryEnabled()) {
        // Cloudinary stores audio files under resource_type "video"
        const resourceType =
          mediaType === 'image' ? 'image' : mediaType === 'audio' ? 'video' : 'raw';
        const dataUri = rawBase64.startsWith('data:')
          ? rawBase64
          : `data:${MIME_BY_EXT[ext] || 'application/octet-stream'};base64,${cleanBase64}`;

        const secureUrl = await uploadToCloudinary({
          dataUri,
          resourceType,
          ext,
          fileName: safeOriginalName,
        });
        return res.status(201).json({
          url: secureUrl,
          type: mediaType,
          fileName: safeOriginalName,
          size: buffer.length,
          storage: 'cloudinary',
        });
      }

      // Fallback: local disk (uploads/)
      const storedName = `${crypto.randomUUID()}${ext}`;
      fs.writeFileSync(path.join(uploadsDir, storedName), buffer);
      return res.status(201).json({
        url: `/uploads/${storedName}`,
        type: mediaType,
        fileName: safeOriginalName,
        size: buffer.length,
        storage: 'local',
      });
    } catch (err) {
      return res.status(500).json({ error: 'Fayl yuklashda xatolik: ' + err.message });
    }
  },
};

module.exports = { MediaController };
