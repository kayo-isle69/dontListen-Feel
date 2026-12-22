import { AuthError, requireAuth } from '../lib/auth.mjs';
import { getSql, sendJson } from '../lib/db.mjs';

export async function ensureUserRow(sql, auth) {
  await sql`
    INSERT INTO users (firebase_uid, display_name, email, photo_url)
    VALUES (${auth.uid}, ${auth.name}, ${auth.email}, ${auth.picture})
    ON CONFLICT (firebase_uid) DO UPDATE SET
      display_name = COALESCE(EXCLUDED.display_name, users.display_name),
      email = COALESCE(EXCLUDED.email, users.email),
      photo_url = COALESCE(EXCLUDED.photo_url, users.photo_url),
      updated_at = NOW()
  `;

  await sql`
    INSERT INTO taste_profiles (firebase_uid)
    VALUES (${auth.uid})
    ON CONFLICT (firebase_uid) DO NOTHING
  `;
}

export default async function handler(req, res) {
  if (req.method !== 'GET') {
    return sendJson(res, 405, { error: 'Method not allowed' });
  }

  try {
    const auth = await requireAuth(req);
    const sql = getSql();
    await ensureUserRow(sql, auth);

    const [user] = await sql`
      SELECT firebase_uid, username, display_name, email, photo_url, onboarding_completed, created_at
      FROM users
      WHERE firebase_uid = ${auth.uid}
    `;

    const [profile] = await sql`
      SELECT favorite_genres, favorite_artists, themes, moods, listening_personality,
             total_listening_ms, signal_count, updated_at
      FROM taste_profiles
      WHERE firebase_uid = ${auth.uid}
    `;

    const followedArtists = await sql`
      SELECT artist_key, artist_name, artwork_url, followed_at
      FROM followed_artists
      WHERE firebase_uid = ${auth.uid}
      ORDER BY followed_at DESC
    `;

    return sendJson(res, 200, {
      user: {
        uid: user.firebase_uid,
        username: user.username,
        displayName: user.display_name,
        email: user.email,
        photoUrl: user.photo_url,
        onboardingCompleted: Boolean(user.onboarding_completed),
      },
      tasteProfile: {
        favoriteGenres: profile?.favorite_genres || [],
        favoriteArtists: profile?.favorite_artists || [],
        themes: profile?.themes || [],
        moods: profile?.moods || [],
        listeningPersonality: profile?.listening_personality || 'Sound Explorer',
        totalListeningMs: Number(profile?.total_listening_ms || 0),
        signalCount: Number(profile?.signal_count || 0),
      },
      followedArtists: followedArtists.map((a) => ({
        artistKey: a.artist_key,
        name: a.artist_name,
        artworkUrl: a.artwork_url,
      })),
    });
  } catch (err) {
    if (err instanceof AuthError) {
      return sendJson(res, err.status, { error: err.message });
    }
    console.error('GET /api/me failed:', err);
    return sendJson(res, 500, { error: 'Internal server error' });
  }
}
