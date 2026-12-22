import { sendJson } from '../lib/db.mjs';

export default async function handler(req, res) {
  return sendJson(res, 200, {
    ok: true,
    service: 'lets-vibe-api',
    timestamp: new Date().toISOString(),
  });
}
