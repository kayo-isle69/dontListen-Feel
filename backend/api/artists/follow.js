import { AuthError, requireAuth } from '../../lib/auth.mjs';
import { getSql, readJsonBody, sendJson } from '../../lib/db.mjs';
import { mergeTasteProfile, normalizeArtistKey } from '../../lib/taste.mjs';
import { ensureUserRow } from '../me.js';

export default async function handler(req, res) {
  if (req.method !== 'POST') {
    return sendJson(res, 405, { error: 'Method not allowed' });
  }

  try {
    const auth = await requireAuth(req);
    const body = await readJsonBody(req);
    const name = String(body?.artistName || '').trim();
    const key = normalizeArtistKey(name);
    const artworkUrl = body?.artworkUrl ? String(body.artworkUrl) : null;
    const follow = body?.follow !== false;

    if (!key) {
      return sendJson(res, 400, { error: 'artistName is required' });
    }

    const sql = getSql();
    await ensureUserRow(sql, auth);

    if (follow) {
      await sql`
        INSERT INTO followed_artists (firebase_uid, artist_key, artist_name, artwork_url)
        VALUES (${auth.uid}, ${key}, ${name}, ${artworkUrl})
        ON CONFLICT (firebase_uid, artist_key) DO UPDATE SET
          artist_name = EXCLUDED.artist_name,
          artwork_url = COALESCE(EXCLUDED.artwork_url, followed_artists.artwork_url),
          followed_at = NOW()
      `;

      const [existing] = await sql`
        SELECT favorite_genres, favorite_artists, themes, moods, listening_personality,
               total_listening_ms, signal_count
        FROM taste_profiles
        WHERE firebase_uid = ${auth.uid}
      `;
      const merged = mergeTasteProfile(existing, [{ eventType: 'follow', artist: name, artworkUrl }]);
      await sql`
        UPDATE taste_profiles
        SET favorite_artists = ${JSON.stringify(merged.favoriteArtists)}::jsonb,
            signal_count = ${merged.signalCount},
            updated_at = NOW()
        WHERE firebase_uid = ${auth.uid}
      `;
    } else {
      await sql`
        DELETE FROM followed_artists
        WHERE firebase_uid = ${auth.uid} AND artist_key = ${key}
      `;
    }

    return sendJson(res, 200, { ok: true, artistKey: key, followed: follow });
  } catch (err) {
    if (err instanceof AuthError) {
      return sendJson(res, err.status, { error: err.message });
    }
    console.error('POST /api/artists/follow failed:', err);
    return sendJson(res, 500, { error: 'Internal server error' });
  }
}
