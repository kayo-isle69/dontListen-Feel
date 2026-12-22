import { AuthError, requireAuth } from '../lib/auth.mjs';
import { getSql, readJsonBody, sendJson } from '../lib/db.mjs';
import { normalizeUsername } from '../lib/taste.mjs';
import { ensureUserRow } from './me.js';

export default async function handler(req, res) {
  try {
    const auth = await requireAuth(req);
    const sql = getSql();
    await ensureUserRow(sql, auth);

    if (req.method === 'GET') {
      const url = new URL(req.url, 'https://localhost');
      const raw = url.searchParams.get('check') || '';
      const normalized = normalizeUsername(raw);
      if (!normalized) {
        return sendJson(res, 400, {
          available: false,
          error: 'Username must be 3-24 characters using letters, numbers, or underscores.',
        });
      }
      const rows = await sql`
        SELECT firebase_uid FROM users WHERE LOWER(username) = ${normalized} LIMIT 1
      `;
      const available = rows.length === 0 || rows[0].firebase_uid === auth.uid;
      return sendJson(res, 200, { username: normalized, available });
    }

    if (req.method === 'POST') {
      const body = await readJsonBody(req);
      const normalized = normalizeUsername(body?.username);
      if (!normalized) {
        return sendJson(res, 400, {
          error: 'Username must be 3-24 characters (a-z, 0-9, _).',
        });
      }

      const existing = await sql`
        SELECT firebase_uid FROM users WHERE LOWER(username) = ${normalized} LIMIT 1
      `;
      if (existing.length > 0 && existing[0].firebase_uid !== auth.uid) {
        return sendJson(res, 409, { error: 'That username is already taken.' });
      }

      await sql`
        UPDATE users
        SET username = ${normalized}, updated_at = NOW()
        WHERE firebase_uid = ${auth.uid}
      `;

      return sendJson(res, 200, { ok: true, username: normalized });
    }

    return sendJson(res, 405, { error: 'Method not allowed' });
  } catch (err) {
    if (err instanceof AuthError) {
      return sendJson(res, err.status, { error: err.message });
    }
    if (err?.code === '23505') {
      return sendJson(res, 409, { error: 'That username is already taken.' });
    }
    console.error('/api/username failed:', err);
    return sendJson(res, 500, { error: 'Internal server error' });
  }
}
