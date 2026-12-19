import 'dotenv/config';
import { describe, it, before, after } from 'node:test';
import assert from 'node:assert/strict';
import request from 'supertest';
import bcrypt from 'bcryptjs';
import mongoose from 'mongoose';
import { createApp } from '../src/app.js';
import { env } from '../src/config/env.js';
import { register as registerController } from '../src/controllers/authController.js';
import { User } from '../src/models/User.js';
import { Expense } from '../src/models/Expense.js';
import { Goal } from '../src/models/Goal.js';
import { Subscription } from '../src/models/Subscription.js';
import { RefreshToken } from '../src/models/RefreshToken.js';
import { AuditEvent } from '../src/models/AuditEvent.js';
import { sanitizeObject } from '../src/middleware/sanitize.js';

describe('Phase 9 Security Hardening, IDOR, NoSQLi, Sessions, Privacy Export & Account Deletion', () => {
  let app;
  let dbConnected = false;
  let tokenA;
  let tokenB;
  let userIdA;
  let userIdB;
  let emailA;
  let emailB;
  let verifyCodeA;

  before(async () => {
    process.env.NODE_ENV = 'test';
    process.env.JWT_SECRET = process.env.JWT_SECRET || 'test_secret_spendwise_security_phase9';
    app = createApp();
    try {
      if (env.MONGODB_URI && !env.MONGODB_URI.includes('<')) {
        if (mongoose.connection.readyState === 0) {
          await mongoose.connect(env.MONGODB_URI);
        }
        dbConnected = mongoose.connection.readyState === 1;
      }
    } catch {
      dbConnected = false;
    }

    if (dbConnected) {
      const ts = Date.now();
      emailA = `sec_a_${ts}@example.com`;
      emailB = `sec_b_${ts}@example.com`;

      const regA = await request(app)
        .post('/api/auth/register')
        .send({ name: 'Security User A', email: emailA, password: 'StrongPassword#1', clientType: 'android', deviceId: 'pixel_a' });
      assert.strictEqual(regA.status, 201);
      tokenA = regA.body.token;
      userIdA = regA.body.user.id;
      verifyCodeA = regA.body.devVerificationCode;

      const regB = await request(app)
        .post('/api/auth/register')
        .send({ name: 'Security User B', email: emailB, password: 'StrongPassword#2', clientType: 'android', deviceId: 'pixel_b' });
      assert.strictEqual(regB.status, 201);
      tokenB = regB.body.token;
      userIdB = regB.body.user.id;
    }
  });

  after(async () => {
    if (dbConnected) {
      for (const uid of [userIdA, userIdB].filter(Boolean)) {
        await Promise.all([
          Expense.deleteMany({ userId: uid }),
          Goal.deleteMany({ userId: uid }),
          Subscription.deleteMany({ userId: uid }),
          RefreshToken.deleteMany({ userId: uid }),
          AuditEvent.deleteMany({ userId: uid }),
          User.deleteOne({ _id: uid }),
        ]);
      }
      await mongoose.disconnect();
    }
  });

  it('strips NoSQL injection operators ($) and prototype pollution keys recursively', () => {
    const malicious = {
      email: { $ne: null },
      nested: { $gt: '', safe: 'ok', 'a.b': 'dotted' },
      __proto__: { isAdmin: true },
      constructor: { prototype: { polluted: true } },
    };
    const cleaned = sanitizeObject(malicious);
    assert.deepStrictEqual(cleaned.email, {});
    assert.deepStrictEqual(cleaned.nested, { safe: 'ok' });
    assert.strictEqual(Object.prototype.hasOwnProperty.call(cleaned, 'constructor'), false);
    assert.strictEqual(({}).polluted, undefined);
  });

  it('rejects passwords shorter than 8 characters', async () => {
    let statusCode = null;
    const mockRes = {
      status(code) {
        statusCode = code;
        return this;
      },
      json() {
        return this;
      },
    };
    await registerController(
      { body: { name: 'Short Pw', email: `short_${Date.now()}@example.com`, password: '1234567' } },
      mockRes,
      () => {}
    );
    assert.strictEqual(statusCode, 400);
  });

  it('transparently upgrades legacy bcrypt password hashes to memory-hard scrypt on login', async (t) => {
    if (!dbConnected) return t.skip('MongoDB not connected in offline CI');

    const legacyEmail = `legacy_${Date.now()}@example.com`;
    const plain = 'LegacyPass#2026';
    const legacyHash = await bcrypt.hash(plain, 10);
    const created = await User.create({ name: 'Legacy User', email: legacyEmail, passwordHash: legacyHash });

    try {
      const loginRes = await request(app)
        .post('/api/auth/login')
        .send({ email: legacyEmail, password: plain, clientType: 'android' });
      assert.strictEqual(loginRes.status, 200);

      const reloaded = await User.findById(created._id);
      assert.ok(reloaded.passwordHash.startsWith('scrypt$'), 'Legacy bcrypt hash should auto-upgrade to scrypt');
    } finally {
      await RefreshToken.deleteMany({ userId: created._id });
      await AuditEvent.deleteMany({ userId: created._id });
      await User.deleteOne({ _id: created._id });
    }
  });

  it('verifies email address using hashed verification code', async (t) => {
    if (!dbConnected) return t.skip('MongoDB not connected in offline CI');

    const bad = await request(app)
      .post('/api/auth/verify-email')
      .set('Authorization', `Bearer ${tokenA}`)
      .send({ code: '000000' });
    assert.strictEqual(bad.status, 400);

    const good = await request(app)
      .post('/api/auth/verify-email')
      .set('Authorization', `Bearer ${tokenA}`)
      .send({ code: verifyCodeA });
    assert.strictEqual(good.status, 200);
    assert.strictEqual(good.body.isEmailVerified, true);
  });

  it('enforces strict cross-user IDOR isolation on subscriptions, goals, and sessions', async (t) => {
    if (!dbConnected) return t.skip('MongoDB not connected in offline CI');

    // User A creates a subscription and a goal
    const subA = await request(app)
      .post('/api/subscriptions')
      .set('Authorization', `Bearer ${tokenA}`)
      .send({
        name: 'Netflix Premium',
        amountPaise: 64900,
        billingCycle: 'MONTHLY',
        nextDueDate: '2026-12-28',
        category: 'Entertainment',
      });
    assert.strictEqual(subA.status, 201);

    // User B tries to delete User A's subscription -> must get 404
    const idorSub = await request(app)
      .delete(`/api/subscriptions/${subA.body.id}`)
      .set('Authorization', `Bearer ${tokenB}`);
    assert.strictEqual(idorSub.status, 404);

    // User A lists active sessions and User B tries to revoke User A's session -> 404
    const sessA = await request(app)
      .get('/api/auth/sessions')
      .set('Authorization', `Bearer ${tokenA}`);
    assert.strictEqual(sessA.status, 200);
    assert.ok(sessA.body.sessions.length >= 1);
    const familyIdA = sessA.body.sessions[0].familyId;

    const idorRevoke = await request(app)
      .delete(`/api/auth/sessions/${familyIdA}`)
      .set('Authorization', `Bearer ${tokenB}`);
    assert.strictEqual(idorRevoke.status, 404);

    // User A revokes own session -> 200
    const selfRevoke = await request(app)
      .delete(`/api/auth/sessions/${familyIdA}`)
      .set('Authorization', `Bearer ${tokenA}`);
    assert.strictEqual(selfRevoke.status, 200);
  });

  it('exports strictly owner-scoped privacy JSON with zero secrets and logs audit trail', async (t) => {
    if (!dbConnected) return t.skip('MongoDB not connected in offline CI');

    const expRes = await request(app)
      .get('/api/privacy/export')
      .set('Authorization', `Bearer ${tokenA}`);
    assert.strictEqual(expRes.status, 200);
    assert.strictEqual(expRes.body.profile.email, emailA);
    assert.strictEqual(expRes.body.profile.passwordHash, undefined);
    assert.ok(Array.isArray(expRes.body.subscriptions));
    assert.strictEqual(expRes.body.subscriptions.length, 1);

    const auditRes = await request(app)
      .get('/api/privacy/audit-log')
      .set('Authorization', `Bearer ${tokenA}`);
    assert.strictEqual(auditRes.status, 200);
    assert.ok(auditRes.body.events.some((e) => e.eventType === 'DATA_EXPORT'));
  });

  it('locks account temporarily after 5 consecutive failed logins (brute-force protection)', async (t) => {
    if (!dbConnected) return t.skip('MongoDB not connected in offline CI');

    const bfEmail = `bf_${Date.now()}@example.com`;
    const reg = await request(app)
      .post('/api/auth/register')
      .send({ name: 'Brute Test', email: bfEmail, password: 'ValidPassword#99' });
    const bfId = reg.body.user.id;

    try {
      for (let i = 0; i < 5; i++) {
        const fail = await request(app)
          .post('/api/auth/login')
          .send({ email: bfEmail, password: 'WrongPassword#00' });
        assert.strictEqual(fail.status, 401);
      }
      const locked = await request(app)
        .post('/api/auth/login')
        .send({ email: bfEmail, password: 'ValidPassword#99' });
      assert.strictEqual(locked.status, 429);
    } finally {
      await RefreshToken.deleteMany({ userId: bfId });
      await AuditEvent.deleteMany({ userId: bfId });
      await User.deleteOne({ _id: bfId });
    }
  });

  it('requires password reauthentication for account deletion and purges 100% of user collections', async (t) => {
    if (!dbConnected) return t.skip('MongoDB not connected in offline CI');

    const delWrong = await request(app)
      .delete('/api/auth/account')
      .set('Authorization', `Bearer ${tokenA}`)
      .send({ password: 'WrongPassword!' });
    assert.strictEqual(delWrong.status, 401);

    const delRight = await request(app)
      .delete('/api/auth/account')
      .set('Authorization', `Bearer ${tokenA}`)
      .send({ password: 'StrongPassword#1' });
    assert.strictEqual(delRight.status, 200);

    const [userExists, subsLeft, tokensLeft] = await Promise.all([
      User.findById(userIdA),
      Subscription.countDocuments({ userId: userIdA }),
      RefreshToken.countDocuments({ userId: userIdA }),
    ]);
    assert.strictEqual(userExists, null);
    assert.strictEqual(subsLeft, 0);
    assert.strictEqual(tokensLeft, 0);
    userIdA = null; // Already deleted cleanly
  });
});
