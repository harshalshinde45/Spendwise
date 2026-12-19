import { MonthlyBudget } from '../models/MonthlyBudget.js';
import {
  validateBudgetInput,
  isValidMonthKey,
  ALLOWED_CATEGORIES,
  MAX_AMOUNT_PAISE,
} from '../utils/validation.js';

function sanitizeCategoryLimits(raw) {
  if (!raw || typeof raw !== 'object' || Array.isArray(raw)) return null;
  const clean = {};
  for (const [key, val] of Object.entries(raw)) {
    const matchedCat = ALLOWED_CATEGORIES.find((c) => c.toLowerCase() === String(key).trim().toLowerCase());
    if (!matchedCat) continue;
    const paise = Number(val);
    if (Number.isInteger(paise) && paise > 0 && paise <= MAX_AMOUNT_PAISE) {
      clean[matchedCat] = paise;
    }
  }
  return clean;
}

function serializeCategoryLimits(mapOrObj) {
  if (!mapOrObj) return {};
  if (mapOrObj instanceof Map) {
    return Object.fromEntries(mapOrObj.entries());
  }
  return typeof mapOrObj === 'object' ? { ...mapOrObj } : {};
}

/**
 * GET /api/budgets
 * Retrieve all configured budgets for the authenticated user as { "YYYY-MM": amountPaise }.
 */
export async function getAllBudgets(req, res, next) {
  try {
    const budgets = await MonthlyBudget.find({ userId: req.user.id }).sort({ month: -1 });
    const budgetMap = {};
    for (const b of budgets) {
      budgetMap[b.month] = b.amountPaise;
    }
    res.status(200).json(budgetMap);
  } catch (error) {
    next(error);
  }
}

/**
 * GET /api/budgets/:month
 * Retrieve budget for a particular month for the authenticated user.
 */
export async function getBudgetByMonth(req, res, next) {
  try {
    const { month } = req.params;

    if (!isValidMonthKey(month)) {
      return res.status(400).json({
        error: 'Validation Error',
        message: 'Invalid month format. Expected YYYY-MM (e.g. 2026-10).',
      });
    }

    const budget = await MonthlyBudget.findOne({ userId: req.user.id, month });
    if (!budget) {
      return res.status(200).json({
        month,
        amountPaise: 0,
        categoryLimits: {},
        isSet: false,
      });
    }

    res.status(200).json({
      month: budget.month,
      amountPaise: budget.amountPaise,
      categoryLimits: serializeCategoryLimits(budget.categoryLimits),
      isSet: budget.amountPaise > 0,
      createdAt: budget.createdAt,
      updatedAt: budget.updatedAt,
    });
  } catch (error) {
    next(error);
  }
}

/**
 * PUT /api/budgets/:month
 * Create or update the budget for that month for the authenticated user.
 */
export async function setBudgetForMonth(req, res, next) {
  try {
    const { month } = req.params;
    const validation = validateBudgetInput(month, req.body);

    if (!validation.isValid) {
      return res.status(400).json({
        error: 'Validation Error',
        details: validation.errors,
      });
    }

    const { amountPaise } = validation.sanitized;
    const cleanCategoryLimits = sanitizeCategoryLimits(req.body?.categoryLimits);

    // If budget is set to 0 and no category limits provided, remove the document for this user
    if (amountPaise === 0 && (!cleanCategoryLimits || Object.keys(cleanCategoryLimits).length === 0)) {
      await MonthlyBudget.findOneAndDelete({ userId: req.user.id, month });
      return res.status(200).json({
        month,
        amountPaise: 0,
        categoryLimits: {},
        isSet: false,
        message: 'Budget cleared successfully.',
      });
    }

    const updateDoc = { userId: req.user.id, month, amountPaise, updatedAt: new Date() };
    if (cleanCategoryLimits !== null) {
      updateDoc.categoryLimits = cleanCategoryLimits;
    }

    // Upsert budget record strictly scoped to this authenticated user
    const budget = await MonthlyBudget.findOneAndUpdate(
      { userId: req.user.id, month },
      { $set: updateDoc },
      { upsert: true, new: true, runValidators: true, setDefaultsOnInsert: true }
    );

    res.status(200).json({
      month: budget.month,
      amountPaise: budget.amountPaise,
      categoryLimits: serializeCategoryLimits(budget.categoryLimits),
      isSet: true,
      message: 'Budget saved successfully.',
    });
  } catch (error) {
    // If a duplicate key race condition occurs, safely perform update on existing document
    if (error.code === 11000) {
      try {
        const updated = await MonthlyBudget.findOneAndUpdate(
          { userId: req.user.id, month: req.params.month },
          { $set: { amountPaise: req.body.amountPaise, updatedAt: new Date() } },
          { new: true }
        );
        if (updated) {
          return res.status(200).json({
            month: updated.month,
            amountPaise: updated.amountPaise,
            isSet: true,
            message: 'Budget saved successfully.',
          });
        }
      } catch (fallbackErr) {
        console.error('[SpendWise] Budget upsert recovery failed:', fallbackErr);
      }
    }
    next(error);
  }
}
