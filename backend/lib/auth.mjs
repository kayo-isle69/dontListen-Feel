import { createRemoteJWKSet, jwtVerify } from 'jose';

const FIREBASE_JWKS_URL = new URL(
  'https://www.googleapis.com/service_accounts/v1/jwk/securetoken@system.gserviceaccount.com'
);

const defaultJwks = createRemoteJWKSet(FIREBASE_JWKS_URL);

export class AuthError extends Error {
  constructor(message, status = 401) {
    super(message);
    this.status = status;
  }
}

export function extractBearerToken(headerValue) {
  if (!headerValue || typeof headerValue !== 'string') return null;
  const match = /^Bearer\s+(.+)$/i.exec(headerValue.trim());
  return match ? match[1].trim() : null;
}

export async function verifyFirebaseToken(
  token,
  projectId = process.env.FIREBASE_PROJECT_ID,
  jwks = defaultJwks
) {
  if (!projectId) {
    throw new AuthError('Server missing FIREBASE_PROJECT_ID configuration', 500);
  }
  if (!token) {
    throw new AuthError('Missing Bearer token', 401);
  }

  try {
    const { payload } = await jwtVerify(token, jwks, {
      issuer: `https://securetoken.google.com/${projectId}`,
      audience: projectId,
      algorithms: ['RS256'],
    });

    const uid = typeof payload.sub === 'string' && payload.sub.trim() ? payload.sub.trim() : null;
    if (!uid) {
      throw new AuthError('Token missing subject UID', 401);
    }

    return {
      uid,
      email: typeof payload.email === 'string' ? payload.email : null,
      name: typeof payload.name === 'string' ? payload.name : null,
      picture: typeof payload.picture === 'string' ? payload.picture : null,
    };
  } catch (err) {
    if (err instanceof AuthError) throw err;
    throw new AuthError('Invalid or expired Firebase ID token', 401);
  }
}

export async function requireAuth(req) {
  const authHeader = req.headers?.authorization || req.headers?.Authorization;
  const token = extractBearerToken(authHeader);
  return verifyFirebaseToken(token);
}
