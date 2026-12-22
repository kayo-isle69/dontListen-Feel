CREATE TABLE IF NOT EXISTS users (
  firebase_uid TEXT PRIMARY KEY,
  username TEXT UNIQUE,
  display_name TEXT,
  email TEXT,
  photo_url TEXT,
  onboarding_completed BOOLEAN NOT NULL DEFAULT FALSE,
  created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
  updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS taste_profiles (
  firebase_uid TEXT PRIMARY KEY REFERENCES users(firebase_uid) ON DELETE CASCADE,
  favorite_genres JSONB NOT NULL DEFAULT '[]'::jsonb,
  favorite_artists JSONB NOT NULL DEFAULT '[]'::jsonb,
  themes JSONB NOT NULL DEFAULT '[]'::jsonb,
  moods JSONB NOT NULL DEFAULT '[]'::jsonb,
  listening_personality TEXT NOT NULL DEFAULT 'Sound Explorer',
  total_listening_ms BIGINT NOT NULL DEFAULT 0,
  signal_count INT NOT NULL DEFAULT 0,
  updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS followed_artists (
  firebase_uid TEXT NOT NULL REFERENCES users(firebase_uid) ON DELETE CASCADE,
  artist_key TEXT NOT NULL,
  artist_name TEXT NOT NULL,
  artwork_url TEXT,
  followed_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
  PRIMARY KEY (firebase_uid, artist_key)
);

CREATE TABLE IF NOT EXISTS taste_events (
  id BIGSERIAL PRIMARY KEY,
  firebase_uid TEXT NOT NULL REFERENCES users(firebase_uid) ON DELETE CASCADE,
  event_type TEXT NOT NULL,
  artist TEXT,
  title TEXT,
  genre TEXT,
  mood TEXT,
  duration_ms BIGINT NOT NULL DEFAULT 0,
  created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_taste_events_uid_time
  ON taste_events (firebase_uid, created_at DESC);
