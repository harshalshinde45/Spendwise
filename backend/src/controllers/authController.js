import crypto from 'node:crypto';
import { User } from '../models/User.js';
import { RefreshToken } from '../models/RefreshToken.js';
import { Expense } from '../models/Expense.js';
import { MonthlyBudget } from '../models/MonthlyBudget.js';
import { Goal } from '../models/Goal.js';
import { Subscription } from '../models/Subscription.js';
import { MobileDevice } from '../models/MobileDevice.js';
import { AuditEvent } from '../models/AuditEvent.js';
import { generateToken } from '../middleware/auth.js';
import { recordAuditEvent } from '../services/auditService.js';
import { env } from '../config/env.js';

const EMAIL_REGEX = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;
const MIN_PASSWORD_LENGTH = 8;
const REFRESH_TOKEN_TTL_MS = 30 * 24 * 60 * 60 * 1000; // 30 days
const PASSWORD_RESET_TTL_MS = 15 * 60 * 1000; // 15 minutes
const EMAIL_VERIFY_TTL_MS = 24 * 60 * 60 * 1000; // 24 hours
const MAX_FAILED_LOGINS = 5;
const ACCOUNT_LOCK_MS = 15 * 60 * 1000; // 15 minutes

async function issueRefreshToken(user, { clientType = 'web', deviceId = null, familyId = null } = {}) {
  const rawToken = RefreshToken.generateRawToken();
  const tokenHash = RefreshToken.hashToken(rawToken);
  const effectiveFamilyId = familyId || crypto.randomUUID();

  await RefreshToken.create({
    userId: user._id || user.id,
    tokenHash,
    familyId: effectiveFamilyId,
    deviceId: typeof deviceId === 'string' && deviceId.trim() ? deviceId.trim().slice(0, 128) : null,
    clientType: clientType === 'android' ? 'android' : 'web',
    expiresAt: new Date(Date.now() + REFRESH_TOKEN_TTL_MS),
  });

  return rawToken;
}

/**
 * POST /api/auth/register
 */
export async function register(req, res, next) {
  try {
    const { name, email, password } = req.body || {};

    if (!name || typeof name !== 'string' || name.trim().length < 2) {
      return res.status(400).json({
        error: 'Validation Error',
        message: 'Full name is required and must be at least 2 characters long.',
      });
    }
    if (name.trim().length > 70) {
      return res.status(400).json({
        error: 'Validation Error',
        message: 'Full name cannot exceed 70 characters.',
      });
    }
    if (!email || typeof email !== 'string' || !EMAIL_REGEX.test(email.trim().toLowerCase())) {
      return res.status(400).json({
        error: 'Validation Error',
        message: 'Please provide a valid email address.',
      });
    }
    const cleanEmail = email.trim().toLowerCase();

    if (!password || typeof password !== 'string' || password.length < MIN_PASSWORD_LENGTH) {
      return res.status(400).json({
        error: 'Validation Error',
        message: `Password must be at least ${MIN_PASSWORD_LENGTH} characters long.`,
      });
    }
    if (password.length > 128) {
      return res.status(400).json({
        error: 'Validation Error',
        message: 'Password cannot exceed 128 characters.',
      });
    }

    const existingUser = await User.findOne({ email: cleanEmail });
    if (existingUser) {
      return res.status(409).json({
        error: 'Account Exists',
        message: 'An account with this email address already exists. Please log in instead.',
      });
    }

    const passwordHash = await User.hashPassword(password);
    const verifyCode = String(crypto.randomInt(100000, 999999));

    const user = await User.create({
      name: name.trim(),
      email: cleanEmail,
      passwordHash,
      isEmailVerified: false,
      emailVerificationTokenHash: RefreshToken.hashToken(verifyCode),
      emailVerificationExpiresAt: new Date(Date.now() + EMAIL_VERIFY_TTL_MS),
    });

    const clientType = req.body?.clientType === 'android' ? 'android' : 'web';
    const token = generateToken(user, { clientType });
    const refreshToken = await issueRefreshToken(user, {
      clientType,
      deviceId: req.body?.deviceId,
    });

    await recordAuditEvent({
      userId: user._id,
      eventType: 'REGISTER',
      clientType,
      deviceId: req.body?.deviceId,
    });

    const responseBody = {
      message: 'Account created successfully.',
      token,
      refreshToken,
      user: {
        id: user.id,
        name: user.name,
        email: user.email,
        isEmailVerified: user.isEmailVerified,
        createdAt: user.createdAt,
      },
    };
    if (!env.isProduction) {
      responseBody.devVerificationCode = verifyCode;
    }

    res.status(201).json(responseBody);
  } catch (error) {
    next(error);
  }
}

/**
 * POST /api/auth/login
 */
export async function login(req, res, next) {
  try {
    const { email, password, clientType } = req.body || {};

    if (!email || typeof email !== 'string' || !email.trim()) {
      return res.status(400).json({
        error: 'Validation Error',
        message: 'Email address is required.',
      });
    }
    if (!password || typeof password !== 'string') {
      return res.status(400).json({
        error: 'Validation Error',
        message: 'Password is required.',
      });
    }

    const cleanEmail = email.trim().toLowerCase();
    const user = await User.findOne({ email: cleanEmail });
    const effectiveClientType = clientType === 'android' ? 'android' : 'web';

    if (!user) {
      return res.status(401).json({
        error: 'Unauthorized',
        message: 'Invalid email or password. Please verify your credentials and try again.',
      });
    }

    // Brute-force lockout guard
    if (user.lockUntil && user.lockUntil > new Date()) {
      await recordAuditEvent({
        userId: user._id,
        eventType: 'LOGIN_FAILED',
        clientType: effectiveClientType,
        deviceId: req.body?.deviceId,
        outcome: 'blocked',
      });
      return res.status(429).json({
        error: 'Account Temporarily Locked',
        message: 'Too many failed login attempts. Please wait 15 minutes or reset your password.',
      });
    }

    const isMatch = await user.comparePassword(password);
    if (!isMatch) {
      user.failedLoginAttempts = (user.failedLoginAttempts || 0) + 1;
      if (user.failedLoginAttempts >= MAX_FAILED_LOGINS) {
        user.lockUntil = new Date(Date.now() + ACCOUNT_LOCK_MS);
      }
      await user.save();
      await recordAuditEvent({
        userId: user._id,
        eventType: 'LOGIN_FAILED',
        clientType: effectiveClientType,
        deviceId: req.body?.deviceId,
        outcome: 'failed',
      });
      return res.status(401).json({
        error: 'Unauthorized',
        message: 'Invalid email or password. Please verify your credentials and try again.',
      });
    }

    // Reset lockout counters and transparently migrate legacy bcrypt hashes to scrypt
    let needsSave = false;
    if (user.failedLoginAttempts > 0 || user.lockUntil) {
      user.failedLoginAttempts = 0;
      user.lockUntil = null;
      needsSave = true;
    }
    if (user.needsPasswordRehash()) {
      user.passwordHash = await User.hashPassword(password);
      needsSave = true;
    }
    if (needsSave) {
      await user.save();
    }

    const token = generateToken(user, { clientType: effectiveClientType });
    const refreshToken = await issueRefreshToken(user, {
      clientType: effectiveClientType,
      deviceId: req.body?.deviceId,
    });

    await recordAuditEvent({
      userId: user._id,
      eventType: 'LOGIN_SUCCESS',
      clientType: effectiveClientType,
      deviceId: req.body?.deviceId,
    });

    res.status(200).json({
      message: 'Logged in successfully.',
      token,
      refreshToken,
      user: {
        id: user.id,
        name: user.name,
        email: user.email,
        isEmailVerified: Boolean(user.isEmailVerified),
        createdAt: user.createdAt,
      },
    });
  } catch (error) {
    next(error);
  }
}

/**
 * GET /api/auth/me
 */
export async function getMe(req, res, next) {
  try {
    const user = await User.findById(req.user.id);
    if (!user) {
      return res.status(404).json({
        error: 'Not Found',
        message: 'User profile not found.',
      });
    }

    res.status(200).json({
      user: {
        id: user.id,
        name: user.name,
        email: user.email,
        isEmailVerified: Boolean(user.isEmailVerified),
        createdAt: user.createdAt,
      },
    });
  } catch (error) {
    next(error);
  }
}

/**
 * POST /api/auth/verify-email
 */
export async function verifyEmail(req, res, next) {
  try {
    const code = typeof req.body?.code === 'string' ? req.body.code.trim() : '';
    if (!code) {
      return res.status(400).json({ error: 'Validation Error', message: 'Verification code is required.' });
    }
    const user = await User.findOne({
      _id: req.user.id,
      emailVerificationTokenHash: RefreshToken.hashToken(code),
      emailVerificationExpiresAt: { $gt: new Date() },
    });
    if (!user) {
      return res.status(400).json({
        error: 'Invalid Verification Code',
        message: 'The verification code is invalid or has expired.',
      });
    }
    user.isEmailVerified = true;
    user.emailVerificationTokenHash = null;
    user.emailVerificationExpiresAt = null;
    await user.save();

    await recordAuditEvent({
      userId: user._id,
      eventType: 'EMAIL_VERIFIED',
      clientType: req.user.clientType || 'unknown',
    });

    res.status(200).json({ status: 'ok', message: 'Email address verified successfully.', isEmailVerified: true });
  } catch (error) {
    next(error);
  }
}

/**
 * POST /api/auth/resend-verification
 */
export async function resendVerification(req, res, next) {
  try {
    const user = await User.findById(req.user.id);
    if (!user) {
      return res.status(404).json({ error: 'Not Found', message: 'User not found.' });
    }
    if (user.isEmailVerified) {
      return res.status(200).json({ status: 'ok', message: 'Email is already verified.', isEmailVerified: true });
    }
    const verifyCode = String(crypto.randomInt(100000, 999999));
    user.emailVerificationTokenHash = RefreshToken.hashToken(verifyCode);
    user.emailVerificationExpiresAt = new Date(Date.now() + EMAIL_VERIFY_TTL_MS);
    await user.save();

    const body = { status: 'ok', message: 'A new email verification code has been prepared.' };
    if (!env.isProduction) {
      body.devVerificationCode = verifyCode;
    }
    res.status(200).json(body);
  } catch (error) {
    next(error);
  }
}

/**
 * GET /api/auth/sessions
 * Lists active, non-revoked device/session families for the authenticated user.
 */
export async function listSessions(req, res, next) {
  try {
    const tokens = await RefreshToken.find({
      userId: req.user.id,
      revokedAt: null,
      expiresAt: { $gt: new Date() },
    })
      .sort({ createdAt: -1 })
      .lean();

    res.status(200).json({
      sessions: tokens.map((t) => ({
        familyId: t.familyId,
        deviceId: t.deviceId || 'browser-session',
        clientType: t.clientType,
        createdAt: t.createdAt,
        expiresAt: t.expiresAt,
      })),
    });
  } catch (error) {
    next(error);
  }
}

/**
 * DELETE /api/auth/sessions/:familyId
 * Revokes a single active device/session family belonging strictly to req.user.id.
 */
export async function revokeSession(req, res, next) {
  try {
    const { familyId } = req.params;
    if (!familyId || typeof familyId !== 'string' || familyId.length > 100) {
      return res.status(400).json({ error: 'Validation Error', message: 'Valid session familyId is required.' });
    }

    const result = await RefreshToken.updateMany(
      { userId: req.user.id, familyId, revokedAt: null },
      { $set: { revokedAt: new Date() } }
    );

    if (result.matchedCount === 0) {
      return res.status(404).json({ error: 'Not Found', message: 'Active session not found.' });
    }

    await recordAuditEvent({
      userId: req.user.id,
      eventType: 'SESSION_REVOKED',
      clientType: req.user.clientType || 'unknown',
    });

    res.status(200).json({ status: 'ok', message: 'Session revoked successfully.', familyId });
  } catch (error) {
    next(error);
  }
}

/**
 * POST /api/auth/logout-all
 * Revokes all active sessions across every device and increments mobileTokenVersion.
 */
export async function logoutAllSessions(req, res, next) {
  try {
    await Promise.all([
      RefreshToken.updateMany(
        { userId: req.user.id, revokedAt: null },
        { $set: { revokedAt: new Date() } }
      ),
      User.updateOne({ _id: req.user.id }, { $inc: { mobileTokenVersion: 1 } }),
    ]);

    await recordAuditEvent({
      userId: req.user.id,
      eventType: 'LOGOUT_ALL',
      clientType: req.user.clientType || 'unknown',
    });

    res.status(200).json({ status: 'ok', message: 'All active sessions have been revoked.' });
  } catch (error) {
    next(error);
  }
}

/**
 * DELETE /api/auth/account
 * Permanently deletes the authenticated user's account and ALL associated financial data.
 * Requires explicit password reauthentication.
 */
export async function deleteAccount(req, res, next) {
  try {
    const password = req.body?.password;
    if (typeof password !== 'string' || !password) {
      return res.status(400).json({
        error: 'Validation Error',
        message: 'Current password is required to confirm permanent account deletion.',
      });
    }

    const user = await User.findById(req.user.id);
    if (!user) {
      return res.status(404).json({ error: 'Not Found', message: 'Account not found.' });
    }

    const valid = await user.comparePassword(password);
    if (!valid) {
      return res.status(401).json({
        error: 'Unauthorized',
        message: 'Reauthentication failed. Incorrect password.',
      });
    }

    const userId = user._id;
    await Promise.all([
      Expense.deleteMany({ userId }),
      MonthlyBudget.deleteMany({ userId }),
      Goal.deleteMany({ userId }),
      Subscription.deleteMany({ userId }),
      RefreshToken.deleteMany({ userId }),
      MobileDevice.deleteMany({ userId }),
      AuditEvent.deleteMany({ userId }),
      User.deleteOne({ _id: userId }),
    ]);

    res.status(200).json({
      status: 'ok',
      message: 'Account and all associated cloud financial records have been permanently deleted.',
    });
  } catch (error) {
    next(error);
  }
}

/**
 * POST /api/auth/refresh
 */
export async function refreshSession(req, res, next) {
  try {
    const rawRefreshToken = req.body?.refreshToken;
    if (!rawRefreshToken || typeof rawRefreshToken !== 'string' || !rawRefreshToken.trim()) {
      return res.status(400).json({
        error: 'Validation Error',
        message: 'refreshToken is required.',
      });
    }

    const tokenHash = RefreshToken.hashToken(rawRefreshToken.trim());
    const stored = await RefreshToken.findOne({ tokenHash });

    if (!stored) {
      return res.status(401).json({
        error: 'Unauthorized',
        message: 'Invalid refresh token. Please log in again.',
      });
    }

    if (stored.revokedAt) {
      await RefreshToken.updateMany(
        { familyId: stored.familyId, revokedAt: null },
        { $set: { revokedAt: new Date() } }
      );
      await recordAuditEvent({
        userId: stored.userId,
        eventType: 'TOKEN_REUSE_DETECTED',
        clientType: stored.clientType,
        deviceId: stored.deviceId,
        outcome: 'blocked',
      });
      return res.status(401).json({
        error: 'Token Reuse Detected',
        message: 'Session invalidated for security. Please log in again.',
      });
    }

    if (stored.expiresAt <= new Date()) {
      return res.status(401).json({
        error: 'Unauthorized',
        message: 'Refresh token has expired. Please log in again.',
      });
    }

    const user = await User.findById(stored.userId);
    if (!user) {
      return res.status(401).json({
        error: 'Unauthorized',
        message: 'User account no longer exists.',
      });
    }

    const newRawRefreshToken = RefreshToken.generateRawToken();
    const newTokenHash = RefreshToken.hashToken(newRawRefreshToken);

    await Promise.all([
      RefreshToken.updateOne(
        { _id: stored._id },
        { $set: { revokedAt: new Date(), replacedByTokenHash: newTokenHash } }
      ),
      RefreshToken.create({
        userId: user._id,
        tokenHash: newTokenHash,
        familyId: stored.familyId,
        deviceId: stored.deviceId,
        clientType: stored.clientType,
        expiresAt: new Date(Date.now() + REFRESH_TOKEN_TTL_MS),
      }),
    ]);

    const newAccessToken = generateToken(user, { clientType: stored.clientType });

    res.status(200).json({
      token: newAccessToken,
      refreshToken: newRawRefreshToken,
      user: {
        id: user.id,
        name: user.name,
        email: user.email,
      },
    });
  } catch (error) {
    next(error);
  }
}

/**
 * POST /api/auth/logout
 */
export async function logout(req, res, next) {
  try {
    const rawRefreshToken = req.body?.refreshToken;
    if (typeof rawRefreshToken === 'string' && rawRefreshToken.trim()) {
      const tokenHash = RefreshToken.hashToken(rawRefreshToken.trim());
      await RefreshToken.updateOne(
        { tokenHash, revokedAt: null },
        { $set: { revokedAt: new Date() } }
      );
    }

    res.status(200).json({
      status: 'ok',
      message: 'Logged out successfully.',
    });
  } catch (error) {
    next(error);
  }
}

/**
 * POST /api/auth/forgot-password
 */
export async function forgotPassword(req, res, next) {
  try {
    const email = typeof req.body?.email === 'string' ? req.body.email.trim().toLowerCase() : '';
    if (!email || !EMAIL_REGEX.test(email)) {
      return res.status(400).json({
        error: 'Validation Error',
        message: 'Please provide a valid email address.',
      });
    }

    const genericMessage =
      'If an account exists for that email, password reset instructions have been prepared.';

    const user = await User.findOne({ email });
    if (!user) {
      return res.status(200).json({ status: 'ok', message: genericMessage });
    }

    const resetCode = String(crypto.randomInt(100000, 999999));
    user.passwordResetTokenHash = RefreshToken.hashToken(resetCode);
    user.passwordResetExpiresAt = new Date(Date.now() + PASSWORD_RESET_TTL_MS);
    await user.save();

    const responseBody = {
      status: 'ok',
      message: genericMessage,
    };
    if (!env.isProduction) {
      responseBody.devResetCode = resetCode;
    }

    res.status(200).json(responseBody);
  } catch (error) {
    next(error);
  }
}

/**
 * POST /api/auth/reset-password
 */
export async function resetPassword(req, res, next) {
  try {
    const email = typeof req.body?.email === 'string' ? req.body.email.trim().toLowerCase() : '';
    const code = typeof req.body?.code === 'string' ? req.body.code.trim() : '';
    const newPassword = req.body?.newPassword;

    if (
      !email ||
      !EMAIL_REGEX.test(email) ||
      !code ||
      typeof newPassword !== 'string' ||
      newPassword.length < MIN_PASSWORD_LENGTH ||
      newPassword.length > 128
    ) {
      return res.status(400).json({
        error: 'Validation Error',
        message: `Valid email, reset code, and new password (${MIN_PASSWORD_LENGTH}-128 chars) are required.`,
      });
    }

    const codeHash = RefreshToken.hashToken(code);
    const user = await User.findOne({
      email,
      passwordResetTokenHash: codeHash,
      passwordResetExpiresAt: { $gt: new Date() },
    });

    if (!user) {
      return res.status(400).json({
        error: 'Invalid Reset Code',
        message: 'The reset code is invalid or has expired.',
      });
    }

    user.passwordHash = await User.hashPassword(newPassword);
    user.passwordResetTokenHash = null;
    user.passwordResetExpiresAt = null;
    user.failedLoginAttempts = 0;
    user.lockUntil = null;
    user.mobileTokenVersion = (user.mobileTokenVersion || 0) + 1;
    await user.save();

    await RefreshToken.updateMany(
      { userId: user._id, revokedAt: null },
      { $set: { revokedAt: new Date() } }
    );

    await recordAuditEvent({
      userId: user._id,
      eventType: 'PASSWORD_RESET',
      clientType: 'unknown',
    });

    res.status(200).json({
      status: 'ok',
      message: 'Password updated successfully. Please log in with your new password.',
    });
  } catch (error) {
    next(error);
  }
}
