import { describe, it, before, after } from 'node:test';
import assert from 'node:assert';
import request from 'supertest';
import mongoose from 'mongoose';
import { createApp } from '../src/app.js';
import { generateToken } from '../src/middleware/auth.js';
import { Expense } from '../src/models/Expense.js';
import { MobileDevice } from '../src/models/MobileDevice.js';
import { User } from '../src/models/User.js';
import { env } from '../src/config/env.js';

describe('Android Mobile Companion Integration & Deduplication (Phase 4)', () => {
  const app = createApp();

  const mockUser = {
    id: new mongoose.Types.ObjectId().toString(),
    email: 'android.tester@example.com',
    name: 'Android Tester',
  };

  const authToken = generateToken(mockUser);

  before(async () => {
    if (mongoose.connection.readyState === 0) {
      await mongoose.connect(env.MONGODB_URI);
    }
    // Sync atomic unique partial indexes cleanly
    await Expense.syncIndexes();
    // Clean up test records
    await Expense.deleteMany({ userId: mockUser.id });
    await MobileDevice.deleteMany({ userId: mockUser.id });
  });

  after(async () => {
    await Expense.deleteMany({ userId: mockUser.id });
    await MobileDevice.deleteMany({ userId: mockUser.id });
    if (mongoose.connection.readyState !== 0) {
      await mongoose.disconnect();
    }
  });

  it('rejects unauthenticated requests with 401 Unauthorized', async () => {
    const resImport = await request(app).post('/api/mobile/transactions/import').send({});
    assert.strictEqual(resImport.statusCode, 401);

    const resStatus = await request(app).get('/api/mobile/sync/status');
    assert.strictEqual(resStatus.statusCode, 401);

    const resSettings = await request(app).get('/api/mobile/settings');
    assert.strictEqual(resSettings.statusCode, 401);

    const resDisconnect = await request(app).delete('/api/mobile/disconnect');
    assert.strictEqual(resDisconnect.statusCode, 401);
  });

  it('rejects import request without deviceId with 400', async () => {
    const res = await request(app)
      .post('/api/mobile/transactions/import')
      .set('Authorization', `Bearer ${authToken}`)
      .send({ transactions: [] });

    assert.strictEqual(res.statusCode, 400);
    assert.strictEqual(res.body.error, 'Validation Error');
  });

  it('imports valid SMS transactions and registers the companion device', async () => {
    const testTxn = {
      amountPaise: 18000,
      type: 'expense',
      category: 'Food',
      merchant: 'Swiggy',
      paymentMethod: 'UPI',
      transactionReference: 'TEST_REF_001',
      fingerprint: 'test_fp_001',
      rawSender: 'HDFCBK',
      date: '2026-11-29',
    };

    const res = await request(app)
      .post('/api/mobile/transactions/import')
      .set('Authorization', `Bearer ${authToken}`)
      .send({
        deviceId: 'device-uuid-1234',
        deviceName: 'Pixel 8',
        transactions: [testTxn],
      });

    assert.strictEqual(res.statusCode, 200);
    assert.strictEqual(res.body.imported, 1);
    assert.strictEqual(res.body.duplicatesSkipped, 0);

    // Verify stored in Expense database with source='sms'
    const stored = await Expense.findOne({ userId: mockUser.id, transactionReference: 'TEST_REF_001' });
    assert.ok(stored, 'Imported expense must exist in database');
    assert.strictEqual(stored.source, 'sms');
    assert.strictEqual(stored.merchant, 'Swiggy');
    assert.strictEqual(stored.amountPaise, 18000);

    // Verify MobileDevice registered
    const device = await MobileDevice.findOne({ userId: mockUser.id, deviceId: 'device-uuid-1234' });
    assert.ok(device, 'MobileDevice record must be created');
    assert.strictEqual(device.totalImportedCount, 1);
  });

  it('deduplicates transactions with matching transactionReference (UTR)', async () => {
    const duplicateTxn = {
      amountPaise: 18000,
      type: 'expense',
      category: 'Food',
      merchant: 'Swiggy',
      paymentMethod: 'UPI',
      transactionReference: 'TEST_REF_001', // Already imported!
      fingerprint: 'test_fp_different',
      rawSender: 'HDFCBK',
      date: '2026-11-29',
    };

    const res = await request(app)
      .post('/api/mobile/transactions/import')
      .set('Authorization', `Bearer ${authToken}`)
      .send({
        deviceId: 'device-uuid-1234',
        transactions: [duplicateTxn],
      });

    assert.strictEqual(res.statusCode, 200);
    assert.strictEqual(res.body.imported, 0);
    assert.strictEqual(res.body.duplicatesSkipped, 1);
  });

  it('deduplicates transactions with matching SHA-256 fingerprint when reference is omitted', async () => {
    // First import without reference
    const noRefTxn = {
      amountPaise: 8000,
      type: 'expense',
      category: 'Food',
      merchant: 'Chai Point',
      paymentMethod: 'UPI',
      transactionReference: null,
      fingerprint: 'fp_chai_point_unique_99',
      rawSender: 'HDFCBK',
      date: '2026-11-29',
    };

    const res1 = await request(app)
      .post('/api/mobile/transactions/import')
      .set('Authorization', `Bearer ${authToken}`)
      .send({
        deviceId: 'device-uuid-1234',
        transactions: [noRefTxn],
      });

    assert.strictEqual(res1.body.imported, 1);

    // Second import of same transaction
    const res2 = await request(app)
      .post('/api/mobile/transactions/import')
      .set('Authorization', `Bearer ${authToken}`)
      .send({
        deviceId: 'device-uuid-1234',
        transactions: [noRefTxn],
      });

    assert.strictEqual(res2.body.imported, 0);
    assert.strictEqual(res2.body.duplicatesSkipped, 1);
  });

  it('returns sync status and recent imports on GET /api/mobile/sync/status', async () => {
    const res = await request(app)
      .get('/api/mobile/sync/status')
      .set('Authorization', `Bearer ${authToken}`);

    assert.strictEqual(res.statusCode, 200);
    assert.strictEqual(res.body.isDeviceConnected, true);
    assert.ok(res.body.device);
    assert.strictEqual(res.body.device.deviceName, 'Pixel 8');
    assert.ok(Array.isArray(res.body.recentImports));
    assert.strictEqual(res.body.recentImports.length, 2);
  });

  it('updates mobile tracking preferences on PUT /api/mobile/settings', async () => {
    const res = await request(app)
      .put('/api/mobile/settings')
      .set('Authorization', `Bearer ${authToken}`)
      .send({ smsTrackingEnabled: false });

    assert.strictEqual(res.statusCode, 200);

    const device = await MobileDevice.findOne({ userId: mockUser.id });
    assert.strictEqual(device.smsTrackingEnabled, false);
  });

  it('disconnects companion device without deleting user expenses', async () => {
    const res = await request(app)
      .delete('/api/mobile/disconnect')
      .set('Authorization', `Bearer ${authToken}`);

    assert.strictEqual(res.statusCode, 200);

    // Device record must be removed
    const device = await MobileDevice.findOne({ userId: mockUser.id });
    assert.strictEqual(device, null);

    // Previously synced expenses must be preserved!
    const expenseCount = await Expense.countDocuments({ userId: mockUser.id });
    assert.strictEqual(expenseCount, 2, 'Existing expenses must never be deleted on disconnect');
  });

  it('accepts rupees amount + ISO transactionDate + bank/currency and excludes refunds/income from spending analytics', async () => {
    const res = await request(app)
      .post('/api/mobile/transactions/import')
      .set('Authorization', `Bearer ${authToken}`)
      .send({
        deviceId: 'device_refund_test',
        deviceName: 'Pixel 8',
        transactions: [
          {
            amount: 350,
            type: 'refund',
            category: 'Food',
            merchant: 'Zomato',
            paymentMethod: 'UPI',
            bank: 'HDFC Bank',
            currency: 'INR',
            transactionReference: 'RF_TEST_9991',
            transactionDate: '2026-11-29T10:30:00',
          },
          {
            amount: 5000,
            type: 'income',
            category: 'Other',
            merchant: 'Salary Credit',
            paymentMethod: 'NET_BANKING',
            bank: 'SBI',
            currency: 'INR',
            transactionReference: 'INC_TEST_9992',
            transactionDate: '2026-11-29T11:00:00',
          },
        ],
      });

    assert.strictEqual(res.statusCode, 200);
    assert.strictEqual(res.body.imported, 2);

    const analyticsRes = await request(app)
      .get('/api/analytics/monthly/2026-11')
      .set('Authorization', `Bearer ${authToken}`);

    assert.strictEqual(analyticsRes.statusCode, 200);
    // Previously imported expenses in 2026-11: 18000 + 8000 = 26000 paise.
    // Refund (35000) and income (500000) MUST NOT inflate totalSpentPaise!
    assert.strictEqual(analyticsRes.body.totalSpentPaise, 26000);
  });

  it('prevents duplicate inserts under concurrent parallel retry requests (atomic deduplication)', async () => {
    const concurrentRef = `UTR_RACE_${Date.now()}`;
    const payload = {
      deviceId: 'device_race_test',
      deviceName: 'Pixel 8',
      transactions: [
        {
          amountPaise: 12500,
          type: 'expense',
          category: 'Food',
          merchant: 'Chai Point',
          paymentMethod: 'UPI',
          transactionReference: concurrentRef,
          fingerprint: `fp_race_${Date.now()}`,
          rawSender: 'VM-HDFCBK',
          date: '2026-11-29',
        },
      ],
    };

    // Fire 5 identical import requests simultaneously
    await Promise.all(
      Array.from({ length: 5 }, () =>
        request(app)
          .post('/api/mobile/transactions/import')
          .set('Authorization', `Bearer ${authToken}`)
          .send(payload)
      )
    );

    const savedCount = await Expense.countDocuments({
      userId: mockUser.id,
      transactionReference: concurrentRef,
    });
    assert.strictEqual(savedCount, 1, 'Concurrent duplicate imports must produce exactly 1 expense');
  });

  it('cryptographically revokes Android companion JWT on disconnect while keeping web JWT active', async () => {
    const email = `revoke.test.${Date.now()}@spendwise.test`;
    const passwordHash = await User.hashPassword('SecurePass123!');
    const realUser = await User.create({
      name: 'Revoke Tester',
      email,
      passwordHash,
    });

    try {
      const androidToken = generateToken(realUser, { clientType: 'android' });
      const webToken = generateToken(realUser, { clientType: 'web' });

      // Before disconnect: Android token succeeds
      const beforeRes = await request(app)
        .get('/api/mobile/sync/status')
        .set('Authorization', `Bearer ${androidToken}`);
      assert.strictEqual(beforeRes.statusCode, 200);

      // Disconnect from website using webToken
      const discRes = await request(app)
        .delete('/api/mobile/disconnect')
        .set('Authorization', `Bearer ${webToken}`);
      assert.strictEqual(discRes.statusCode, 200);

      // After disconnect: Android token is immediately revoked (401)
      const afterAndroidRes = await request(app)
        .get('/api/mobile/sync/status')
        .set('Authorization', `Bearer ${androidToken}`);
      assert.strictEqual(afterAndroidRes.statusCode, 401);
      assert.strictEqual(afterAndroidRes.body.error, 'Token Revoked');

      // Web token remains valid
      const afterWebRes = await request(app)
        .get('/api/mobile/sync/status')
        .set('Authorization', `Bearer ${webToken}`);
      assert.strictEqual(afterWebRes.statusCode, 200);
    } finally {
      await MobileDevice.deleteMany({ userId: realUser._id });
      await User.deleteOne({ _id: realUser._id });
    }
  });

  it('validates auth and month format on POST /api/ai/insights', async () => {
    const unauthRes = await request(app).post('/api/ai/insights').send({ month: '2026-11' });
    assert.strictEqual(unauthRes.statusCode, 401);

    const invalidMonthRes = await request(app)
      .post('/api/ai/insights')
      .set('Authorization', `Bearer ${authToken}`)
      .send({ month: 'bad-month' });
    assert.ok(
      invalidMonthRes.statusCode === 400 || invalidMonthRes.statusCode === 503,
      `Expected 400 or 503, got ${invalidMonthRes.statusCode}`
    );
  });
});
