import { AuthError, requireAuth } from '../../lib/auth.mjs';
import { getSql, readJsonBody, sendJson } from '../../lib/db.mjs';
import { mergeTasteProfile } from '../../lib/taste.mjs';
import { ensureUserRow } from '../me.js';

export default async function handler(req, res) {
  if (req.method !== 'POST') {
    return sendJson(res, 405, { error: 'Method not allowed' });
  }

  try {
    const auth = await requireAuth(req);
    const body = await readJsonBody(req);
    const events = Array.isArray(body?.events) ? body.events.slice(0, 100) : [];
    const sql = getSql();

    await ensureUserRow(sql, auth);

    const [existing] = await sql`
      SELECT favorite_genres, favorite_artists, themes, moods, listening_personality,
             total_listening_ms, signal_count
      FROM taste_profiles
      WHERE firebase_uid = ${auth.uid}
    `;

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

    for (const ev of events.slice(0, 30)) {
      const type = String(ev?.eventType || 'play').slice(0, 24);
      const artist = ev?.artist ? String(ev.artist).slice(0, 160) : null;
      const title = ev?.title ? String(ev.title).slice(0, 200) : null;
      const genre = ev?.genre ? String(ev.genre).slice(0, 80) : null;
      const mood = ev?.mood ? String(ev.mood).slice(0, 80) : null;
      const durationMs = Math.max(0, Math.min(Number(ev?.durationMs || 0) || 0, 3_600_000));
      await sql`
        INSERT INTO taste_events (firebase_uid, event_type, artist, title, genre, mood, duration_ms)
        VALUES (${auth.uid}, ${type}, ${artist}, ${title}, ${genre}, ${mood}, ${durationMs})
      `;
    }

    return sendJson(res, 200, { ok: true, tasteProfile: merged });
  } catch (err) {
    if (err instanceof AuthError) {
      return sendJson(res, err.status, { error: err.message });
    }
    console.error('POST /api/taste/sync failed:', err);
    return sendJson(res, 500, { error: 'Internal server error' });
  }
}
