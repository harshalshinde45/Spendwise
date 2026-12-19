import { Expense } from '../models/Expense.js';
import {
  validateExpenseInput,
  isValidObjectId,
  isValidMonthKey,
  ALLOWED_CATEGORIES,
} from '../utils/validation.js';

/**
 * GET /api/expenses
 * Retrieve expenses owned by the authenticated user, with optional filtering, sorting, and pagination.
 */
export async function getExpenses(req, res, next) {
  try {
    const { month, category, sort, limit, page } = req.query;
    const filter = { userId: req.user.id };

    // Efficient B-Tree date range filter
    if (month) {
      if (!isValidMonthKey(month)) {
        return res.status(400).json({
          error: 'Validation Error',
          message: 'Invalid month format. Expected YYYY-MM.',
        });
      }
      filter.date = { $gte: `${month}-01`, $lte: `${month}-31` };
    }

    // Strict category validation & sanitization
    if (category) {
      const cleanCat = String(category).trim();
      if (ALLOWED_CATEGORIES.includes(cleanCat)) {
        filter.category = cleanCat;
      }
    }

    let sortOptions = { date: -1, createdAt: -1 };
    if (sort === 'date-asc') {
      sortOptions = { date: 1, createdAt: 1 };
    } else if (sort === 'amount-desc') {
      sortOptions = { amountPaise: -1, date: -1 };
    } else if (sort === 'amount-asc') {
      sortOptions = { amountPaise: 1, date: -1 };
    }

    let query = Expense.find(filter).sort(sortOptions);

    // Optional safe pagination
    if (limit) {
      const parsedLimit = Math.min(Math.max(1, parseInt(limit, 10) || 50), 500);
      const parsedPage = Math.max(1, parseInt(page, 10) || 1);
      query = query.skip((parsedPage - 1) * parsedLimit).limit(parsedLimit);
    }

    const expenses = await query;
    res.status(200).json(expenses);
  } catch (error) {
    next(error);
  }
}

/**
 * GET /api/expenses/:id
 * Retrieve a single expense by ID, restricted to the authenticated user.
 */
export async function getExpenseById(req, res, next) {
  try {
    const { id } = req.params;

    if (!isValidObjectId(id)) {
      return res.status(400).json({
        error: 'Invalid ID',
        message: 'The requested expense ID is not a valid MongoDB ObjectId.',
      });
    }

    const expense = await Expense.findOne({ _id: id, userId: req.user.id });
    if (!expense) {
      return res.status(404).json({
        error: 'Not Found',
        message: `Expense with ID ${id} was not found.`,
      });
    }

    res.status(200).json(expense);
  } catch (error) {
    next(error);
  }
}

const ALLOWED_TXN_TYPES = ['expense', 'income', 'refund', 'cash_withdrawal'];
const ALLOWED_PAYMENT_METHODS = ['UPI', 'DEBIT_CARD', 'CREDIT_CARD', 'NET_BANKING', 'ATM', 'OTHER'];
const ALLOWED_SOURCES = ['manual', 'sms'];

function extractExtraFields(body = {}) {
  const extra = {};
  if (typeof body.transactionType === 'string' && ALLOWED_TXN_TYPES.includes(body.transactionType)) {
    extra.transactionType = body.transactionType;
  }
  if (typeof body.merchant === 'string' && body.merchant.trim()) {
    extra.merchant = body.merchant.trim().slice(0, 100);
  }
  if (typeof body.paymentMethod === 'string' && ALLOWED_PAYMENT_METHODS.includes(body.paymentMethod)) {
    extra.paymentMethod = body.paymentMethod;
  }
  if (typeof body.source === 'string' && ALLOWED_SOURCES.includes(body.source)) {
    extra.source = body.source;
  }
  if (typeof body.bank === 'string' && body.bank.trim()) {
    extra.bank = body.bank.trim().slice(0, 60);
  }
  if (typeof body.currency === 'string' && body.currency.trim()) {
    extra.currency = body.currency.trim().toUpperCase().slice(0, 5);
  }
  if (typeof body.transactionReference === 'string' && body.transactionReference.trim()) {
    extra.transactionReference = body.transactionReference.trim().slice(0, 64);
  }
  if (typeof body.fingerprint === 'string' && body.fingerprint.trim()) {
    extra.fingerprint = body.fingerprint.trim().slice(0, 128);
  }
  if (typeof body.clientId === 'string' && body.clientId.trim()) {
    extra.clientId = body.clientId.trim().slice(0, 128);
  }
  if (body.clientUpdatedAt) {
    const parsedDate = new Date(body.clientUpdatedAt);
    if (!Number.isNaN(parsedDate.getTime())) {
      extra.clientUpdatedAt = parsedDate;
    }
  }
  return extra;
}

/**
 * POST /api/expenses
 * Create a new expense belonging strictly to the authenticated user.
 * Idempotent when clientId is supplied (safe for offline-first retries).
 */
export async function createExpense(req, res, next) {
  try {
    const validation = validateExpenseInput(req.body);
    if (!validation.isValid) {
      return res.status(400).json({
        error: 'Validation Error',
        details: validation.errors,
      });
    }

    const extra = extractExtraFields(req.body);

    // Idempotency check on clientId
    if (extra.clientId) {
      const existing = await Expense.findOne({ userId: req.user.id, clientId: extra.clientId });
      if (existing) {
        return res.status(200).json(existing);
      }
    }

    const newExpense = new Expense({
      ...validation.sanitized,
      ...extra,
      userId: req.user.id,
    });

    try {
      const saved = await newExpense.save();
      res.status(201).json(saved);
    } catch (saveErr) {
      if (saveErr && saveErr.code === 11000 && extra.clientId) {
        const existing = await Expense.findOne({ userId: req.user.id, clientId: extra.clientId });
        if (existing) return res.status(200).json(existing);
      }
      throw saveErr;
    }
  } catch (error) {
    next(error);
  }
}

/**
 * PUT /api/expenses/:id
 * Update an existing expense owned by the authenticated user.
 */
export async function updateExpense(req, res, next) {
  try {
    const { id } = req.params;

    if (!isValidObjectId(id)) {
      return res.status(400).json({
        error: 'Invalid ID',
        message: 'The requested expense ID is not a valid MongoDB ObjectId.',
      });
    }

    const validation = validateExpenseInput(req.body);
    if (!validation.isValid) {
      return res.status(400).json({
        error: 'Validation Error',
        details: validation.errors,
      });
    }

    const extra = extractExtraFields(req.body);
    const updated = await Expense.findOneAndUpdate(
      { _id: id, userId: req.user.id },
      { ...validation.sanitized, ...extra },
      {
        new: true,
        runValidators: true,
      }
    );

    if (!updated) {
      return res.status(404).json({
        error: 'Not Found',
        message: `Expense with ID ${id} was not found or belongs to another user.`,
      });
    }

    res.status(200).json(updated);
  } catch (error) {
    next(error);
  }
}

/**
 * DELETE /api/expenses/:id
 * Delete an existing expense owned by the authenticated user.
 */
export async function deleteExpense(req, res, next) {
  try {
    const { id } = req.params;

    if (!isValidObjectId(id)) {
      return res.status(400).json({
        error: 'Invalid ID',
        message: 'The requested expense ID is not a valid MongoDB ObjectId.',
      });
    }

    const deleted = await Expense.findOneAndDelete({ _id: id, userId: req.user.id });
    if (!deleted) {
      return res.status(404).json({
        error: 'Not Found',
        message: `Expense with ID ${id} was not found or belongs to another user.`,
      });
    }

    res.status(200).json({
      message: 'Expense deleted successfully.',
      id,
    });
  } catch (error) {
    next(error);
  }
}

/**
 * POST /api/expenses/sync
 * Batch offline-first synchronization endpoint for the native Android app.
 * Handles idempotent upserts by clientId with last-write-wins conflict resolution, plus deletes.
 */
export async function syncExpenses(req, res, next) {
  try {
    const userId = req.user.id;
    const upserts = Array.isArray(req.body?.upserts) ? req.body.upserts : [];
    const deletes = Array.isArray(req.body?.deletes) ? req.body.deletes : [];

    if (upserts.length > 100 || deletes.length > 100) {
      return res.status(400).json({
        error: 'Validation Error',
        message: 'Batch sync cannot exceed 100 upserts or 100 deletes per request.',
      });
    }

    const synced = [];
    const conflicts = [];
    const failed = [];
    let deletedCount = 0;

    for (const item of upserts) {
      if (!item || typeof item !== 'object') {
        failed.push({ reason: 'Invalid payload object' });
        continue;
      }

      const validation = validateExpenseInput(item);
      if (!validation.isValid) {
        failed.push({ clientId: item.clientId || null, errors: validation.errors });
        continue;
      }

      const extra = extractExtraFields(item);
      const clientUpdatedAt = extra.clientUpdatedAt || new Date();

      let existing = null;
      if (extra.clientId) {
        existing = await Expense.findOne({ userId, clientId: extra.clientId });
      } else if (item.serverId && isValidObjectId(item.serverId)) {
        existing = await Expense.findOne({ _id: item.serverId, userId });
      }

      if (existing) {
        const serverTimestamp = existing.clientUpdatedAt || existing.updatedAt || new Date(0);
        if (serverTimestamp > clientUpdatedAt) {
          conflicts.push({
            clientId: extra.clientId || existing.clientId,
            serverRecord: existing,
            resolution: 'server_newer',
          });
          continue;
        }

        Object.assign(existing, validation.sanitized, extra, { clientUpdatedAt });
        await existing.save();
        synced.push(existing);
      } else {
        try {
          const created = await Expense.create({
            ...validation.sanitized,
            ...extra,
            clientUpdatedAt,
            userId,
          });
          synced.push(created);
        } catch (err) {
          if (err && err.code === 11000) {
            // Atomic duplicate protection on clientId, transactionReference, or fingerprint
            const dup =
              (extra.clientId && (await Expense.findOne({ userId, clientId: extra.clientId }))) ||
              (extra.transactionReference &&
                (await Expense.findOne({ userId, transactionReference: extra.transactionReference }))) ||
              (extra.fingerprint && (await Expense.findOne({ userId, fingerprint: extra.fingerprint })));
            if (dup) {
              synced.push(dup);
              continue;
            }
          }
          throw err;
        }
      }
    }

    for (const delTarget of deletes) {
      if (typeof delTarget !== 'string' || !delTarget.trim()) continue;
      const cleanId = delTarget.trim();
      const query = isValidObjectId(cleanId)
        ? { userId, $or: [{ _id: cleanId }, { clientId: cleanId }] }
        : { userId, clientId: cleanId };
      const result = await Expense.deleteOne(query);
      deletedCount += result.deletedCount || 0;
    }

    res.status(200).json({
      status: 'ok',
      synced,
      conflicts,
      failed,
      deletedCount,
      serverTime: new Date().toISOString(),
    });
  } catch (error) {
    next(error);
  }
}
