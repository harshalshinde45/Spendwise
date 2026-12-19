import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import dotenv from 'dotenv';

// Determine backend/.env path reliably regardless of current working directory
const __filename = fileURLToPath(import.meta.url);
const __dirname = path.dirname(__filename);
const backendEnvPath = path.resolve(__dirname, '../../.env');

if (fs.existsSync(backendEnvPath)) {
  dotenv.config({ path: backendEnvPath });
}
// Also load any fallback .env in CWD without overriding already-set variables
dotenv.config();

const NODE_ENV = process.env.NODE_ENV || 'development';
const isProduction = NODE_ENV === 'production';

// Insecure development fallback key
const INSECURE_DEV_JWT_SECRET = 'spendwise_jwt_secret_dev_2026_secure';

let jwtSecret = process.env.JWT_SECRET?.trim() || '';

if (!jwtSecret) {
  if (isProduction) {
    console.error('[SpendWise FATAL ERROR]: JWT_SECRET is not configured in production environment.');
    console.error('Halting server startup to prevent unauthorized token forgery. Please set JWT_SECRET in environment variables.');
    process.exit(1);
  } else {
    console.warn('[SpendWise Security Notice]: JWT_SECRET is not set. Using temporary local development key. Do NOT use in production.');
    jwtSecret = INSECURE_DEV_JWT_SECRET;
  }
} else if (isProduction && jwtSecret === INSECURE_DEV_JWT_SECRET) {
  console.error('[SpendWise FATAL ERROR]: Production environment is configured with the insecure default JWT_SECRET.');
  console.error('Please configure a strong, unique secret key for JWT_SECRET.');
  process.exit(1);
}

/**
 * Validates that a MongoDB URI is present, non-placeholder, and uses a valid mongodb scheme.
 * @param {string} uri
 * @returns {{ valid: boolean, reason?: string }}
 */
export function validateMongoUri(uri) {
  if (!uri || typeof uri !== 'string' || !uri.trim()) {
    return { valid: false, reason: 'MONGODB_URI is not set.' };
  }
  const trimmed = uri.trim();
  const lower = trimmed.toLowerCase();
  if (
    lower.includes('your_mongodb_connection_string') ||
    lower.includes('<username>') ||
    lower.includes('<password>') ||
    lower.includes('<cluster>')
  ) {
    return { valid: false, reason: 'MONGODB_URI contains an unreplaced placeholder value.' };
  }
  if (!/^mongodb(\+srv)?:\/\/.+/i.test(trimmed)) {
    return { valid: false, reason: 'MONGODB_URI must start with mongodb:// or mongodb+srv://.' };
  }
  return { valid: true };
}

/**
 * Sanitizes MongoDB URI for safe logging (redacts password).
 * @param {string} uri
 * @returns {string} Redacted URI
 */
export function getSanitizedMongoUri(uri) {
  if (!uri) return '[not configured]';
  return uri.replace(/\/\/([^:@]+):([^@]+)@/, '//$1:*****@');
}

// Standardize on uppercase MONGODB_URI; warn clearly if legacy lowercase mongodb_uri was set
const mongoUri = (process.env.MONGODB_URI || '').trim();
if (!mongoUri && process.env.mongodb_uri && NODE_ENV !== 'test') {
  console.warn(
    '[SpendWise Config Warning]: Found lowercase "mongodb_uri" in environment, but SpendWise requires uppercase "MONGODB_URI". Please rename it to MONGODB_URI.'
  );
}

if (isProduction) {
  const mongoCheck = validateMongoUri(mongoUri);
  if (!mongoCheck.valid) {
    console.error(`[SpendWise FATAL ERROR]: Invalid MongoDB configuration in production — ${mongoCheck.reason}`);
    console.error('Halting server startup. Please set a valid MONGODB_URI environment variable.');
    process.exit(1);
  }
}

const GEMINI_API_KEY = (process.env.GEMINI_API_KEY || '').trim();
const GEMINI_MODEL = (process.env.GEMINI_MODEL || 'gemini-2.5-flash').trim();
const isGeminiConfigured = Boolean(GEMINI_API_KEY.length > 0);

if (!isGeminiConfigured && NODE_ENV !== 'test') {
  console.info('[SpendWise AI]: GEMINI_API_KEY is not configured. AI assistant endpoints will respond with 503 Service Unavailable.');
}

export const env = {
  PORT: parseInt(process.env.PORT, 10) || 5001,
  NODE_ENV,
  isProduction,
  BACKEND_ENV_PATH: backendEnvPath,
  MONGODB_URI: mongoUri,
  JWT_SECRET: jwtSecret,
  JWT_EXPIRES_IN: process.env.JWT_EXPIRES_IN || '7d',
  CLIENT_ORIGIN: process.env.CLIENT_ORIGIN || '',
  GEMINI_API_KEY,
  GEMINI_MODEL,
  isGeminiConfigured,
};
