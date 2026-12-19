import crypto from 'node:crypto';
import { User } from '../models/User.js';
import { RefreshToken } from '../models/RefreshToken.js';
import { generateToken } from '../middleware/auth.js';
import { env } from '../config/env.js';

const EMAIL_REGEX = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;
const REFRESH_TOKEN_TTL_MS = 30 * 24 * 60 * 60 * 1000; // 30 days
const PASSWORD_RESET_TTL_MS = 15 * 60 * 1000; // 15 minutes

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
 * Register a new individual user account.
 */
export async function register(req, res, next) {
  try {
    const { name, email, password } = req.body || {};

    // Validate name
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

    // Validate email
    if (!email || typeof email !== 'string' || !EMAIL_REGEX.test(email.trim().toLowerCase())) {
      return res.status(400).json({
        error: 'Validation Error',
        message: 'Please provide a valid email address.',
      });
    }

    const cleanEmail = email.trim().toLowerCase();

    // Validate password
    if (!password || typeof password !== 'string' || password.length < 6) {
      return res.status(400).json({
        error: 'Validation Error',
        message: 'Password must be at least 6 characters long.',
      });
    }

    if (password.length > 128) {
      return res.status(400).json({
        error: 'Validation Error',
        message: 'Password cannot exceed 128 characters.',
      });
    }

    // Check if account already exists
    const existingUser = await User.findOne({ email: cleanEmail });
    if (existingUser) {
      return res.status(409).json({
        error: 'Account Exists',
        message: 'An account with this email address already exists. Please log in instead.',
      });
    }

    // Hash password and save new individual user
    const passwordHash = await User.hashPassword(password);
    const user = await User.create({
      name: name.trim(),
      email: cleanEmail,
      passwordHash,
    });

    const clientType = req.body?.clientType === 'android' ? 'android' : 'web';
    const token = generateToken(user, { clientType });
    const refreshToken = await issueRefreshToken(user, {
      clientType,
      deviceId: req.body?.deviceId,
    });

    res.status(201).json({
      message: 'Account created successfully.',
      token,
      refreshToken,
      user: {
        id: user.id,
        name: user.name,
        email: user.email,
        createdAt: user.createdAt,
      },
    });
  } catch (error) {
    next(error);
  }
}

/**
 * POST /api/auth/login
 * Authenticate existing user with email and password.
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

    if (!user) {
      return res.status(401).json({
        error: 'Unauthorized',
        message: 'Invalid email or password. Please verify your credentials and try again.',
      });
    }

    const isMatch = await user.comparePassword(password);
    if (!isMatch) {
      return res.status(401).json({
        error: 'Unauthorized',
        message: 'Invalid email or password. Please verify your credentials and try again.',
      });
    }

    const effectiveClientType = clientType === 'android' ? 'android' : 'web';
    const token = generateToken(user, { clientType: effectiveClientType });
    const refreshToken = await issueRefreshToken(user, {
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
        createdAt: user.createdAt,
      },
    });
  } catch (error) {
    next(error);
  }
}

/**
 * GET /api/auth/me
 * Retrieve profile of authenticated user.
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
        createdAt: user.createdAt,
      },
    });
  } catch (error) {
    next(error);
  }
}

/**
 * POST /api/auth/refresh
 * Rotates a valid refresh token into a fresh access token + refresh token pair.
 * Implements reuse detection: replaying a revoked token revokes the entire token family.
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

    // Reuse detection: if an already-revoked token is replayed, compromise is suspected -> revoke whole family
    if (stored.revokedAt) {
      await RefreshToken.updateMany(
        { familyId: stored.familyId, revokedAt: null },
        { $set: { revokedAt: new Date() } }
      );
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

    // Issue replacement refresh token in the same family and atomically revoke the old token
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
 * Revokes the provided refresh token cleanly.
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
 * Generates a short-lived hashed password reset code without leaking account existence.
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
    // Expose reset code strictly in non-production environments for automated/local verification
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
 * Verifies reset code, updates password hash, and revokes all active refresh & mobile tokens.
 */
export async function resetPassword(req, res, next) {
  try {
    const email = typeof req.body?.email === 'string' ? req.body.email.trim().toLowerCase() : '';
    const code = typeof req.body?.code === 'string' ? req.body.code.trim() : '';
    const newPassword = req.body?.newPassword;

    if (!email || !EMAIL_REGEX.test(email) || !code || typeof newPassword !== 'string' || newPassword.length < 6 || newPassword.length > 128) {
      return res.status(400).json({
        error: 'Validation Error',
        message: 'Valid email, reset code, and new password (6-128 chars) are required.',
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
    user.mobileTokenVersion = (user.mobileTokenVersion || 0) + 1;
    await user.save();

    // Revoke all refresh tokens across all devices on password reset
    await RefreshToken.updateMany(
      { userId: user._id, revokedAt: null },
      { $set: { revokedAt: new Date() } }
    );

    res.status(200).json({
      status: 'ok',
      message: 'Password updated successfully. Please log in with your new password.',
    });
  } catch (error) {
    next(error);
  }
}
