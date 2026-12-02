import crypto from 'node:crypto';
import jwt from 'jsonwebtoken';
import { FastifyInstance, FastifyRequest } from 'fastify';
import bcrypt from 'bcryptjs';
import { z } from 'zod';
import { tenantQuery, withTenantTransaction } from '../../database/pool.js';
import { AuthService } from './auth.service.js';
import { successResponse, errorResponse } from '../../types/envelope.js';
import { authenticate } from '../../middleware/rbac.js';
import { verifyCaptcha } from '../../middleware/captcha.js';
import { blockInDemoMode, isDemoModeEnabled } from '../../middleware/demoGuard.js';
import { env } from '../../config/env.js';
import { safeMediaUrlSchema } from '../../utils/urlValidator.js';
import { normalizeStoredMediaUrl, signStoredMediaUrl } from '../../utils/mediaSigning.js';

const DUMMY_PASSWORD_HASH = bcrypt.hashSync('serviceos_constant_time_padding_2026!', 12);

function isLocalDevOrigin(origin: string): boolean {
  try {
    const parsed = new URL(origin);
    return parsed.hostname === 'localhost' || parsed.hostname === '127.0.0.1';
  } catch {
    return false;
  }
}

function isOriginAllowedForCookie(request: FastifyRequest): boolean {
  let candidateOrigin = request.headers.origin;
  if (!candidateOrigin && request.headers.referer) {
    try {
      candidateOrigin = new URL(request.headers.referer).origin;
    } catch {
      return false;
    }
  }
  if (!candidateOrigin) {
    if (env.NODE_ENV === 'production') {
      return request.headers['sec-fetch-site'] === 'same-origin';
    }
    return true;
  }
  const allowedOrigins = env.CORS_ORIGIN.split(',').map((o) => o.trim()).filter(Boolean);
  if (allowedOrigins.includes(candidateOrigin)) return true;
  if (env.NODE_ENV !== 'production' && isLocalDevOrigin(candidateOrigin)) {
    return true;
  }
  return false;
}

const loginSchema = z.object({
  identifier: z.string().trim().min(3).max(250).optional(),
  email: z.string().trim().email().max(250).optional(),
  phone: z.string().trim().min(7).max(40).optional(),
  password: z.string().min(8),
  role: z.enum(['ADMIN', 'STAFF', 'TECHNICIAN', 'CUSTOMER']).optional(),
  rememberMe: z.boolean().optional(),
}).refine((d) => Boolean(d.identifier || d.email || d.phone), {
  message: 'Email address or mobile number is required.',
});

function normalizePhoneDigits(raw: string): string {
  return raw.replace(/\D/g, '');
}

const jwksCache = new Map<string, { fetchedAt: number; keys: any[] }>();

async function verifyExternalOidcJwt(
  idToken: string,
  jwksUrl: string,
  expectedAudience: string,
  expectedIssuers: string[]
): Promise<Record<string, any>> {
  const parts = idToken.split('.');
  if (parts.length !== 3) {
    throw new Error('Malformed OIDC ID token.');
  }
  const headerJson = JSON.parse(Buffer.from(parts[0], 'base64url').toString('utf8'));
  const kid = typeof headerJson?.kid === 'string' ? headerJson.kid : '';
  const alg = typeof headerJson?.alg === 'string' ? headerJson.alg : '';
  if (alg !== 'RS256' || !kid) {
    throw new Error('Unsupported OIDC token signing algorithm or missing key ID.');
  }

  const loadKey = async (forceRefresh: boolean) => {
    const cached = jwksCache.get(jwksUrl);
    if (!forceRefresh && cached && Date.now() - cached.fetchedAt < 10 * 60_000) {
      const hit = cached.keys.find((k) => k?.kid === kid && k?.kty === 'RSA');
      if (hit) return hit;
    }
    const resp = await fetch(jwksUrl, { signal: AbortSignal.timeout(5000) });
    if (!resp.ok) {
      throw new Error(`Unable to fetch identity provider keys (HTTP ${resp.status}).`);
    }
    const body = (await resp.json()) as { keys?: any[] };
    const keys = Array.isArray(body?.keys) ? body.keys : [];
    jwksCache.set(jwksUrl, { fetchedAt: Date.now(), keys });
    return keys.find((k) => k?.kid === kid && k?.kty === 'RSA') || null;
  };

  let jwk = await loadKey(false);
  if (!jwk) {
    jwk = await loadKey(true);
  }
  if (!jwk) {
    throw new Error('Matching OIDC signing key not found.');
  }

  const publicKey = crypto.createPublicKey({ key: jwk, format: 'jwk' });
  const verified = jwt.verify(idToken, publicKey, {
    algorithms: ['RS256'],
    audience: expectedAudience,
    issuer: expectedIssuers.length === 1 ? expectedIssuers[0] : (expectedIssuers as [string, ...string[]]),
  });

  if (!verified || typeof verified === 'string') {
    throw new Error('Invalid OIDC token claims.');
  }
  return verified as Record<string, any>;
}

const mfaVerifySchema = z.object({
  mfaSessionToken: z.string().min(10),
  totpCode: z.string().length(6),
});

const mfaConfirmSchema = z.object({
  totpCode: z.string().length(6),
});

const mfaRecoverySchema = z.object({
  mfaSessionToken: z.string().min(10),
  backupCode: z.string().min(6).max(32),
});

function isMobile(platformHeader?: string | string[]): boolean {
  const platform = String(platformHeader || '').toLowerCase();
  return ['android', 'flutter', 'ios'].includes(platform);
}

export async function authRoutes(fastify: FastifyInstance) {
  // 1. User Login Route (Tiered rate limit: 5 req/min + Anti-bot CAPTCHA)
  fastify.post('/login', {
    config: {
      rateLimit: {
        max: 5,
        timeWindow: '1 minute'
      }
    },
    preHandler: [verifyCaptcha],
    schema: {
      tags: ['Authentication'],
      summary: 'Authenticate with email or mobile number and password',
      body: {
        type: 'object',
        required: ['password'],
        properties: {
          identifier: { type: 'string', minLength: 3, maxLength: 250 },
          email: { type: 'string', format: 'email' },
          phone: { type: 'string', minLength: 7, maxLength: 40 },
          password: { type: 'string', minLength: 8 },
          role: { type: 'string', enum: ['ADMIN', 'STAFF', 'TECHNICIAN', 'CUSTOMER'] },
          rememberMe: { type: 'boolean' }
        }
      }
    }
  }, async (request, reply) => {
    const requestId = request.id || `req_${Date.now()}`;
    const parsed = loginSchema.safeParse(request.body);

    if (!parsed.success) {
      return reply.status(400).send(
        errorResponse('VALIDATION_ERROR', 'Invalid credentials format', requestId)
      );
    }

    const { identifier, email, phone, password, role, rememberMe } = parsed.data;
    const rawIdentifier = (identifier || email || phone || '').trim();
    const isEmailIdentifier = rawIdentifier.includes('@');
    if (isEmailIdentifier && !z.string().email().safeParse(rawIdentifier).success) {
      return reply.status(400).send(
        errorResponse('VALIDATION_ERROR', 'Invalid email address format', requestId)
      );
    }
    const phoneDigits = isEmailIdentifier ? '' : normalizePhoneDigits(rawIdentifier);
    if (!isEmailIdentifier && (phoneDigits.length < 7 || phoneDigits.length > 16)) {
      return reply.status(400).send(
        errorResponse('VALIDATION_ERROR', 'Enter a valid email address or mobile number', requestId)
      );
    }

    const tenantId = request.tenantId;

    // Query user by normalized email OR normalized phone digits within active tenant
    let queryText = isEmailIdentifier
      ? 'SELECT * FROM users WHERE tenant_id = $1 AND LOWER(email) = $2'
      : `SELECT * FROM users WHERE tenant_id = $1 AND regexp_replace(COALESCE(phone, ''), '[^0-9]', '', 'g') = $2`;
    const params: any[] = [tenantId, isEmailIdentifier ? rawIdentifier.toLowerCase() : phoneDigits];

    if (role) {
      queryText += ' AND role = $3';
      params.push(role);
    }

    const userRes = await tenantQuery(queryText, params, tenantId);

    if (userRes.rows.length === 0) {
      // Constant-time padding to prevent timing-based email enumeration
      await AuthService.verifyPassword(password, DUMMY_PASSWORD_HASH);
      return reply.status(401).send(
        errorResponse('INVALID_CREDENTIALS', 'Invalid email or password.', requestId)
      );
    }

    const user = userRes.rows[0];

    // Verify password BEFORE disclosing account inactive/locked state (anti-enumeration)
    const valid = await AuthService.verifyPassword(password, user.password_hash);

    if (!valid) {
      if (user.is_active) {
        await tenantQuery(
          `UPDATE users
           SET failed_login_attempts = CASE
                 WHEN locked_until IS NOT NULL AND locked_until <= NOW() THEN 1
                 ELSE COALESCE(failed_login_attempts, 0) + 1
               END,
               locked_until = CASE
                 WHEN (CASE WHEN locked_until IS NOT NULL AND locked_until <= NOW() THEN 1 ELSE COALESCE(failed_login_attempts, 0) + 1 END) >= 5
                 THEN NOW() + INTERVAL '15 minutes'
                 ELSE NULL
               END,
               updated_at = NOW()
           WHERE id = $1`,
          [user.id],
          tenantId
        );
      }

      return reply.status(401).send(
        errorResponse('INVALID_CREDENTIALS', 'Invalid email or password.', requestId)
      );
    }

    // Check account active state
    if (!user.is_active) {
      return reply.status(403).send(
        errorResponse('ACCOUNT_INACTIVE', 'This account has been deactivated. Please contact support.', requestId)
      );
    }

    // Check account lockout
    if (user.locked_until && new Date(user.locked_until) > new Date()) {
      return reply.status(423).send(
        errorResponse('ACCOUNT_LOCKED', 'Account temporarily locked due to multiple failed attempts. Try again later.', requestId)
      );
    }

    // Check if MFA enabled for user BEFORE resetting failed_login_attempts (prevents MFA lockout bypass)
    const mfaRes = await tenantQuery(
      'SELECT is_enabled FROM user_mfa_credentials WHERE user_id = $1 AND is_enabled = TRUE',
      [user.id],
      tenantId
    );

    if (mfaRes.rows.length > 0) {
      // Issue strictly scoped MFA challenge token (cannot be used for general API access)
      const mfaSessionToken = AuthService.generateMfaChallengeToken({
        id: user.id,
        role: user.role,
        tenantId: user.tenant_id,
        email: user.email
      });

      return reply.status(200).send(
        successResponse({
          status: 'MFA_REQUIRED',
          mfaSessionToken,
          userId: user.id,
        }, requestId)
      );
    }

    // Reset failed login attempts only once authentication fully completes
    await tenantQuery('UPDATE users SET failed_login_attempts = 0, locked_until = NULL WHERE id = $1', [user.id], tenantId);

    const ipAddress = request.ip;
    const userAgent = request.headers['user-agent'];
    const sessionMeta = await AuthService.createSessionWithMeta(user.id, user.tenant_id, ipAddress, userAgent, rememberMe !== false);

    // Issue tokens
    const accessToken = AuthService.generateAccessToken({
      id: user.id,
      role: user.role,
      tenantId: user.tenant_id,
      email: user.email,
      sessionId: sessionMeta.sessionId,
    });

    // Set refresh token in HTTP-only cookie (Web clients)
    reply.setCookie('refresh_token', sessionMeta.refreshToken, {
      path: '/api/v1/auth',
      httpOnly: true,
      secure: process.env.NODE_ENV === 'production',
      sameSite: 'lax',
      ...(rememberMe === false ? {} : { maxAge: 30 * 24 * 60 * 60 }),
    });

    const permissions = await AuthService.getUserPermissions(user.role);
    const mobileClient = isMobile(request.headers['x-client-platform']);

    return reply.status(200).send(
      successResponse({
        accessToken,
        ...(mobileClient ? { refreshToken: sessionMeta.refreshToken } : {}),
        sessionCreatedAt: sessionMeta.sessionCreatedAt,
        user: {
          id: user.id,
          email: user.email,
          role: user.role,
          tenantId: user.tenant_id,
          mfaEnabled: false,
        },
        permissions
      }, requestId)
    );
  });

  // 2. MFA Verification Route (Rate limited: 5 req/min)
  fastify.post('/mfa/verify', {
    config: {
      rateLimit: {
        max: 5,
        timeWindow: '1 minute'
      }
    },
    schema: {
      tags: ['Authentication'],
      summary: 'Verify two-factor TOTP authentication code',
    }
  }, async (request, reply) => {
    const requestId = request.id || `req_${Date.now()}`;
    const parsed = mfaVerifySchema.safeParse(request.body);

    if (!parsed.success) {
      return reply.status(400).send(
        errorResponse('VALIDATION_ERROR', 'Invalid MFA verification payload', requestId)
      );
    }

    const { mfaSessionToken, totpCode } = parsed.data;

    let payload: { sub: string; role: string; tenantId: string; email: string; jti?: string; exp?: number };
    try {
      payload = AuthService.verifyMfaChallengeToken(mfaSessionToken);
    } catch {
      return reply.status(401).send(
        errorResponse('MFA_SESSION_EXPIRED', 'MFA session token expired or invalid. Please log in again.', requestId)
      );
    }

    if (request.tenantId && payload.tenantId !== request.tenantId) {
      return reply.status(403).send(
        errorResponse('CROSS_TENANT_FORBIDDEN', 'MFA challenge token belongs to another organization.', requestId)
      );
    }

    // Verify user is active and check lockout status (BACK-10)
    const userRes = await tenantQuery(
      'SELECT is_active, failed_login_attempts, locked_until FROM users WHERE id = $1 AND tenant_id = $2',
      [payload.sub, payload.tenantId],
      payload.tenantId
    );
    if (userRes.rows.length === 0 || !userRes.rows[0].is_active) {
      return reply.status(403).send(
        errorResponse('ACCOUNT_INACTIVE', 'This account has been deactivated.', requestId)
      );
    }

    const userRow = userRes.rows[0];
    if (userRow.locked_until && new Date(userRow.locked_until) > new Date()) {
      return reply.status(423).send(
        errorResponse('ACCOUNT_LOCKED', 'Account is temporarily locked due to multiple failed MFA attempts. Please try again later.', requestId)
      );
    }

    const valid = await AuthService.verifyTotpCode(payload.sub, totpCode, payload.tenantId);

    if (!valid) {
      const failRes = await tenantQuery<{ failed_login_attempts: number; locked_until: Date | null }>(
        `UPDATE users
         SET failed_login_attempts = CASE
               WHEN locked_until IS NOT NULL AND locked_until <= NOW() THEN 1
               ELSE COALESCE(failed_login_attempts, 0) + 1
             END,
             locked_until = CASE
               WHEN (CASE WHEN locked_until IS NOT NULL AND locked_until <= NOW() THEN 1 ELSE COALESCE(failed_login_attempts, 0) + 1 END) >= 5
               THEN NOW() + INTERVAL '15 minutes'
               ELSE NULL
             END,
             updated_at = NOW()
         WHERE id = $1
         RETURNING failed_login_attempts, locked_until`,
        [payload.sub],
        payload.tenantId
      );
      const attempts = failRes.rows[0]?.failed_login_attempts ?? 1;
      const willLock = attempts >= 5;

      if (willLock) {
        return reply.status(423).send(
          errorResponse('ACCOUNT_LOCKED', 'Too many failed MFA verification attempts. Account locked for 15 minutes.', requestId)
        );
      }

      return reply.status(401).send(
        errorResponse('INVALID_TOTP_CODE', `The 6-digit verification code is invalid. ${Math.max(0, 5 - attempts)} attempts remaining before temporary lockout.`, requestId)
      );
    }

    const jtiConsumed = await AuthService.consumeMfaChallengeJti(payload.jti, payload.sub, payload.tenantId, payload.exp);
    if (!jtiConsumed) {
      return reply.status(401).send(
        errorResponse('MFA_CHALLENGE_REUSED', 'MFA session token has already been used. Please log in again.', requestId)
      );
    }

    // Reset failure counter on successful verification
    await tenantQuery(
      `UPDATE users SET failed_login_attempts = 0, locked_until = NULL, updated_at = NOW() WHERE id = $1`,
      [payload.sub],
      payload.tenantId
    );

    const sessionMeta = await AuthService.createSessionWithMeta(payload.sub, payload.tenantId, request.ip, request.headers['user-agent']);

    const accessToken = AuthService.generateAccessToken({
      id: payload.sub,
      role: payload.role,
      tenantId: payload.tenantId,
      email: payload.email,
      sessionId: sessionMeta.sessionId,
    });

    reply.setCookie('refresh_token', sessionMeta.refreshToken, {
      path: '/api/v1/auth',
      httpOnly: true,
      secure: process.env.NODE_ENV === 'production',
      sameSite: 'lax',
      maxAge: 30 * 24 * 60 * 60,
    });

    const permissions = await AuthService.getUserPermissions(payload.role);
    const mobileClient = isMobile(request.headers['x-client-platform']);

    return reply.status(200).send(
      successResponse({
        accessToken,
        ...(mobileClient ? { refreshToken: sessionMeta.refreshToken } : {}),
        sessionCreatedAt: sessionMeta.sessionCreatedAt,
        user: {
          id: payload.sub,
          email: payload.email,
          role: payload.role,
          tenantId: payload.tenantId,
          mfaEnabled: true,
        },
        permissions
      }, requestId)
    );
  });

  // 3. MFA Setup (Initiates 2FA setup, generates secret & QR code URI)
  fastify.post('/mfa/setup', {
    config: {
      rateLimit: {
        max: 5,
        timeWindow: '1 minute'
      }
    },
    preHandler: [authenticate, blockInDemoMode('Modifying two-factor authentication')],
    schema: {
      tags: ['Authentication'],
      summary: 'Initiate TOTP MFA setup and retrieve authenticator URI',
      security: [{ bearerAuth: [] }]
    }
  }, async (request, reply) => {
    const requestId = request.id || `req_${Date.now()}`;
    const user = request.user!;
    const currentTotpCode = (request.body as any)?.currentTotpCode;

    try {
      const setupData = await AuthService.setupMfa(user.id, user.email, currentTotpCode, user.tenantId);

      return reply.status(200).send(
        successResponse({
          secret: setupData.secret,
          otpAuthUrl: setupData.otpAuthUrl,
          instructions: 'Scan the QR code or enter the secret key into Google Authenticator or 1Password, then confirm with a 6-digit code.'
        }, requestId)
      );
    } catch (err: any) {
      if (err.message === 'CURRENT_MFA_REQUIRED') {
        return reply.status(400).send(
          errorResponse('CURRENT_MFA_REQUIRED', 'Active two-factor authentication is enabled on your account. Please provide your current 6-digit TOTP code in currentTotpCode to reconfigure MFA.', requestId)
        );
      }
      if (err.message === 'INVALID_CURRENT_TOTP') {
        return reply.status(401).send(
          errorResponse('INVALID_CURRENT_TOTP', 'Current 6-digit verification code is invalid.', requestId)
        );
      }
      throw err;
    }
  });

  // 4. MFA Confirm (Verifies code and permanently enables 2FA with backup codes)
  fastify.post('/mfa/confirm', {
    config: {
      rateLimit: {
        max: 5,
        timeWindow: '1 minute'
      }
    },
    preHandler: [authenticate, blockInDemoMode('Modifying two-factor authentication')],
    schema: {
      tags: ['Authentication'],
      summary: 'Confirm and activate TOTP MFA with first 6-digit code',
      security: [{ bearerAuth: [] }]
    }
  }, async (request, reply) => {
    const requestId = request.id || `req_${Date.now()}`;
    const parsed = mfaConfirmSchema.safeParse(request.body);

    if (!parsed.success) {
      return reply.status(400).send(
        errorResponse('VALIDATION_ERROR', 'A valid 6-digit numeric TOTP code is required.', requestId)
      );
    }

    const { totpCode } = parsed.data;
    const user = request.user!;

    const result = await AuthService.confirmMfa(user.id, totpCode, user.tenantId);

    if (!result.success) {
      return reply.status(400).send(
        errorResponse('INVALID_TOTP_CODE', 'Verification code failed. Please check the time on your authenticator device and try again.', requestId)
      );
    }

    return reply.status(200).send(
      successResponse({
        enabled: true,
        backupCodes: result.backupCodes,
        warning: 'Store these single-use emergency backup recovery codes in a secure location.'
      }, requestId)
    );
  });

  // 5. MFA Recovery Route (Fallback when user lost TOTP authenticator device)
  fastify.post('/mfa/recovery', {
    config: {
      rateLimit: {
        max: 5,
        timeWindow: '1 minute'
      }
    },
    schema: {
      tags: ['Authentication'],
      summary: 'Recover account using a single-use emergency backup code',
    }
  }, async (request, reply) => {
    const requestId = request.id || `req_${Date.now()}`;
    const parsed = mfaRecoverySchema.safeParse(request.body);

    if (!parsed.success) {
      return reply.status(400).send(
        errorResponse('VALIDATION_ERROR', 'Invalid recovery payload. Both mfaSessionToken and backupCode are required.', requestId)
      );
    }

    const { mfaSessionToken, backupCode } = parsed.data;

    let payload: { sub: string; role: string; tenantId: string; email: string; jti?: string; exp?: number };
    try {
      payload = AuthService.verifyMfaChallengeToken(mfaSessionToken);
    } catch {
      return reply.status(401).send(
        errorResponse('MFA_SESSION_EXPIRED', 'MFA session token expired or invalid. Please log in again.', requestId)
      );
    }

    if (request.tenantId && payload.tenantId !== request.tenantId) {
      return reply.status(403).send(
        errorResponse('CROSS_TENANT_FORBIDDEN', 'MFA challenge token belongs to another organization.', requestId)
      );
    }

    // Verify user is active and check lockout status (BACK-10)
    const userRes = await tenantQuery(
      'SELECT is_active, failed_login_attempts, locked_until FROM users WHERE id = $1 AND tenant_id = $2',
      [payload.sub, payload.tenantId],
      payload.tenantId
    );
    if (userRes.rows.length === 0 || !userRes.rows[0].is_active) {
      return reply.status(403).send(
        errorResponse('ACCOUNT_INACTIVE', 'This account has been deactivated.', requestId)
      );
    }

    const userRow = userRes.rows[0];
    if (userRow.locked_until && new Date(userRow.locked_until) > new Date()) {
      return reply.status(423).send(
        errorResponse('ACCOUNT_LOCKED', 'Account is temporarily locked due to multiple failed MFA attempts. Please try again later.', requestId)
      );
    }

    const valid = await AuthService.verifyMfaRecovery(payload.sub, backupCode, payload.tenantId);

    if (!valid) {
      const failRes = await tenantQuery<{ failed_login_attempts: number; locked_until: Date | null }>(
        `UPDATE users
         SET failed_login_attempts = CASE
               WHEN locked_until IS NOT NULL AND locked_until <= NOW() THEN 1
               ELSE COALESCE(failed_login_attempts, 0) + 1
             END,
             locked_until = CASE
               WHEN (CASE WHEN locked_until IS NOT NULL AND locked_until <= NOW() THEN 1 ELSE COALESCE(failed_login_attempts, 0) + 1 END) >= 5
               THEN NOW() + INTERVAL '15 minutes'
               ELSE NULL
             END,
             updated_at = NOW()
         WHERE id = $1
         RETURNING failed_login_attempts, locked_until`,
        [payload.sub],
        payload.tenantId
      );
      const attempts = failRes.rows[0]?.failed_login_attempts ?? 1;
      const willLock = attempts >= 5;

      if (willLock) {
        return reply.status(423).send(
          errorResponse('ACCOUNT_LOCKED', 'Too many failed emergency recovery attempts. Account locked for 15 minutes.', requestId)
        );
      }

      return reply.status(401).send(
        errorResponse('INVALID_BACKUP_CODE', `Emergency backup code is invalid or has already been used. ${Math.max(0, 5 - attempts)} attempts remaining before temporary lockout.`, requestId)
      );
    }

    const jtiConsumed = await AuthService.consumeMfaChallengeJti(payload.jti, payload.sub, payload.tenantId, payload.exp);
    if (!jtiConsumed) {
      return reply.status(401).send(
        errorResponse('MFA_CHALLENGE_REUSED', 'MFA recovery challenge token has already been used. Please log in again.', requestId)
      );
    }

    // Reset failure counter on successful recovery
    await tenantQuery(
      `UPDATE users SET failed_login_attempts = 0, locked_until = NULL, updated_at = NOW() WHERE id = $1`,
      [payload.sub],
      payload.tenantId
    );

    const sessionMeta = await AuthService.createSessionWithMeta(payload.sub, payload.tenantId, request.ip, request.headers['user-agent']);

    const accessToken = AuthService.generateAccessToken({
      id: payload.sub,
      role: payload.role,
      tenantId: payload.tenantId,
      email: payload.email,
      sessionId: sessionMeta.sessionId,
    });

    reply.setCookie('refresh_token', sessionMeta.refreshToken, {
      path: '/api/v1/auth',
      httpOnly: true,
      secure: process.env.NODE_ENV === 'production',
      sameSite: 'lax',
      maxAge: 30 * 24 * 60 * 60,
    });

    const permissions = await AuthService.getUserPermissions(payload.role);
    const mobileClient = isMobile(request.headers['x-client-platform']);

    return reply.status(200).send(
      successResponse({
        accessToken,
        ...(mobileClient ? { refreshToken: sessionMeta.refreshToken } : {}),
        sessionCreatedAt: sessionMeta.sessionCreatedAt,
        user: {
          id: payload.sub,
          email: payload.email,
          role: payload.role,
          tenantId: payload.tenantId,
          mfaEnabled: true,
        },
        permissions,
        recovered: true
      }, requestId)
    );
  });

  // 6. Refresh Token Session Rotation Route
  fastify.post('/refresh', {
    config: { rateLimit: { max: 30, timeWindow: '1 minute' } },
    schema: {
      tags: ['Authentication'],
      summary: 'Rotate session tokens',
    }
  }, async (request, reply) => {
    const requestId = request.id || `req_${Date.now()}`;
    const bodyToken = (request.body as any)?.refreshToken;
    const cookieToken = request.cookies.refresh_token;

    const rawRefreshToken = bodyToken || cookieToken;

    // Enforce CSRF origin check whenever the browser refresh_token cookie is actually used
    if (!bodyToken && cookieToken && !isOriginAllowedForCookie(request)) {
      return reply.status(403).send(
        errorResponse('CSRF_ORIGIN_MISMATCH', 'Cross-origin cookie refresh request rejected.', requestId)
      );
    }

    if (!rawRefreshToken) {
      return reply.status(401).send(
        errorResponse('MISSING_REFRESH_TOKEN', 'Valid refresh token session cookie or body required.', requestId)
      );
    }

    const rotated = await AuthService.rotateSession(rawRefreshToken, request.ip, request.headers['user-agent'], request.tenantId);

    if (!rotated) {
      return reply.status(401).send(
        errorResponse('SESSION_EXPIRED', 'Session expired or revoked. Please log in again.', requestId)
      );
    }

    if (rotated.locked) {
      return reply.status(423).send(
        errorResponse('SESSION_LOCKED', 'Session is locked. Re-authenticate with your password to resume.', requestId, [
          { field: 'email', issue: rotated.user.email },
          { field: 'role', issue: rotated.user.role },
        ])
      );
    }

    reply.setCookie('refresh_token', rotated.newRefreshToken, {
      path: '/api/v1/auth',
      httpOnly: true,
      secure: process.env.NODE_ENV === 'production',
      sameSite: 'lax',
      ...(rotated.rememberMe === false ? {} : { maxAge: 30 * 24 * 60 * 60 }),
    });

    const permissions = await AuthService.getUserPermissions(rotated.user.role);
    const mobileClient = isMobile(request.headers['x-client-platform']);

    return reply.status(200).send(
      successResponse({
        accessToken: rotated.accessToken,
        ...(mobileClient ? { refreshToken: rotated.newRefreshToken } : {}),
        sessionCreatedAt: rotated.sessionCreatedAt,
        user: rotated.user,
        permissions
      }, requestId)
    );
  });

  // 7. Logout Route
  fastify.post('/logout', {
    schema: {
      tags: ['Authentication'],
      summary: 'Log out and invalidate session',
    }
  }, async (request, reply) => {
    const requestId = request.id || `req_${Date.now()}`;
    const bodyToken = (request.body as any)?.refreshToken;
    const cookieToken = request.cookies.refresh_token;

    if (!bodyToken && cookieToken && !isOriginAllowedForCookie(request)) {
      return reply.status(403).send(
        errorResponse('CSRF_ORIGIN_MISMATCH', 'Cross-origin cookie logout request rejected.', requestId)
      );
    }

    const rawRefreshToken = bodyToken || cookieToken;

    if (rawRefreshToken) {
      await AuthService.revokeSession(rawRefreshToken, request.tenantId);
    }

    reply.clearCookie('refresh_token', { path: '/api/v1/auth' });

    return reply.status(200).send(
      successResponse({ loggedOut: true }, requestId)
    );
  });

  // 8. Current Authenticated User & Permissions
  fastify.get('/me', {
    preHandler: [authenticate],
    schema: {
      tags: ['Authentication'],
      summary: 'Get current authenticated user profile and permissions',
      security: [{ bearerAuth: [] }]
    }
  }, async (request, reply) => {
    const requestId = request.id || `req_${Date.now()}`;
    const userId = request.user!.id;
    const tenantId = request.user!.tenantId;

    const userRes = await tenantQuery(
      `SELECT u.id, u.email, u.phone, u.role, u.tenant_id, u.created_at,
              COALESCE(ap.full_name, sp.full_name, cp.full_name, pp.full_name, 'User') AS full_name,
              COALESCE(ap.avatar_url, sp.avatar_url, cp.avatar_url, pp.avatar_url) AS avatar_url,
              COALESCE(ap.cover_url, sp.cover_url, cp.cover_url, pp.cover_url) AS cover_url,
              sp.department,
              sp.assigned_territory,
              sp.shift_hours,
              cp.default_address_text,
              COALESCE(mfa.is_enabled, FALSE) AS mfa_enabled,
              t.tagline AS tenant_tagline
       FROM users u
       JOIN tenants t ON t.id = u.tenant_id
       LEFT JOIN admin_profiles ap ON ap.user_id = u.id
       LEFT JOIN staff_profiles sp ON sp.user_id = u.id
       LEFT JOIN customer_profiles cp ON cp.user_id = u.id
       LEFT JOIN provider_profiles pp ON pp.user_id = u.id
       LEFT JOIN user_mfa_credentials mfa ON mfa.user_id = u.id
       WHERE u.id = $1`,
      [userId],
      tenantId
    );

    if (userRes.rows.length === 0) {
      return reply.status(404).send(
        errorResponse('USER_NOT_FOUND', 'User record not found.', requestId)
      );
    }

    const user = userRes.rows[0];
    const permissions = await AuthService.getUserPermissions(user.role);

    let sessionCreatedAt: string | null = null;
    const cookieToken = request.cookies.refresh_token;
    if (cookieToken) {
      const sessRes = await tenantQuery<{ created_at: string }>(
        `SELECT created_at FROM user_sessions WHERE user_id = $1 AND refresh_token_hash = $2 AND revoked_at IS NULL LIMIT 1`,
        [userId, AuthService.hashToken(cookieToken)],
        tenantId
      );
      if (sessRes.rows[0]?.created_at) {
        sessionCreatedAt = new Date(sessRes.rows[0].created_at).toISOString();
      }
    }
    if (!sessionCreatedAt) {
      const latestSessRes = await tenantQuery<{ created_at: string }>(
        `SELECT created_at FROM user_sessions WHERE user_id = $1 AND revoked_at IS NULL ORDER BY created_at DESC LIMIT 1`,
        [userId],
        tenantId
      );
      if (latestSessRes.rows[0]?.created_at) {
        sessionCreatedAt = new Date(latestSessRes.rows[0].created_at).toISOString();
      }
    }

    return reply.status(200).send(
      successResponse({
        sessionCreatedAt,
        user: {
          id: user.id,
          email: user.email,
          phone: user.phone ?? null,
          fullName: user.full_name,
          role: user.role,
          tenantId: user.tenant_id,
          mfaEnabled: Boolean(user.mfa_enabled),
          avatarUrl: signStoredMediaUrl(user.avatar_url ?? null, tenantId),
          coverUrl: signStoredMediaUrl(user.cover_url ?? null, tenantId),
          department: user.department ?? null,
          assignedTerritory: user.assigned_territory ?? null,
          shiftHours: user.shift_hours ?? null,
          defaultAddress: user.default_address_text ?? null,
          createdAt: user.created_at
        },
        tenant: request.tenant ? { ...request.tenant, tagline: user.tenant_tagline ?? null } : request.tenant,
        permissions
      }, requestId)
    );
  });

  // 8B. Self-Profile Update (Authenticated User)
  const updateSelfProfileHandler = async (request: FastifyRequest, reply: any) => {
    const requestId = request.id || `req_${Date.now()}`;
    const userId = request.user!.id;
    const tenantId = request.user!.tenantId;
    const role = request.user!.role;

    const updateMeSchema = z.object({
      fullName: z.string().trim().min(2).max(150).optional(),
      phone: z.string().trim().min(3).max(40).nullable().optional(),
      avatarUrl: safeMediaUrlSchema.nullable().optional(),
      coverUrl: safeMediaUrlSchema.nullable().optional(),
      defaultAddress: z.string().trim().max(500).nullable().optional(),
      department: z.string().trim().max(100).nullable().optional(),
      assignedTerritory: z.string().trim().max(150).nullable().optional(),
    });
    const parsed = updateMeSchema.safeParse(request.body);
    if (!parsed.success) {
      return reply.status(400).send(
        errorResponse('VALIDATION_ERROR', parsed.error.issues[0]?.message || 'Invalid profile update payload.', requestId)
      );
    }

    const d = parsed.data;
    const normAvatar = d.avatarUrl === undefined ? undefined : normalizeStoredMediaUrl(d.avatarUrl);
    const normCover = d.coverUrl === undefined ? undefined : normalizeStoredMediaUrl(d.coverUrl);

    await withTenantTransaction(tenantId, async (client) => {
      if (d.phone !== undefined) {
        await client.query(`UPDATE users SET phone = $1, updated_at = NOW() WHERE id = $2 AND tenant_id = $3`, [d.phone, userId, tenantId]);
      }

      if (role === 'ADMIN') {
        await client.query(
          `UPDATE admin_profiles
           SET full_name = COALESCE($1, full_name),
               avatar_url = CASE WHEN $2::boolean THEN $3 ELSE avatar_url END,
               cover_url = CASE WHEN $4::boolean THEN $5 ELSE cover_url END,
               updated_at = NOW()
           WHERE user_id = $6 AND tenant_id = $7`,
          [d.fullName ?? null, normAvatar !== undefined, normAvatar ?? null, normCover !== undefined, normCover ?? null, userId, tenantId]
        );
      } else if (role === 'STAFF') {
        await client.query(
          `UPDATE staff_profiles
           SET full_name = COALESCE($1, full_name),
               department = COALESCE($2, department),
               assigned_territory = COALESCE($3, assigned_territory),
               avatar_url = CASE WHEN $4::boolean THEN $5 ELSE avatar_url END,
               cover_url = CASE WHEN $6::boolean THEN $7 ELSE cover_url END,
               updated_at = NOW()
           WHERE user_id = $8 AND tenant_id = $9`,
          [d.fullName ?? null, d.department ?? null, d.assignedTerritory ?? null, normAvatar !== undefined, normAvatar ?? null, normCover !== undefined, normCover ?? null, userId, tenantId]
        );
      } else if (role === 'CUSTOMER') {
        await client.query(
          `UPDATE customer_profiles
           SET full_name = COALESCE($1, full_name),
               default_address_text = COALESCE($2, default_address_text),
               avatar_url = CASE WHEN $3::boolean THEN $4 ELSE avatar_url END,
               cover_url = CASE WHEN $5::boolean THEN $6 ELSE cover_url END,
               updated_at = NOW()
           WHERE user_id = $7 AND tenant_id = $8`,
          [d.fullName ?? null, d.defaultAddress ?? null, normAvatar !== undefined, normAvatar ?? null, normCover !== undefined, normCover ?? null, userId, tenantId]
        );
      } else if (role === 'TECHNICIAN') {
        await client.query(
          `UPDATE provider_profiles
           SET full_name = COALESCE($1, full_name),
               avatar_url = CASE WHEN $2::boolean THEN $3 ELSE avatar_url END,
               cover_url = CASE WHEN $4::boolean THEN $5 ELSE cover_url END,
               updated_at = NOW()
           WHERE user_id = $6 AND tenant_id = $7`,
          [d.fullName ?? null, normAvatar !== undefined, normAvatar ?? null, normCover !== undefined, normCover ?? null, userId, tenantId]
        );
      }
    });

    return reply.status(200).send(
      successResponse({
        updated: true,
        avatarUrl: normAvatar !== undefined ? signStoredMediaUrl(normAvatar, tenantId) : undefined,
        coverUrl: normCover !== undefined ? signStoredMediaUrl(normCover, tenantId) : undefined,
      }, requestId)
    );
  };

  fastify.put('/me', {
    preHandler: [authenticate, blockInDemoMode('Updating account profile')],
    schema: { tags: ['Authentication'], summary: 'Update current user profile', security: [{ bearerAuth: [] }] },
  }, updateSelfProfileHandler);

  fastify.patch('/me', {
    preHandler: [authenticate, blockInDemoMode('Updating account profile')],
    schema: { tags: ['Authentication'], summary: 'Partially update current user profile', security: [{ bearerAuth: [] }] },
  }, updateSelfProfileHandler);

  // 9. One-Click Demo Sandbox Login (Strictly disabled unless APP_DEMO_MODE=true)
  fastify.post('/demo-login', {
    config: { rateLimit: { max: 20, timeWindow: '1 minute' } },
    schema: {
      tags: ['Authentication'],
      summary: 'One-click sandbox login by role (only enabled when APP_DEMO_MODE=true)',
    },
  }, async (request, reply) => {
    const requestId = request.id || `req_${Date.now()}`;
    if (!isDemoModeEnabled()) {
      return reply.status(403).send(
        errorResponse('DEMO_MODE_DISABLED', 'One-click demo login is only available in the interactive sandbox environment.', requestId)
      );
    }

    const demoRoleSchema = z.object({
      role: z.enum(['ADMIN', 'STAFF', 'CUSTOMER', 'TECHNICIAN']),
    });
    const parsed = demoRoleSchema.safeParse(request.body);
    if (!parsed.success) {
      return reply.status(400).send(
        errorResponse('VALIDATION_ERROR', 'Valid demo role (ADMIN, STAFF, CUSTOMER, TECHNICIAN) is required.', requestId)
      );
    }

    const userRes = await tenantQuery(
      `SELECT id, email, role, tenant_id FROM users
       WHERE tenant_id = $1 AND role = $2 AND is_active = TRUE
       ORDER BY created_at ASC LIMIT 1`,
      [request.tenantId, parsed.data.role],
      request.tenantId
    );
    if (userRes.rows.length === 0) {
      return reply.status(404).send(
        errorResponse('DEMO_ACCOUNT_NOT_SEEDED', `No demo ${parsed.data.role} account found. Run npm run seed:demo first.`, requestId)
      );
    }

    const user = userRes.rows[0];
    const sessionMeta = await AuthService.createSessionWithMeta(user.id, user.tenant_id, request.ip, request.headers['user-agent']);
    const accessToken = AuthService.generateAccessToken({
      id: user.id,
      role: user.role,
      tenantId: user.tenant_id,
      email: user.email,
      sessionId: sessionMeta.sessionId,
    });
    const refreshToken = sessionMeta.refreshToken;

    reply.setCookie('refresh_token', refreshToken, {
      path: '/api/v1/auth',
      httpOnly: true,
      secure: process.env.NODE_ENV === 'production',
      sameSite: 'lax',
      maxAge: 30 * 24 * 60 * 60,
    });

    const permissions = await AuthService.getUserPermissions(user.role);
    const mobileClient = isMobile(request.headers['x-client-platform']);

    return reply.status(200).send(
      successResponse({
        accessToken,
        ...(mobileClient ? { refreshToken } : {}),
        demoMode: true,
        user: {
          id: user.id,
          email: user.email,
          role: user.role,
          tenantId: user.tenant_id,
        },
        permissions,
      }, requestId)
    );
  });

  // 10. Authenticated Password Change (Blocked in Demo Mode to protect sandbox credentials)
  fastify.post('/change-password', {
    config: { rateLimit: { max: 5, timeWindow: '1 minute' } },
    preHandler: [authenticate, blockInDemoMode('Changing account passwords')],
    schema: {
      tags: ['Authentication'],
      summary: 'Change current user password (revokes existing refresh sessions)',
      security: [{ bearerAuth: [] }],
    },
  }, async (request, reply) => {
    const requestId = request.id || `req_${Date.now()}`;
    const changeSchema = z.object({
      currentPassword: z.string().min(8),
      newPassword: z.string().min(8).max(100),
    });
    const parsed = changeSchema.safeParse(request.body);
    if (!parsed.success) {
      return reply.status(400).send(
        errorResponse('VALIDATION_ERROR', 'Current password and new password (min 8 characters) are required.', requestId)
      );
    }

    const userRes = await tenantQuery<{ id: string; password_hash: string }>(
      'SELECT id, password_hash FROM users WHERE id = $1 AND tenant_id = $2',
      [request.user!.id, request.tenantId],
      request.tenantId
    );
    if (userRes.rows.length === 0) {
      return reply.status(404).send(errorResponse('USER_NOT_FOUND', 'User not found.', requestId));
    }

    const valid = await AuthService.verifyPassword(parsed.data.currentPassword, userRes.rows[0].password_hash);
    if (!valid) {
      return reply.status(401).send(errorResponse('INVALID_CURRENT_PASSWORD', 'Current password is incorrect.', requestId));
    }

    const newHash = await AuthService.hashPassword(parsed.data.newPassword);
    await withTenantTransaction(request.tenantId, async (client) => {
      await client.query('UPDATE users SET password_hash = $1, updated_at = NOW() WHERE id = $2', [newHash, request.user!.id]);
      await client.query('UPDATE user_sessions SET revoked_at = NOW() WHERE user_id = $1 AND revoked_at IS NULL', [request.user!.id]);
    });

    return reply.status(200).send(
      successResponse({ changed: true, message: 'Password updated successfully.' }, requestId)
    );
  });

  // 11. Self-Service Customer Registration
  fastify.post('/register', {
    config: { rateLimit: { max: 5, timeWindow: '1 minute' } },
    preHandler: [verifyCaptcha],
    schema: {
      tags: ['Authentication'],
      summary: 'Register a new customer account within the active tenant',
    },
  }, async (request, reply) => {
    const requestId = request.id || `req_${Date.now()}`;
    const tenantId = request.tenantId;

    const registerSchema = z.object({
      email: z.string().trim().email().max(250).optional(),
      phone: z.string().trim().min(7).max(40).optional(),
      password: z.string().min(8).max(100),
      fullName: z.string().trim().min(2).max(150),
    }).refine((d) => Boolean(d.email || d.phone), {
      message: 'Please provide an email address or mobile number.',
    });
    const parsed = registerSchema.safeParse(request.body);
    if (!parsed.success) {
      return reply.status(400).send(
        errorResponse('VALIDATION_ERROR', parsed.error.issues[0]?.message || 'Invalid registration payload.', requestId)
      );
    }

    const rawPhone = parsed.data.phone?.trim() || null;
    const phoneDigits = rawPhone ? normalizePhoneDigits(rawPhone) : '';
    if (rawPhone && (phoneDigits.length < 7 || phoneDigits.length > 16)) {
      return reply.status(400).send(
        errorResponse('VALIDATION_ERROR', 'Please enter a valid mobile number.', requestId)
      );
    }

    const emailNormalized = parsed.data.email
      ? parsed.data.email.toLowerCase()
      : `phone_${phoneDigits}@phone.serviceos.local`;
    const passwordHash = await AuthService.hashPassword(parsed.data.password);

    let createdUser: { id: string; email: string; role: string; tenant_id: string };
    try {
      createdUser = await withTenantTransaction(tenantId, async (client) => {
        if (phoneDigits) {
          const dupPhone = await client.query<{ id: string }>(
            `SELECT id FROM users WHERE tenant_id = $1 AND regexp_replace(COALESCE(phone, ''), '[^0-9]', '', 'g') = $2 LIMIT 1`,
            [tenantId, phoneDigits]
          );
          if (dupPhone.rows.length > 0) {
            const err: any = new Error('PHONE_ALREADY_REGISTERED');
            err.code = 'PHONE_ALREADY_REGISTERED';
            throw err;
          }
        }

        const uRes = await client.query<{ id: string; email: string; role: string; tenant_id: string }>(
          `INSERT INTO users (tenant_id, email, phone, password_hash, role, is_active, is_verified)
           VALUES ($1, $2, $3, $4, 'CUSTOMER', TRUE, TRUE)
           RETURNING id, email, role, tenant_id`,
          [tenantId, emailNormalized, rawPhone, passwordHash]
        );
        const u = uRes.rows[0];
        await client.query(
          `INSERT INTO customer_profiles (user_id, tenant_id, full_name)
           VALUES ($1, $2, $3)`,
          [u.id, tenantId, parsed.data.fullName]
        );
        return u;
      });
    } catch (err: any) {
      if (err?.code === 'PHONE_ALREADY_REGISTERED') {
        return reply.status(409).send(
          errorResponse('PHONE_ALREADY_REGISTERED', 'An account with this mobile number already exists in this organization.', requestId)
        );
      }
      if (err?.code === '23505') {
        return reply.status(409).send(
          errorResponse('EMAIL_ALREADY_REGISTERED', 'An account with this email already exists in this organization.', requestId)
        );
      }
      throw err;
    }

    const sessionMeta = await AuthService.createSessionWithMeta(
      createdUser.id,
      createdUser.tenant_id,
      request.ip,
      request.headers['user-agent']
    );
    const accessToken = AuthService.generateAccessToken({
      id: createdUser.id,
      role: createdUser.role,
      tenantId: createdUser.tenant_id,
      email: createdUser.email,
      sessionId: sessionMeta.sessionId,
    });
    const refreshToken = sessionMeta.refreshToken;

    reply.setCookie('refresh_token', refreshToken, {
      path: '/api/v1/auth',
      httpOnly: true,
      secure: process.env.NODE_ENV === 'production',
      sameSite: 'lax',
      maxAge: 30 * 24 * 60 * 60,
    });

    const permissions = await AuthService.getUserPermissions(createdUser.role);
    const mobileClient = isMobile(request.headers['x-client-platform']);

    return reply.status(201).send(
      successResponse({
        accessToken,
        ...(mobileClient ? { refreshToken } : {}),
        user: {
          id: createdUser.id,
          email: createdUser.email,
          fullName: parsed.data.fullName,
          phone: parsed.data.phone || null,
          role: createdUser.role,
          tenantId: createdUser.tenant_id,
        },
        permissions,
      }, requestId)
    );
  });

  // 12. Forgot Password (Anti-Enumeration)
  fastify.post('/forgot-password', {
    config: { rateLimit: { max: 5, timeWindow: '1 minute' } },
    preHandler: [verifyCaptcha, blockInDemoMode('Password reset requests')],
    schema: {
      tags: ['Authentication'],
      summary: 'Initiate password reset flow (anti-enumeration)',
    },
  }, async (request, reply) => {
    const requestId = request.id || `req_${Date.now()}`;
    const tenantId = request.tenantId;

    const schema = z.object({ email: z.string().trim().email() });
    const parsed = schema.safeParse(request.body);
    if (!parsed.success) {
      return reply.status(400).send(
        errorResponse('VALIDATION_ERROR', 'Valid email address is required.', requestId)
      );
    }

    const emailNormalized = parsed.data.email.toLowerCase();
    const userRes = await tenantQuery<{ id: string; email: string; is_active: boolean }>(
      `SELECT id, email, is_active FROM users WHERE tenant_id = $1 AND email = $2 LIMIT 1`,
      [tenantId, emailNormalized],
      tenantId
    );

    if (userRes.rows.length > 0 && userRes.rows[0].is_active) {
      await AuthService.createPasswordResetToken(
        tenantId,
        userRes.rows[0].id,
        userRes.rows[0].email,
        request.ip
      );
    }

    return reply.status(200).send(
      successResponse({
        requested: true,
        message: 'If an account with that email exists, password reset instructions have been issued.',
      }, requestId)
    );
  });

  // 13. Consume Password Reset Token
  fastify.post('/reset-password', {
    config: { rateLimit: { max: 5, timeWindow: '1 minute' } },
    preHandler: [blockInDemoMode('Password reset confirmation')],
    schema: {
      tags: ['Authentication'],
      summary: 'Reset account password using a single-use token',
    },
  }, async (request, reply) => {
    const requestId = request.id || `req_${Date.now()}`;
    const schema = z.object({
      token: z.string().trim().min(20).max(256),
      newPassword: z.string().min(8).max(100),
    });
    const parsed = schema.safeParse(request.body);
    if (!parsed.success) {
      return reply.status(400).send(
        errorResponse('VALIDATION_ERROR', 'Valid reset token and newPassword (min 8 chars) are required.', requestId)
      );
    }

    const outcome = await AuthService.consumePasswordResetToken(
      parsed.data.token,
      parsed.data.newPassword,
      request.tenantId,
      request.ip
    );

    if (!outcome.ok) {
      return reply.status(400).send(
        errorResponse(outcome.code, outcome.message, requestId)
      );
    }

    return reply.status(200).send(
      successResponse({ reset: true, message: 'Password has been reset and existing sessions revoked.' }, requestId)
    );
  });

  // 14. Disable MFA (Requires Current Password + Active TOTP or Backup Code)
  fastify.post('/mfa/disable', {
    config: { rateLimit: { max: 5, timeWindow: '1 minute' } },
    preHandler: [authenticate, blockInDemoMode('Disabling two-factor authentication')],
    schema: {
      tags: ['Authentication'],
      summary: 'Disable two-factor authentication for the current user',
      security: [{ bearerAuth: [] }],
    },
  }, async (request, reply) => {
    const requestId = request.id || `req_${Date.now()}`;
    const disableSchema = z.object({
      currentPassword: z.string().min(8),
      totpCode: z.string().length(6).optional(),
      backupCode: z.string().min(6).max(32).optional(),
    }).refine((d) => Boolean(d.totpCode || d.backupCode), {
      message: 'Either totpCode or backupCode is required to disable MFA.',
    });

    const parsed = disableSchema.safeParse(request.body);
    if (!parsed.success) {
      return reply.status(400).send(
        errorResponse('VALIDATION_ERROR', parsed.error.issues[0]?.message || 'Invalid MFA disable payload.', requestId)
      );
    }

    const outcome = await AuthService.disableMfa(request.user!.id, request.tenantId, {
      currentPassword: parsed.data.currentPassword,
      totpCode: parsed.data.totpCode,
      backupCode: parsed.data.backupCode,
      ipAddress: request.ip,
    });

    if (!outcome.ok) {
      return reply.status(outcome.status).send(
        errorResponse(outcome.code, outcome.message, requestId)
      );
    }

    return reply.status(200).send(
      successResponse({ disabled: true, message: 'Two-factor authentication has been disabled.' }, requestId)
    );
  });

  // 15. Server-Backed Session Lock
  fastify.post('/lock', {
    config: { rateLimit: { max: 20, timeWindow: '1 minute' } },
    preHandler: [authenticate],
    schema: {
      tags: ['Authentication'],
      summary: 'Lock current browser/app session on server until password reauthentication',
      security: [{ bearerAuth: [] }],
    },
  }, async (request, reply) => {
    const requestId = request.id || `req_${Date.now()}`;
    const tenantId = request.user!.tenantId;
    const userId = request.user!.id;
    const cookieToken = request.cookies.refresh_token;

    if (cookieToken) {
      await tenantQuery(
        `UPDATE user_sessions SET locked_at = NOW() WHERE user_id = $1 AND refresh_token_hash = $2 AND revoked_at IS NULL`,
        [userId, AuthService.hashToken(cookieToken)],
        tenantId
      );
    } else {
      await tenantQuery(
        `UPDATE user_sessions SET locked_at = NOW() WHERE user_id = $1 AND revoked_at IS NULL`,
        [userId],
        tenantId
      );
    }

    return reply.status(200).send(
      successResponse({ locked: true, lockedAt: new Date().toISOString() }, requestId)
    );
  });

  // 16. Re-authenticate Current User (Server-Backed Lock Screen Unlock with Lockout Protection)
  fastify.post('/reauthenticate', {
    config: { rateLimit: { max: 10, timeWindow: '1 minute' } },
    schema: {
      tags: ['Authentication'],
      summary: 'Re-verify password for active or locked session unlock',
      security: [{ bearerAuth: [] }],
    },
  }, async (request, reply) => {
    const requestId = request.id || `req_${Date.now()}`;
    const schema = z.object({ password: z.string().min(1) });
    const parsed = schema.safeParse(request.body);
    if (!parsed.success) {
      return reply.status(400).send(
        errorResponse('VALIDATION_ERROR', 'Password is required.', requestId)
      );
    }

    // Resolve identity from Bearer JWT OR HttpOnly refresh_token cookie (when UI wiped in-memory JWT on lock)
    let userId: string | null = null;
    let tenantId: string = request.tenantId;
    let sessionIdToUnlock: string | null = null;

    if (request.headers.authorization?.startsWith('Bearer ')) {
      try {
        const decoded = AuthService.verifyAccessToken(request.headers.authorization.slice(7).trim());
        userId = decoded.sub;
        tenantId = decoded.tenantId;
        sessionIdToUnlock = decoded.sid ?? null;
        if (sessionIdToUnlock) {
          const sCheck = await tenantQuery<{ revoked_at: Date | null; expires_at: Date }>(
            `SELECT revoked_at, expires_at FROM user_sessions WHERE id = $1 AND user_id = $2 AND tenant_id = $3`,
            [sessionIdToUnlock, userId, tenantId],
            tenantId
          );
          if (
            sCheck.rows.length === 0 ||
            sCheck.rows[0].revoked_at ||
            new Date(sCheck.rows[0].expires_at) <= new Date()
          ) {
            userId = null;
            sessionIdToUnlock = null;
          }
        }
      } catch {
        // Fall through to cookie check
      }
    }

    const cookieToken = request.cookies.refresh_token;
    if (!userId && cookieToken) {
      if (!isOriginAllowedForCookie(request)) {
        return reply.status(403).send(
          errorResponse('CSRF_ORIGIN_MISMATCH', 'Cross-origin cookie reauthentication rejected.', requestId)
        );
      }
      const sessRes = await tenantQuery<{ id: string; user_id: string; expires_at: Date; revoked_at: Date | null }>(
        `SELECT id, user_id, expires_at, revoked_at FROM user_sessions WHERE refresh_token_hash = $1 LIMIT 1`,
        [AuthService.hashToken(cookieToken)],
        tenantId
      );
      const sess = sessRes.rows[0];
      if (sess && !sess.revoked_at && new Date(sess.expires_at) > new Date()) {
        userId = sess.user_id;
        sessionIdToUnlock = sess.id;
      }
    }

    if (!userId) {
      return reply.status(401).send(
        errorResponse('UNAUTHORIZED', 'Valid session token required to re-authenticate.', requestId)
      );
    }

    const userRes = await tenantQuery<{
      id: string;
      email: string;
      role: string;
      tenant_id: string;
      password_hash: string;
      is_active: boolean;
      locked_until: Date | null;
    }>(
      'SELECT id, email, role, tenant_id, password_hash, is_active, locked_until FROM users WHERE id = $1 AND tenant_id = $2',
      [userId, tenantId],
      tenantId
    );
    if (userRes.rows.length === 0 || !userRes.rows[0].is_active) {
      return reply.status(401).send(
        errorResponse('INVALID_CREDENTIALS', 'Account is unavailable.', requestId)
      );
    }

    const u = userRes.rows[0];
    if (u.locked_until && new Date(u.locked_until) > new Date()) {
      return reply.status(423).send(
        errorResponse('ACCOUNT_LOCKED', 'Account is temporarily locked due to multiple failed attempts.', requestId)
      );
    }

    const valid = await AuthService.verifyPassword(parsed.data.password, u.password_hash);
    if (!valid) {
      const failRes = await tenantQuery<{ failed_login_attempts: number }>(
        `UPDATE users
         SET failed_login_attempts = CASE
               WHEN locked_until IS NOT NULL AND locked_until <= NOW() THEN 1
               ELSE COALESCE(failed_login_attempts, 0) + 1
             END,
             locked_until = CASE
               WHEN (CASE WHEN locked_until IS NOT NULL AND locked_until <= NOW() THEN 1 ELSE COALESCE(failed_login_attempts, 0) + 1 END) >= 5
               THEN NOW() + INTERVAL '15 minutes'
               ELSE NULL
             END,
             updated_at = NOW()
         WHERE id = $1
         RETURNING failed_login_attempts`,
        [userId],
        tenantId
      );
      if ((failRes.rows[0]?.failed_login_attempts ?? 0) >= 5) {
        return reply.status(423).send(
          errorResponse('ACCOUNT_LOCKED', 'Too many failed attempts. Account locked for 15 minutes.', requestId)
        );
      }
      return reply.status(401).send(
        errorResponse('INVALID_CREDENTIALS', 'Password verification failed.', requestId)
      );
    }

    await tenantQuery(
      `UPDATE users SET failed_login_attempts = 0, locked_until = NULL, updated_at = NOW() WHERE id = $1`,
      [userId],
      tenantId
    );

    if (sessionIdToUnlock) {
      await tenantQuery(
        `UPDATE user_sessions SET locked_at = NULL WHERE id = $1 AND revoked_at IS NULL`,
        [sessionIdToUnlock],
        tenantId
      );
    } else if (cookieToken) {
      await tenantQuery(
        `UPDATE user_sessions SET locked_at = NULL WHERE user_id = $1 AND refresh_token_hash = $2 AND revoked_at IS NULL`,
        [userId, AuthService.hashToken(cookieToken)],
        tenantId
      );
    } else {
      await tenantQuery(
        `UPDATE user_sessions SET locked_at = NULL WHERE user_id = $1 AND revoked_at IS NULL`,
        [userId],
        tenantId
      );
    }

    const accessToken = AuthService.generateAccessToken({
      id: u.id,
      role: u.role,
      tenantId: u.tenant_id,
      email: u.email,
      ...(sessionIdToUnlock ? { sessionId: sessionIdToUnlock } : {}),
    });

    return reply.status(200).send(
      successResponse({ verified: true, verifiedAt: new Date().toISOString(), accessToken }, requestId)
    );
  });

  // 16. Google OAuth ID Token Sign-In (Android Credential Manager / iOS / Web)
  fastify.post('/oauth/google', {
    config: { rateLimit: { max: 10, timeWindow: '1 minute' } },
    schema: {
      tags: ['Authentication'],
      summary: 'Authenticate or register a customer using a verified Google ID token',
    },
  }, async (request, reply) => {
    const requestId = request.id || `req_${Date.now()}`;
    const googleClientId = env.GOOGLE_CLIENT_ID?.trim();
    if (!googleClientId) {
      return reply.status(503).send(
        errorResponse(
          'OAUTH_NOT_CONFIGURED',
          'Google Sign-In is not configured on this server. Set GOOGLE_CLIENT_ID in environment variables.',
          requestId
        )
      );
    }

    const parsed = z.object({
      idToken: z.string().min(20).max(8192),
    }).safeParse(request.body);
    if (!parsed.success) {
      return reply.status(400).send(
        errorResponse('VALIDATION_ERROR', 'Valid Google idToken is required.', requestId)
      );
    }

    let claims: Record<string, any>;
    try {
      claims = await verifyExternalOidcJwt(
        parsed.data.idToken,
        'https://www.googleapis.com/oauth2/v3/certs',
        googleClientId,
        ['https://accounts.google.com', 'accounts.google.com']
      );
    } catch (err: any) {
      return reply.status(401).send(
        errorResponse('INVALID_OAUTH_TOKEN', err?.message || 'Google ID token verification failed.', requestId)
      );
    }

    if (claims.email_verified !== true || typeof claims.email !== 'string') {
      return reply.status(401).send(
        errorResponse('EMAIL_NOT_VERIFIED', 'Google account email must be verified.', requestId)
      );
    }

    const emailNormalized = claims.email.trim().toLowerCase();
    const displayName = (typeof claims.name === 'string' && claims.name.trim()) || emailNormalized.split('@')[0];
    const tenantId = request.tenantId;

    const existing = await tenantQuery<{ id: string; email: string; role: string; is_active: boolean; locked_until: Date | null }>(
      `SELECT id, email, role, is_active, locked_until FROM users WHERE tenant_id = $1 AND LOWER(email) = $2 LIMIT 1`,
      [tenantId, emailNormalized],
      tenantId
    );

    let userRecord: { id: string; email: string; role: string };
    if (existing.rows.length > 0) {
      const u = existing.rows[0];
      if (!u.is_active) {
        return reply.status(403).send(errorResponse('ACCOUNT_INACTIVE', 'Account is deactivated.', requestId));
      }
      if (u.locked_until && new Date(u.locked_until) > new Date()) {
        return reply.status(423).send(errorResponse('ACCOUNT_LOCKED', 'Account is temporarily locked.', requestId));
      }
      userRecord = { id: u.id, email: u.email, role: u.role };
    } else {
      const randomPasswordHash = await AuthService.hashPassword(crypto.randomBytes(32).toString('hex'));
      userRecord = await withTenantTransaction(tenantId, async (client) => {
        const uRes = await client.query<{ id: string; email: string; role: string }>(
          `INSERT INTO users (tenant_id, email, password_hash, role, is_active, is_verified)
           VALUES ($1, $2, $3, 'CUSTOMER', TRUE, TRUE)
           RETURNING id, email, role`,
          [tenantId, emailNormalized, randomPasswordHash]
        );
        const created = uRes.rows[0];
        await client.query(
          `INSERT INTO customer_profiles (user_id, tenant_id, full_name, avatar_url)
           VALUES ($1, $2, $3, $4) ON CONFLICT (user_id) DO NOTHING`,
          [created.id, tenantId, displayName, typeof claims.picture === 'string' ? claims.picture : null]
        );
        return created;
      });
    }

    const sessionMeta = await AuthService.createSessionWithMeta(
      userRecord.id,
      tenantId,
      request.ip,
      request.headers['user-agent'],
      true
    );
    const accessToken = AuthService.generateAccessToken({
      id: userRecord.id,
      role: userRecord.role,
      tenantId,
      email: userRecord.email,
      sessionId: sessionMeta.sessionId,
    });
    const mobileClient = isMobile(request.headers['x-client-platform']);
    const permissions = await AuthService.getUserPermissions(userRecord.role);

    return reply.status(200).send(
      successResponse({
        accessToken,
        ...(mobileClient ? { refreshToken: sessionMeta.refreshToken } : {}),
        sessionCreatedAt: sessionMeta.sessionCreatedAt,
        user: {
          id: userRecord.id,
          email: userRecord.email,
          fullName: displayName,
          role: userRecord.role,
          tenantId,
        },
        permissions,
      }, requestId)
    );
  });

  // 17. Sign in with Apple ID Token Verification
  fastify.post('/oauth/apple', {
    config: { rateLimit: { max: 10, timeWindow: '1 minute' } },
    schema: {
      tags: ['Authentication'],
      summary: 'Authenticate or register a customer using a verified Apple Sign-In ID token',
    },
  }, async (request, reply) => {
    const requestId = request.id || `req_${Date.now()}`;
    const appleClientId = env.APPLE_CLIENT_ID?.trim();
    if (!appleClientId) {
      return reply.status(503).send(
        errorResponse(
          'OAUTH_NOT_CONFIGURED',
          'Sign in with Apple is not configured on this server. Set APPLE_CLIENT_ID in environment variables.',
          requestId
        )
      );
    }

    const parsed = z.object({
      idToken: z.string().min(20).max(8192),
      fullName: z.string().trim().min(1).max(150).optional(),
    }).safeParse(request.body);
    if (!parsed.success) {
      return reply.status(400).send(
        errorResponse('VALIDATION_ERROR', 'Valid Apple idToken is required.', requestId)
      );
    }

    let claims: Record<string, any>;
    try {
      claims = await verifyExternalOidcJwt(
        parsed.data.idToken,
        'https://appleid.apple.com/auth/keys',
        appleClientId,
        ['https://appleid.apple.com']
      );
    } catch (err: any) {
      return reply.status(401).send(
        errorResponse('INVALID_OAUTH_TOKEN', err?.message || 'Apple ID token verification failed.', requestId)
      );
    }

    const sub = typeof claims.sub === 'string' ? claims.sub.trim() : '';
    const rawEmail = typeof claims.email === 'string' ? claims.email.trim().toLowerCase() : '';
    if (!rawEmail && !sub) {
      return reply.status(401).send(
        errorResponse('INVALID_OAUTH_TOKEN', 'Apple ID token missing subject identifier.', requestId)
      );
    }
    const emailNormalized = rawEmail || `apple_${crypto.createHash('sha256').update(sub).digest('hex').slice(0, 24)}@apple.serviceos.local`;
    const displayName = parsed.data.fullName || emailNormalized.split('@')[0];
    const tenantId = request.tenantId;

    const existing = await tenantQuery<{ id: string; email: string; role: string; is_active: boolean; locked_until: Date | null }>(
      `SELECT id, email, role, is_active, locked_until FROM users WHERE tenant_id = $1 AND LOWER(email) = $2 LIMIT 1`,
      [tenantId, emailNormalized],
      tenantId
    );

    let userRecord: { id: string; email: string; role: string };
    if (existing.rows.length > 0) {
      const u = existing.rows[0];
      if (!u.is_active) {
        return reply.status(403).send(errorResponse('ACCOUNT_INACTIVE', 'Account is deactivated.', requestId));
      }
      if (u.locked_until && new Date(u.locked_until) > new Date()) {
        return reply.status(423).send(errorResponse('ACCOUNT_LOCKED', 'Account is temporarily locked.', requestId));
      }
      userRecord = { id: u.id, email: u.email, role: u.role };
    } else {
      const randomPasswordHash = await AuthService.hashPassword(crypto.randomBytes(32).toString('hex'));
      userRecord = await withTenantTransaction(tenantId, async (client) => {
        const uRes = await client.query<{ id: string; email: string; role: string }>(
          `INSERT INTO users (tenant_id, email, password_hash, role, is_active, is_verified)
           VALUES ($1, $2, $3, 'CUSTOMER', TRUE, TRUE)
           RETURNING id, email, role`,
          [tenantId, emailNormalized, randomPasswordHash]
        );
        const created = uRes.rows[0];
        await client.query(
          `INSERT INTO customer_profiles (user_id, tenant_id, full_name)
           VALUES ($1, $2, $3) ON CONFLICT (user_id) DO NOTHING`,
          [created.id, tenantId, displayName]
        );
        return created;
      });
    }

    const sessionMeta = await AuthService.createSessionWithMeta(
      userRecord.id,
      tenantId,
      request.ip,
      request.headers['user-agent'],
      true
    );
    const accessToken = AuthService.generateAccessToken({
      id: userRecord.id,
      role: userRecord.role,
      tenantId,
      email: userRecord.email,
      sessionId: sessionMeta.sessionId,
    });
    const mobileClient = isMobile(request.headers['x-client-platform']);
    const permissions = await AuthService.getUserPermissions(userRecord.role);

    return reply.status(200).send(
      successResponse({
        accessToken,
        ...(mobileClient ? { refreshToken: sessionMeta.refreshToken } : {}),
        sessionCreatedAt: sessionMeta.sessionCreatedAt,
        user: {
          id: userRecord.id,
          email: userRecord.email,
          fullName: displayName,
          role: userRecord.role,
          tenantId,
        },
        permissions,
      }, requestId)
    );
  });

  // 18. Apple Web OAuth form_post Redirect Bridge -> Android Deep Link (serviceos://auth/apple)
  fastify.post('/oauth/apple/callback', {
    config: { rateLimit: { max: 20, timeWindow: '1 minute' } },
  }, async (request, reply) => {
    const body = (request.body || {}) as Record<string, any>;
    const idToken = typeof body.id_token === 'string' ? body.id_token.trim() : '';
    if (!/^[A-Za-z0-9_-]+\.[A-Za-z0-9_-]+\.[A-Za-z0-9_-]+$/.test(idToken)) {
      return reply.redirect('serviceos://auth/apple?error=invalid_apple_callback', 302);
    }
    return reply.redirect(`serviceos://auth/apple?id_token=${encodeURIComponent(idToken)}`, 302);
  });
}
