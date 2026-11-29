import { Expense } from '../models/Expense.js';
import { MobileDevice } from '../models/MobileDevice.js';
import { User } from '../models/User.js';
import {
  ALLOWED_CATEGORIES,
  MAX_AMOUNT_PAISE,
  MAX_DESCRIPTION_LENGTH,
  isValidCalendarDate,
} from '../utils/validation.js';

const MAX_BATCH_IMPORT_SIZE = 50;

/**
 * POST /api/mobile/transactions/import
 * Imports structured transactions extracted locally on Android companion.
 * Never receives raw SMS content.
 */
export async function importTransactions(req, res, next) {
  try {
    const userId = req.user.id;
    const { deviceId, deviceName, transactions } = req.body || {};

    if (!deviceId || typeof deviceId !== 'string' || !deviceId.trim()) {
      return res.status(400).json({
        error: 'Validation Error',
        message: 'deviceId is required.',
      });
    }

    if (!Array.isArray(transactions)) {
      return res.status(400).json({
        error: 'Validation Error',
        message: 'transactions must be an array of parsed transaction objects.',
      });
    }

    if (transactions.length > MAX_BATCH_IMPORT_SIZE) {
      return res.status(400).json({
        error: 'Validation Error',
        message: `Batch import cannot exceed ${MAX_BATCH_IMPORT_SIZE} transactions per request.`,
      });
    }

    let importedCount = 0;
    let duplicatesSkipped = 0;
    let failedCount = 0;
    const importedIds = [];

    for (const txn of transactions) {
      if (!txn || typeof txn !== 'object') {
        failedCount++;
        continue;
      }

      // Accept integer amountPaise or numeric rupees amount
      let amountPaise = Number(txn.amountPaise);
      if (!Number.isFinite(amountPaise) && txn.amount !== undefined) {
        const rupees = Number(txn.amount);
        if (Number.isFinite(rupees)) {
          amountPaise = Math.round(rupees * 100);
        }
      }
      if (
        !Number.isInteger(amountPaise) ||
        amountPaise <= 0 ||
        amountPaise > MAX_AMOUNT_PAISE
      ) {
        failedCount++;
        continue;
      }

      // Accept YYYY-MM-DD date or ISO transactionDate
      let dateStr = typeof txn.date === 'string' ? txn.date.trim() : '';
      if (!dateStr && typeof txn.transactionDate === 'string') {
        dateStr = txn.transactionDate.trim().slice(0, 10);
      }
      if (!isValidCalendarDate(dateStr)) {
        failedCount++;
        continue;
      }

      // Two-Tier Deduplication
      // 1. Transaction Reference (UTR) check
      if (txn.transactionReference && typeof txn.transactionReference === 'string') {
        const existingRef = await Expense.findOne({
          userId,
          transactionReference: txn.transactionReference.trim(),
        });
        if (existingRef) {
          duplicatesSkipped++;
          continue;
        }
      }

      // 2. SHA-256 Fingerprint check (fallback when reference is omitted)
      if (txn.fingerprint && typeof txn.fingerprint === 'string') {
        const existingFp = await Expense.findOne({
          userId,
          fingerprint: txn.fingerprint.trim(),
        });
        if (existingFp) {
          duplicatesSkipped++;
          continue;
        }
      }

      // Category sanitization
      let category = 'Other';
      if (txn.category && typeof txn.category === 'string') {
        const matched = ALLOWED_CATEGORIES.find(
          (c) => c.toLowerCase() === txn.category.trim().toLowerCase()
        );
        if (matched) category = matched;
      }

      // Clean description
      const merchant = txn.merchant ? String(txn.merchant).trim().slice(0, 100) : null;
      const method = txn.paymentMethod ? String(txn.paymentMethod).trim() : 'OTHER';
      const cleanDesc = (
        merchant ? `${merchant} (${method})` : `SMS Import: ${category}`
      ).slice(0, MAX_DESCRIPTION_LENGTH);

      const newExpense = new Expense({
        userId,
        amountPaise,
        category,
        date: dateStr,
        description: cleanDesc,
        source: 'sms',
        merchant,
        paymentMethod: ['UPI', 'DEBIT_CARD', 'CREDIT_CARD', 'NET_BANKING', 'ATM', 'OTHER'].includes(method)
          ? method
          : 'OTHER',
        transactionReference: txn.transactionReference ? String(txn.transactionReference).trim() : null,
        fingerprint: txn.fingerprint ? String(txn.fingerprint).trim() : null,
        rawSender: txn.rawSender ? String(txn.rawSender).trim().slice(0, 20) : null,
        transactionType: ['expense', 'income', 'refund', 'cash_withdrawal'].includes(txn.type)
          ? txn.type
          : 'expense',
        bank: txn.bank ? String(txn.bank).trim().slice(0, 60) : null,
        currency: txn.currency ? String(txn.currency).trim().toUpperCase().slice(0, 5) : 'INR',
      });

      try {
        const saved = await newExpense.save();
        importedIds.push(saved.id);
        importedCount++;
      } catch (saveErr) {
        // Atomic duplicate protection: catch MongoDB E11000 unique index collision on concurrent retries
        if (saveErr && saveErr.code === 11000) {
          duplicatesSkipped++;
          continue;
        }
        throw saveErr;
      }
    }

    // Update / Register MobileDevice tracking record without overwriting deviceName if omitted
    const deviceUpdates = {
      userId,
      deviceId: deviceId.trim(),
      smsTrackingEnabled: true,
      lastSyncAt: new Date(),
      $inc: { totalImportedCount: importedCount },
    };
    if (deviceName && typeof deviceName === 'string' && deviceName.trim()) {
      deviceUpdates.deviceName = deviceName.trim();
    }

    await MobileDevice.findOneAndUpdate(
      { userId, deviceId: deviceId.trim() },
      deviceUpdates,
      { upsert: true, new: true, setDefaultsOnInsert: true }
    );

    res.status(200).json({
      status: 'ok',
      imported: importedCount,
      duplicatesSkipped,
      failed: failedCount,
      importedIds,
    });
  } catch (error) {
    next(error);
  }
}

/**
 * GET /api/mobile/sync/status
 * Returns connection, sync status, and recent SMS-imported transactions.
 */
export async function getSyncStatus(req, res, next) {
  try {
    const userId = req.user.id;

    const device = await MobileDevice.findOne({ userId }).sort({ lastSyncAt: -1 });

    const recentImports = await Expense.find({ userId, source: 'sms' })
      .sort({ createdAt: -1 })
      .limit(10);

    res.status(200).json({
      isDeviceConnected: Boolean(device),
      device: device
        ? {
            deviceId: device.deviceId,
            deviceName: device.deviceName,
            smsTrackingEnabled: device.smsTrackingEnabled,
            lastSyncAt: device.lastSyncAt,
            totalImportedCount: device.totalImportedCount,
          }
        : null,
      recentImports,
    });
  } catch (error) {
    next(error);
  }
}

/**
 * GET /api/mobile/settings
 */
export async function getSettings(req, res, next) {
  try {
    const userId = req.user.id;
    const device = await MobileDevice.findOne({ userId }).sort({ lastSyncAt: -1 });

    res.status(200).json({
      smsTrackingEnabled: device ? device.smsTrackingEnabled : false,
      deviceName: device ? device.deviceName : null,
      lastSyncAt: device ? device.lastSyncAt : null,
    });
  } catch (error) {
    next(error);
  }
}

/**
 * PUT /api/mobile/settings
 */
export async function updateSettings(req, res, next) {
  try {
    const userId = req.user.id;
    const { smsTrackingEnabled, deviceName } = req.body || {};

    const updates = {};
    if (typeof smsTrackingEnabled === 'boolean') {
      updates.smsTrackingEnabled = smsTrackingEnabled;
    }
    if (typeof deviceName === 'string' && deviceName.trim()) {
      updates.deviceName = deviceName.trim();
    }

    const updated = await MobileDevice.findOneAndUpdate(
      { userId },
      { $set: updates },
      { new: true }
    );

    res.status(200).json({
      status: 'ok',
      settings: updated,
    });
  } catch (error) {
    next(error);
  }
}

/**
 * DELETE /api/mobile/disconnect
 * Disconnects companion device pairing without affecting existing expenses.
 */
export async function disconnectDevice(req, res, next) {
  try {
    const userId = req.user.id;
    await Promise.all([
      MobileDevice.deleteMany({ userId }),
      // Cryptographically revoke all previously issued Android companion JWTs
      User.updateOne({ _id: userId }, { $inc: { mobileTokenVersion: 1 } }),
    ]);

    res.status(200).json({
      status: 'ok',
      message: 'Companion device disconnected and mobile tokens revoked. Existing transactions preserved.',
    });
  } catch (error) {
    next(error);
  }
}
