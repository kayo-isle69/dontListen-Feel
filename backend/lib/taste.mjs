const USERNAME_REGEX = /^[a-z0-9_]{3,24}$/;

const EVENT_WEIGHTS = {
  play: 2.0,
  repeat: 3.5,
  like: 4.5,
  follow: 5.0,
  search: 1.8,
  import: 2.5,
  onboarding: 6.0,
  skip: -1.5,
};

const GENRE_THEME_MAP = {
  'hip-hop': ['Urban Pulse', 'Late Night'],
  rap: ['Urban Pulse', 'High Energy'],
  rnb: ['Velvet Nights', 'Soulful'],
  'r&b': ['Velvet Nights', 'Soulful'],
  pop: ['Mainstream Glow', 'Feel Good'],
  indie: ['Dreamscape', 'Alt Indie'],
  rock: ['Electric Drive', 'Raw Energy'],
  electronic: ['Neon Club', 'After Hours'],
  house: ['Neon Club', 'Groove'],
  lofi: ['Midnight Study', 'Chill Flow'],
  'lo-fi': ['Midnight Study', 'Chill Flow'],
  afrobeats: ['Sunlit Groove', 'Feel Good'],
  latin: ['Warm Rhythm', 'Dancefloor'],
  jazz: ['Warm Vinyl', 'Midnight Lounge'],
  classical: ['Cinematic Calm', 'Deep Focus'],
  kpop: ['High Gloss', 'Upbeat'],
  'k-pop': ['High Gloss', 'Upbeat'],
  arab: ['Desert Soul', 'Melodic'],
  arabic: ['Desert Soul', 'Melodic'],
  rai: ['North African Groove', 'Emotional'],
  country: ['Open Road', 'Storyteller'],
  metal: ['Heavy Voltage', 'Adrenaline'],
  soul: ['Velvet Nights', 'Heartfelt'],
  chill: ['Soft Horizon', 'Calm'],
};

const GENRE_MOOD_MAP = {
  'hip-hop': 'Confident',
  rap: 'Hype',
  rnb: 'Smooth',
  'r&b': 'Smooth',
  pop: 'Upbeat',
  indie: 'Dreamy',
  rock: 'Energetic',
  electronic: 'Euphoric',
  lofi: 'Chill',
  'lo-fi': 'Chill',
  afrobeats: 'Groovy',
  latin: 'Vibrant',
  jazz: 'Mellow',
  classical: 'Focused',
  soul: 'Emotional',
  arab: 'Passionate',
  arabic: 'Passionate',
  rai: 'Nostalgic',
  chill: 'Relaxed',
};

export function normalizeUsername(raw) {
  if (typeof raw !== 'string') return null;
  const cleaned = raw.trim().replace(/^@+/, '').toLowerCase();
  return USERNAME_REGEX.test(cleaned) ? cleaned : null;
}

export function normalizeArtistKey(name) {
  return String(name || '').trim().toLowerCase().replace(/\s+/g, ' ');
}

function toScoreMap(items = []) {
  const map = new Map();
  if (!Array.isArray(items)) return map;
  for (const item of items) {
    if (!item || typeof item.name !== 'string') continue;
    const name = item.name.trim();
    if (!name) continue;
    const key = name.toLowerCase();
    const prev = map.get(key);
    const score = Number(item.score) || 0;
    map.set(key, {
      name: prev?.name || name,
      score: Math.max(0, (prev?.score || 0) + score),
      artworkUrl: item.artworkUrl || prev?.artworkUrl || null,
    });
  }
  return map;
}

function addWeighted(map, rawName, delta, artworkUrl = null) {
  const name = typeof rawName === 'string' ? rawName.trim() : '';
  if (!name || name.toLowerCase() === 'unknown artist') return;
  const key = name.toLowerCase();
  const prev = map.get(key);
  const nextScore = Math.max(0, (prev?.score || 0) + delta);
  if (nextScore <= 0.05) {
    map.delete(key);
    return;
  }
  map.set(key, {
    name: prev?.name || name,
    score: Number(nextScore.toFixed(2)),
    artworkUrl: artworkUrl || prev?.artworkUrl || null,
  });
}

function rankEntries(map, limit = 16, includeArtwork = false) {
  return Array.from(map.values())
    .sort((a, b) => b.score - a.score)
    .slice(0, limit)
    .map((entry) =>
      includeArtwork
        ? { name: entry.name, score: entry.score, artworkUrl: entry.artworkUrl || null }
        : { name: entry.name, score: entry.score }
    );
}

export function deriveListeningPersonality({ genres, artists, totalListeningMs, repeatRatio, skipRatio }) {
  const topGenre = genres[0]?.name?.toLowerCase() || '';
  const artistCount = artists.length;
  const hours = totalListeningMs / 3_600_000;

  if (repeatRatio >= 0.25) return 'Obsessive Repeater';
  if (skipRatio >= 0.35 && artistCount >= 8) return 'Restless Crate Digger';
  if (topGenre.includes('lo-fi') || topGenre.includes('lofi') || topGenre.includes('chill') || topGenre.includes('jazz')) {
    return 'Midnight Atmospherist';
  }
  if (topGenre.includes('hip') || topGenre.includes('rap') || topGenre.includes('afro')) {
    return 'Rhythm Chaser';
  }
  if (topGenre.includes('indie') || topGenre.includes('alt') || topGenre.includes('rock')) {
    return 'Vibe Curator';
  }
  if (hours >= 5 && artistCount >= 10) return 'Deep Feel Collector';
  if (artistCount >= 5) return 'Genre Hopper';
  return 'Sound Explorer';
}

export function mergeTasteProfile(current, events = []) {
  const genreMap = toScoreMap(current?.favorite_genres || current?.favoriteGenres || []);
  const artistMap = toScoreMap(current?.favorite_artists || current?.favoriteArtists || []);
  const themeMap = toScoreMap(current?.themes || []);
  const moodMap = toScoreMap(current?.moods || []);

  // Mild time-decay on existing scores when fresh signals arrive so taste evolves smoothly
  if (events.length > 0) {
    for (const m of [genreMap, artistMap, themeMap, moodMap]) {
      for (const [k, v] of m.entries()) {
        v.score = Number((v.score * 0.96).toFixed(2));
        if (v.score <= 0.05) m.delete(k);
      }
    }
  }

  let addedDurationMs = 0;
  let repeatCount = 0;
  let skipCount = 0;
  let playCount = 0;

  for (const ev of events) {
    if (!ev || typeof ev !== 'object') continue;
    const type = String(ev.eventType || ev.event_type || 'play').toLowerCase();
    const weight = EVENT_WEIGHTS[type] ?? 1.0;
    const durationMs = Math.max(0, Number(ev.durationMs ?? ev.duration_ms ?? 0) || 0);
    if (type === 'play' || type === 'repeat') {
      addedDurationMs += Math.min(durationMs, 1_800_000);
      playCount += 1;
    }
    if (type === 'repeat') repeatCount += 1;
    if (type === 'skip') skipCount += 1;

    // Bonus weight for longer listening time on a track
    const timeBoost = durationMs >= 120_000 ? 1.35 : durationMs >= 45_000 ? 1.1 : 1.0;
    const effectiveWeight = weight * (weight > 0 ? timeBoost : 1.0);

    if (ev.artist) {
      addWeighted(artistMap, ev.artist, effectiveWeight, ev.artworkUrl || ev.artwork_url || null);
    }
    if (ev.genre) {
      addWeighted(genreMap, ev.genre, effectiveWeight);
      const gk = String(ev.genre).trim().toLowerCase();
      for (const theme of GENRE_THEME_MAP[gk] || []) {
        addWeighted(themeMap, theme, Math.max(0.5, effectiveWeight * 0.65));
      }
      const mappedMood = GENRE_MOOD_MAP[gk];
      if (mappedMood) {
        addWeighted(moodMap, mappedMood, Math.max(0.5, effectiveWeight * 0.7));
      }
    }
    if (ev.mood) {
      addWeighted(moodMap, ev.mood, effectiveWeight * 0.9);
    }
    if (ev.theme) {
      addWeighted(themeMap, ev.theme, effectiveWeight * 0.9);
    }
  }

  const favoriteGenres = rankEntries(genreMap, 12, false);
  const favoriteArtists = rankEntries(artistMap, 20, true);
  const themes = rankEntries(themeMap, 10, false);
  const moods = rankEntries(moodMap, 10, false);

  const totalListeningMs = Number(current?.total_listening_ms || current?.totalListeningMs || 0) + addedDurationMs;
  const signalCount = Number(current?.signal_count || current?.signalCount || 0) + events.length;
  const denom = Math.max(1, playCount + skipCount);
  const listeningPersonality = deriveListeningPersonality({
    genres: favoriteGenres,
    artists: favoriteArtists,
    totalListeningMs,
    repeatRatio: repeatCount / denom,
    skipRatio: skipCount / denom,
  });

  return {
    favoriteGenres,
    favoriteArtists,
    themes,
    moods,
    listeningPersonality,
    totalListeningMs,
    signalCount,
  };
}
