import test from 'node:test';
import assert from 'node:assert/strict';
import { generateKeyPair, SignJWT, exportJWK, createLocalJWKSet } from 'jose';
import { extractBearerToken, verifyFirebaseToken, AuthError } from '../lib/auth.mjs';
import { mergeTasteProfile, normalizeUsername } from '../lib/taste.mjs';

test('normalizeUsername enforces lowercase 3-24 alnum/underscore', () => {
  assert.equal(normalizeUsername('@Kayo_99'), 'kayo_99');
  assert.equal(normalizeUsername('  vibe_lord '), 'vibe_lord');
  assert.equal(normalizeUsername('ab'), null);
  assert.equal(normalizeUsername('bad name!'), null);
});

test('extractBearerToken parses Authorization header safely', () => {
  assert.equal(extractBearerToken('Bearer abc.def.ghi'), 'abc.def.ghi');
  assert.equal(extractBearerToken('Basic xyz'), null);
  assert.equal(extractBearerToken(undefined), null);
});

test('verifyFirebaseToken validates RS256 signature, issuer, audience, and sub', async () => {
  const { publicKey, privateKey } = await generateKeyPair('RS256');
  const pubJwk = await exportJWK(publicKey);
  pubJwk.kid = 'test-kid';
  pubJwk.alg = 'RS256';
  const jwks = createLocalJWKSet({ keys: [pubJwk] });

  const projectId = 'lets-vibe-app-1c2aa';
  const validToken = await new SignJWT({ email: 'user@example.com', name: 'Kayo' })
    .setProtectedHeader({ alg: 'RS256', kid: 'test-kid' })
    .setIssuer(`https://securetoken.google.com/${projectId}`)
    .setAudience(projectId)
    .setSubject('uid_12345')
    .setIssuedAt()
    .setExpirationTime('10m')
    .sign(privateKey);

  const auth = await verifyFirebaseToken(validToken, projectId, jwks);
  assert.equal(auth.uid, 'uid_12345');
  assert.equal(auth.email, 'user@example.com');

  await assert.rejects(
    () => verifyFirebaseToken(validToken, 'wrong-project', jwks),
    (err) => err instanceof AuthError && err.status === 401
  );
});

test('mergeTasteProfile weights likes/repeats above plays, penalizes skips, and derives themes/moods', () => {
  const merged = mergeTasteProfile(null, [
    { eventType: 'play', artist: 'The Weeknd', genre: 'R&B', durationMs: 180000 },
    { eventType: 'like', artist: 'The Weeknd', genre: 'R&B' },
    { eventType: 'repeat', artist: 'The Weeknd', genre: 'R&B', durationMs: 180000 },
    { eventType: 'skip', artist: 'Random Noise', genre: 'Pop', durationMs: 5000 },
  ]);

  assert.equal(merged.favoriteArtists[0].name, 'The Weeknd');
  assert.equal(merged.favoriteGenres[0].name, 'R&B');
  assert.ok(merged.themes.some((t) => t.name === 'Velvet Nights'));
  assert.ok(merged.moods.some((m) => m.name === 'Smooth'));
  assert.equal(merged.totalListeningMs, 360000);
  assert.equal(merged.listeningPersonality, 'Obsessive Repeater');
});
