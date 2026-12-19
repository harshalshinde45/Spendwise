import mongoose from 'mongoose';
import { env, validateMongoUri } from './env.js';

let isConnected = false;
let listenersRegistered = false;

function redactError(message) {
  if (!message || typeof message !== 'string') return 'Unknown database error';
  return message.replace(/mongodb(\+srv)?:\/\/[^@\s]+@/gi, 'mongodb$1://*****:*****@');
}

/**
 * Ensures obsolete indexes (such as pre-multi-user unique indexes) are safely cleaned up
 * and multi-tenant compound indexes are established.
 */
async function syncDatabaseIndexes() {
  try {
    const db = mongoose.connection.db;
    if (!db) return;

    // 1. Inspect monthlybudgets collection
    const budgetCollections = await db.listCollections({ name: 'monthlybudgets' }).toArray();
    if (budgetCollections.length > 0) {
      const budgetIndexes = await db.collection('monthlybudgets').indexes();

      const obsoleteMonthIdx = budgetIndexes.find(
        (idx) => idx.name === 'month_1' || (idx.key && idx.key.month === 1 && !idx.key.userId && idx.unique)
      );

      if (obsoleteMonthIdx) {
        console.log(`[SpendWise Database] Dropping obsolete single-tenant index '${obsoleteMonthIdx.name}' on monthlybudgets...`);
        await db.collection('monthlybudgets').dropIndex(obsoleteMonthIdx.name).catch((e) => {
          console.warn('[SpendWise Database] Notice dropping obsolete index:', redactError(e.message));
        });
      }

      const hasCompoundIndex = budgetIndexes.some(
        (idx) => idx.key && idx.key.userId === 1 && idx.key.month === 1 && idx.unique
      );
      if (!hasCompoundIndex) {
        await db.collection('monthlybudgets').createIndex({ userId: 1, month: 1 }, { unique: true });
      }

      const orphanCount = await db.collection('monthlybudgets').countDocuments({ userId: { $in: [null, undefined] } });
      if (orphanCount > 0) {
        const firstUser = await db.collection('users').findOne({});
        if (firstUser) {
          await db.collection('monthlybudgets').updateMany(
            { userId: { $in: [null, undefined] } },
            { $set: { userId: firstUser._id } }
          );
        }
      }
    }

    // 2. Inspect expenses collection for legacy unassigned expenses
    const expCollections = await db.listCollections({ name: 'expenses' }).toArray();
    if (expCollections.length > 0) {
      const orphanExpenses = await db.collection('expenses').countDocuments({ userId: { $in: [null, undefined] } });
      if (orphanExpenses > 0) {
        const firstUser = await db.collection('users').findOne({});
        if (firstUser) {
          await db.collection('expenses').updateMany(
            { userId: { $in: [null, undefined] } },
            { $set: { userId: firstUser._id } }
          );
        }
      }
    }
  } catch (syncErr) {
    console.warn('[SpendWise Database] Index synchronization note:', redactError(syncErr.message));
  }
}

function registerConnectionListeners() {
  if (listenersRegistered) return;
  listenersRegistered = true;

  mongoose.connection.on('connected', () => {
    isConnected = true;
    if (env.NODE_ENV !== 'test') {
      console.log('[SpendWise Backend] MongoDB connection established.');
    }
  });

  mongoose.connection.on('reconnected', () => {
    isConnected = true;
    if (env.NODE_ENV !== 'test') {
      console.log('[SpendWise Backend] MongoDB connection re-established.');
    }
  });

  mongoose.connection.on('error', (err) => {
    isConnected = false;
    console.error('[SpendWise Backend] MongoDB connection error:', redactError(err.message));
  });

  mongoose.connection.on('disconnected', () => {
    isConnected = false;
    if (env.NODE_ENV !== 'test') {
      console.warn('[SpendWise Backend] MongoDB disconnected.');
    }
  });
}

function sleep(ms) {
  return new Promise((resolve) => setTimeout(resolve, ms));
}

/**
 * Initialize MongoDB connection using Mongoose with validation and bounded retries.
 * @param {string} [uri=env.MONGODB_URI] - MongoDB connection string
 * @param {{ maxRetries?: number, retryDelayMs?: number }} [options]
 * @returns {Promise<boolean>} Whether connection succeeded
 */
export async function connectDatabase(uri = env.MONGODB_URI, { maxRetries = 3, retryDelayMs = 2000 } = {}) {
  const validation = validateMongoUri(uri);
  if (!validation.valid) {
    console.error(`[SpendWise Backend] Database configuration invalid: ${validation.reason}`);
    isConnected = false;
    return false;
  }

  if (mongoose.connection.readyState === 1) {
    isConnected = true;
    return true;
  }

  mongoose.set('strictQuery', true);
  registerConnectionListeners();

  const attempts = env.NODE_ENV === 'test' ? 1 : Math.max(1, maxRetries);

  for (let attempt = 1; attempt <= attempts; attempt++) {
    try {
      await mongoose.connect(uri.trim(), {
        serverSelectionTimeoutMS: 15000,
        connectTimeoutMS: 15000,
        socketTimeoutMS: 45000,
        maxPoolSize: 10,
      });

      isConnected = mongoose.connection.readyState === 1;
      if (isConnected) {
        await syncDatabaseIndexes();
        return true;
      }
    } catch (error) {
      isConnected = false;
      console.error(
        `[SpendWise Backend] MongoDB connection attempt ${attempt}/${attempts} failed:`,
        redactError(error.message)
      );
      if (attempt < attempts) {
        const waitMs = retryDelayMs * attempt;
        console.warn(`[SpendWise Backend] Retrying MongoDB connection in ${waitMs}ms...`);
        await sleep(waitMs);
      }
    }
  }

  return false;
}

/**
 * Gracefully close database connection.
 */
export async function disconnectDatabase() {
  if (mongoose.connection.readyState !== 0) {
    await mongoose.disconnect();
    isConnected = false;
  }
}

/**
 * Check if database is currently connected and operational.
 * @returns {boolean}
 */
export function isDbConnected() {
  return mongoose.connection.readyState === 1;
}

/**
 * Express middleware to ensure database is connected before executing stateful operations.
 * Returns 503 Service Unavailable if database is unreachable.
 */
export function requireDatabase(req, res, next) {
  if (!isDbConnected()) {
    return res.status(503).json({
      error: 'Database Unavailable',
      message: env.isProduction
        ? 'Database service is temporarily unavailable. Please try again in a moment.'
        : 'The operation cannot be completed because the MongoDB database is not connected. Please verify MONGODB_URI in backend/.env and your Atlas Network Access IP whitelist.',
    });
  }
  next();
}
