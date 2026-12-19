import { User } from '../models/User.js';
import { Expense } from '../models/Expense.js';
import { MonthlyBudget } from '../models/MonthlyBudget.js';
import { Goal } from '../models/Goal.js';
import { Subscription } from '../models/Subscription.js';
import { MobileDevice } from '../models/MobileDevice.js';
import { AuditEvent } from '../models/AuditEvent.js';
import { recordAuditEvent } from '../services/auditService.js';

/**
 * GET /api/privacy/export
 * Returns a complete, strictly owner-scoped JSON export of the authenticated user's financial data.
 * Never includes password hashes, reset tokens, or cross-user records.
 */
export async function exportUserData(req, res, next) {
  try {
    const userId = req.user.id;
    const [user, expenses, budgets, goals, subscriptions, devices] = await Promise.all([
      User.findById(userId),
      Expense.find({ userId }).sort({ date: -1 }),
      MonthlyBudget.find({ userId }).sort({ month: -1 }),
      Goal.find({ userId }).sort({ createdAt: -1 }),
      Subscription.find({ userId }).sort({ nextDueDate: 1 }),
      MobileDevice.find({ userId }).select('deviceId deviceName trackingEnabled lastSyncAt createdAt'),
    ]);

    if (!user) {
      return res.status(404).json({ error: 'Not Found', message: 'User account not found.' });
    }

    await recordAuditEvent({
      userId,
      eventType: 'DATA_EXPORT',
      clientType: req.user.clientType || 'unknown',
    });

    res.status(200).json({
      exportedAt: new Date().toISOString(),
      schemaVersion: '3.0.0',
      profile: user.toJSON(),
      counts: {
        expenses: expenses.length,
        budgets: budgets.length,
        goals: goals.length,
        subscriptions: subscriptions.length,
      },
      expenses: expenses.map((e) => e.toJSON()),
      budgets: budgets.map((b) => b.toJSON()),
      goals: goals.map((g) => g.toJSON()),
      subscriptions: subscriptions.map((s) => s.toJSON()),
      devices: devices.map((d) => d.toJSON()),
    });
  } catch (err) {
    next(err);
  }
}

/**
 * GET /api/privacy/audit-log
 * Returns the authenticated user's latest 30 security audit events (redacted metadata only).
 */
export async function getUserAuditLog(req, res, next) {
  try {
    const events = await AuditEvent.find({ userId: req.user.id })
      .sort({ createdAt: -1 })
      .limit(30)
      .lean();

    res.status(200).json({
      events: events.map((ev) => ({
        id: ev._id.toString(),
        eventType: ev.eventType,
        clientType: ev.clientType,
        deviceId: ev.deviceId,
        outcome: ev.outcome,
        createdAt: ev.createdAt,
      })),
    });
  } catch (err) {
    next(err);
  }
}
