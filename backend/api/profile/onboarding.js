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
    const genres = Array.isArray(body?.genres) ? body.genres.slice(0, 15) : [];
    const artists = Array.isArray(body?.artists) ? body.artists.slice(0, 20) : [];
    const sql = getSql();

    await ensureUserRow(sql, auth);

    const [existing] = await sql`
      SELECT favorite_genres, favorite_artists, themes, moods, listening_personality,
             total_listening_ms, signal_count
      FROM taste_profiles
      WHERE firebase_uid = ${auth.uid}
    `;

    const events = [
      ...genres.map((g) => ({ eventType: 'onboarding', genre: String(g) })),
      ...artists.map((a) => ({
        eventType: 'onboarding',
        artist: typeof a === 'string' ? a : a?.name,
        artworkUrl: typeof a === 'object' ? a?.artworkUrl || null : null,
      })),
    ];

    const merged = mergeTasteProfile(existing, events);

    await sql`
      UPDATE taste_profiles
      SET favorite_genres = ${JSON.stringify(merged.favoriteGenres)}::jsonb,
          favorite_artists = ${JSON.stringify(merged.favoriteArtists)}::jsonb,
          themes = ${JSON.stringify(merged.themes)}::jsonb,
          moods = ${JSON.stringify(merged.moods)}::jsonb,
          listening_personality = ${merged.listeningPersonality},
          total_listening_ms = ${merged.totalListeningMs},
          signal_count = ${merged.signalCount},
          updated_at = NOW()
      WHERE firebase_uid = ${auth.uid}
    `;

    for (const a of artists) {
      const name = (typeof a === 'string' ? a : a?.name || '').trim();
      const artworkUrl = typeof a === 'object' ? a?.artworkUrl || null : null;
      const key = normalizeArtistKey(name);
      if (!key) continue;
      await sql`
        INSERT INTO followed_artists (firebase_uid, artist_key, artist_name, artwork_url)
        VALUES (${auth.uid}, ${key}, ${name}, ${artworkUrl})
        ON CONFLICT (firebase_uid, artist_key) DO UPDATE SET
          artwork_url = COALESCE(EXCLUDED.artwork_url, followed_artists.artwork_url)
      `;
    }

    await sql`
      UPDATE users
      SET onboarding_completed = TRUE, updated_at = NOW()
      WHERE firebase_uid = ${auth.uid}
    `;

    return sendJson(res, 200, { ok: true, tasteProfile: merged });
  } catch (err) {
    if (err instanceof AuthError) {
      return sendJson(res, err.status, { error: err.message });
    }
    console.error('POST /api/profile/onboarding failed:', err);
    return sendJson(res, 500, { error: 'Internal server error' });
  }
}
