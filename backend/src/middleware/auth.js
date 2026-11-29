import jwt from 'jsonwebtoken';
import { env } from '../config/env.js';
import { User } from '../models/User.js';

/**
 * Generate a signed JWT token for an authenticated user.
 * @param {Object} user
 * @param {{ clientType?: 'web' | 'android' }} [options]
 */
export function generateToken(user, options = {}) {
  const clientType = options.clientType === 'android' ? 'android' : 'web';
  const payload = {
    id: user.id || user._id.toString(),
    email: user.email,
    name: user.name,
    clientType,
    mtv: Number.isInteger(user.mobileTokenVersion) ? user.mobileTokenVersion : 0,
  };

  return jwt.sign(payload, env.JWT_SECRET, {
    expiresIn: env.JWT_EXPIRES_IN,
  });
}

/**
 * Express middleware to enforce authentication and extract user identity.
 */
export function requireAuth(req, res, next) {
  try {
    const authHeader = req.headers.authorization || req.headers.Authorization;

    if (!authHeader || typeof authHeader !== 'string' || !authHeader.startsWith('Bearer ')) {
      return res.status(401).json({
        error: 'Unauthorized',
        message: 'Authentication required. Please log in to access your financial workspace.',
      });
    }

    const token = authHeader.split(' ')[1];
    if (!token) {
      return res.status(401).json({
        error: 'Unauthorized',
        message: 'Authentication token missing.',
      });
    }

    const decoded = jwt.verify(token, env.JWT_SECRET);
    req.user = {
      id: decoded.id,
      email: decoded.email,
      name: decoded.name,
      clientType: decoded.clientType || 'web',
      mtv: Number.isInteger(decoded.mtv) ? decoded.mtv : 0,
    };

    next();
  } catch (err) {
    if (err.name === 'TokenExpiredError') {
      return res.status(401).json({
        error: 'Unauthorized',
        message: 'Your session has expired. Please log in again to continue.',
      });
    }
    return res.status(401).json({
      error: 'Unauthorized',
      message: 'Invalid or malformed authentication token. Please log in again.',
    });
  }
}

/**
 * Middleware to enforce cryptographic revocation of disconnected Android companion tokens.
 * Web sessions remain unaffected when a mobile companion is unlinked.
 */
export async function requireActiveMobileToken(req, res, next) {
  try {
    if (req.user?.clientType !== 'android') {
      return next();
    }

    const user = await User.findById(req.user.id).select('mobileTokenVersion').lean();
    if (!user) {
      return res.status(401).json({
        error: 'Unauthorized',
        message: 'Account no longer exists.',
      });
    }

    const currentVersion = Number.isInteger(user.mobileTokenVersion) ? user.mobileTokenVersion : 0;
    if (req.user.mtv !== currentVersion) {
      return res.status(401).json({
        error: 'Token Revoked',
        message: 'This companion device has been disconnected. Please sign in again to reconnect.',
      });
    }

    return next();
  } catch (err) {
    return next(err);
  }
}
