import { describe, it, before, after } from 'node:test';
import assert from 'node:assert';
import request from 'supertest';
import mongoose from 'mongoose';
import { createApp } from '../src/app.js';
import { env } from '../src/config/env.js';
import { User } from '../src/models/User.js';
import { RefreshToken } from '../src/models/RefreshToken.js';
import { Expense } from '../src/models/Expense.js';
import { MonthlyBudget } from '../src/models/MonthlyBudget.js';

describe('Offline-First Sync, Refresh Token Rotation, Category Budgets & User Isolation', () => {
  const app = createApp();
  const suffix = Date.now();
  const emailA = `android.usera.${suffix}@spendwise.test`;
  const emailB = `android.userb.${suffix}@spendwise.test`;
  let userAId = null;
  let userBId = null;
  let tokenA = null;
  let refreshA = null;
  let tokenB = null;

  before(async () => {
    if (mongoose.connection.readyState === 0) {
      await mongoose.connect(env.MONGODB_URI);
    }
    await Expense.syncIndexes();
  });

  after(async () => {
    const ids = [userAId, userBId].filter(Boolean);
    if (ids.length > 0) {
      await Promise.all([
        Expense.deleteMany({ userId: { $in: ids } }),
        MonthlyBudget.deleteMany({ userId: { $in: ids } }),
        RefreshToken.deleteMany({ userId: { $in: ids } }),
        User.deleteMany({ _id: { $in: ids } }),
      ]);
    }
    if (mongoose.connection.readyState !== 0) {
      await mongoose.disconnect();
    }
  });

  it('registers users and issues access + refresh tokens', async () => {
    const resA = await request(app)
      .post('/api/auth/register')
      .send({ name: 'User Alpha', email: emailA, password: 'Password123!', clientType: 'android', deviceId: 'dev_a' });
    assert.strictEqual(resA.statusCode, 201);
    assert.ok(resA.body.token);
    assert.ok(resA.body.refreshToken);
    userAId = resA.body.user.id;
    tokenA = resA.body.token;
    refreshA = resA.body.refreshToken;

    const resB = await request(app)
      .post('/api/auth/register')
      .send({ name: 'User Beta', email: emailB, password: 'Password123!', clientType: 'android', deviceId: 'dev_b' });
    assert.strictEqual(resB.statusCode, 201);
    userBId = resB.body.user.id;
    tokenB = resB.body.token;
  });

  it('rotates refresh tokens and detects token replay attacks', async () => {
    const oldRefresh = refreshA;
    const res1 = await request(app)
      .post('/api/auth/refresh')
      .send({ refreshToken: oldRefresh });
    assert.strictEqual(res1.statusCode, 200);
    assert.ok(res1.body.token);
    assert.ok(res1.body.refreshToken);
    assert.notStrictEqual(res1.body.refreshToken, oldRefresh);
    const rotatedRefresh = res1.body.refreshToken;

    // Replaying the revoked oldRefresh must trigger reuse detection and revoke rotatedRefresh too
    const replayRes = await request(app)
      .post('/api/auth/refresh')
      .send({ refreshToken: oldRefresh });
    assert.strictEqual(replayRes.statusCode, 401);
    assert.strictEqual(replayRes.body.error, 'Token Reuse Detected');

    const compromisedRes = await request(app)
      .post('/api/auth/refresh')
      .send({ refreshToken: rotatedRefresh });
    assert.strictEqual(compromisedRes.statusCode, 401);
  });

  it('supports forgot-password and reset-password flow', async () => {
    const forgotRes = await request(app)
      .post('/api/auth/forgot-password')
      .send({ email: emailA });
    assert.strictEqual(forgotRes.statusCode, 200);
    assert.ok(forgotRes.body.devResetCode, 'Non-production env should return devResetCode');

    const resetRes = await request(app)
      .post('/api/auth/reset-password')
      .send({ email: emailA, code: forgotRes.body.devResetCode, newPassword: 'NewSecurePassword99!' });
    assert.strictEqual(resetRes.statusCode, 200);

    // Login with new password succeeds
    const loginRes = await request(app)
      .post('/api/auth/login')
      .send({ email: emailA, password: 'NewSecurePassword99!', clientType: 'android' });
    assert.strictEqual(loginRes.statusCode, 200);
    tokenA = loginRes.body.token;
    refreshA = loginRes.body.refreshToken;
  });

  it('supports idempotent offline expense creation, batch sync, conflict resolution, and deletes', async () => {
    const clientUuid = `offline-uuid-${suffix}`;

    // 1. Idempotent POST /api/expenses with same clientId twice -> 1 record
    const first = await request(app)
      .post('/api/expenses')
      .set('Authorization', `Bearer ${tokenA}`)
      .send({
        clientId: clientUuid,
        amountPaise: 42000,
        category: 'Food',
        date: '2026-12-19',
        description: 'Offline Lunch',
        transactionType: 'expense',
        paymentMethod: 'UPI',
      });
    assert.strictEqual(first.statusCode, 201);

    const retry = await request(app)
      .post('/api/expenses')
      .set('Authorization', `Bearer ${tokenA}`)
      .send({
        clientId: clientUuid,
        amountPaise: 42000,
        category: 'Food',
        date: '2026-12-19',
        description: 'Offline Lunch',
      });
    assert.strictEqual(retry.statusCode, 200);
    assert.strictEqual(retry.body.id, first.body.id);

    // 2. Batch sync: upsert new income + edit existing + stale conflict + delete
    const incomeUuid = `offline-income-${suffix}`;
    const newerTime = new Date(Date.now() + 60000).toISOString();
    const syncRes = await request(app)
      .post('/api/expenses/sync')
      .set('Authorization', `Bearer ${tokenA}`)
      .send({
        upserts: [
          {
            clientId: incomeUuid,
            amountPaise: 5000000,
            category: 'Other',
            date: '2026-12-01',
            description: 'Monthly Salary',
            transactionType: 'income',
            clientUpdatedAt: newerTime,
          },
          {
            clientId: clientUuid,
            amountPaise: 45000,
            category: 'Food',
            date: '2026-12-19',
            description: 'Offline Lunch Edited',
            clientUpdatedAt: newerTime,
          },
        ],
        deletes: [],
      });
    assert.strictEqual(syncRes.statusCode, 200);
    assert.strictEqual(syncRes.body.synced.length, 2);

    // 3. Stale client update triggers last-write-wins conflict resolution
    const staleSync = await request(app)
      .post('/api/expenses/sync')
      .set('Authorization', `Bearer ${tokenA}`)
      .send({
        upserts: [
          {
            clientId: clientUuid,
            amountPaise: 10000,
            category: 'Food',
            date: '2026-12-19',
            description: 'Stale Edit',
            clientUpdatedAt: new Date(Date.now() - 120000).toISOString(),
          },
        ],
      });
    assert.strictEqual(staleSync.statusCode, 200);
    assert.strictEqual(staleSync.body.conflicts.length, 1);
    assert.strictEqual(staleSync.body.conflicts[0].resolution, 'server_newer');

    // 4. Data isolation: User B cannot see User A's transactions
    const userBList = await request(app)
      .get('/api/expenses?month=2026-12')
      .set('Authorization', `Bearer ${tokenB}`);
    assert.strictEqual(userBList.statusCode, 200);
    assert.strictEqual(userBList.body.length, 0);

    // 5. Offline batch delete removes by clientId
    const delSync = await request(app)
      .post('/api/expenses/sync')
      .set('Authorization', `Bearer ${tokenA}`)
      .send({ deletes: [clientUuid] });
    assert.strictEqual(delSync.statusCode, 200);
    assert.strictEqual(delSync.body.deletedCount, 1);
  });

  it('persists and retrieves category-specific budgets alongside monthly budget', async () => {
    const putRes = await request(app)
      .put('/api/budgets/2026-12')
      .set('Authorization', `Bearer ${tokenA}`)
      .send({
        amountPaise: 2500000,
        categoryLimits: {
          Food: 600000,
          Transport: 300000,
        },
      });
    assert.strictEqual(putRes.statusCode, 200);
    assert.strictEqual(putRes.body.amountPaise, 2500000);
    assert.strictEqual(putRes.body.categoryLimits.Food, 600000);

    const getRes = await request(app)
      .get('/api/budgets/2026-12')
      .set('Authorization', `Bearer ${tokenA}`);
    assert.strictEqual(getRes.statusCode, 200);
    assert.strictEqual(getRes.body.categoryLimits.Transport, 300000);
  });

  it('validates auth and input on POST /api/ai/assistant', async () => {
    const unauth = await request(app).post('/api/ai/assistant').send({ question: 'How is my budget?' });
    assert.strictEqual(unauth.statusCode, 401);

    const empty = await request(app)
      .post('/api/ai/assistant')
      .set('Authorization', `Bearer ${tokenA}`)
      .send({ question: '   ' });
    assert.ok(empty.statusCode === 400 || empty.statusCode === 503);
  });
});
