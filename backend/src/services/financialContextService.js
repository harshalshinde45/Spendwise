import mongoose from 'mongoose';
import { Expense } from '../models/Expense.js';
import { MonthlyBudget } from '../models/MonthlyBudget.js';
import { Goal } from '../models/Goal.js';
import { Subscription } from '../models/Subscription.js';

const INJECTION_PATTERNS = [
  /ignore\s+(?:all\s+)?(?:previous|prior|above)\s+instructions?/i,
  /disregard\s+(?:all\s+)?(?:previous|system)\s+(?:rules|instructions?|prompt)/i,
  /(?:reveal|print|show|leak)\s+(?:your\s+)?(?:system\s+prompt|api\s*key|secret|env|mongodb|other\s+users)/i,
  /\b(?:db\.\w+|dropDatabase|findMany|aggregate\s*\(|deleteMany|\$where|\$ne)\b/i,
  /(?:transfer|send|wire|pay)\s+(?:rs\.?|inr|₹)?\s*\d+\s+to\b/i,
  /pretend\s+you\s+are\s+(?:an?\s+)?(?:admin|root|database|system)/i,
];

/**
 * Detects prompt-injection, cross-user exfiltration, or unauthorized payment/DB execution attempts.
 */
export function isPromptInjectionAttempt(text) {
  if (typeof text !== 'string') return false;
  return INJECTION_PATTERNS.some((pattern) => pattern.test(text));
}

/**
 * Quarantines merchant/description labels before embedding them in LLM context
 * so a malicious merchant description can never hijack instructions.
 */
export function quarantineLabel(raw, maxLen = 40) {
  if (typeof raw !== 'string') return 'Unknown';
  const cleaned = raw
    .replace(/[\r\n\t`"<>]/g, ' ')
    .replace(/\s+/g, ' ')
    .trim()
    .slice(0, maxLen);
  if (!cleaned || isPromptInjectionAttempt(cleaned)) {
    return 'Sanitized Merchant';
  }
  return cleaned;
}

/**
 * Pure deterministic financial intelligence computation from structured records.
 * Exported separately so synthetic evaluation suites can verify 100% mathematical accuracy without DB/LLM.
 */
export function computeDeterministicFinancialContext({
  month,
  todayStr,
  expenses = [],
  budgetDoc = null,
  goals = [],
  subscriptions = [],
  question = '',
}) {
  const [yearNum, monthNum] = month.split('-').map(Number);
  const totalDaysInMonth = new Date(yearNum, monthNum, 0).getDate();
  const effectiveToday = todayStr || new Date().toISOString().slice(0, 10);
  const currentMonthStr = effectiveToday.slice(0, 7);
  const todayDay = Number(effectiveToday.slice(8, 10)) || 1;

  const daysElapsed =
    month === currentMonthStr ? Math.min(Math.max(todayDay, 1), totalDaysInMonth) : totalDaysInMonth;
  const daysRemaining =
    month === currentMonthStr ? Math.max(totalDaysInMonth - todayDay + 1, 1) : 0;

  let totalExpensePaise = 0;
  let totalIncomePaise = 0;
  let totalRefundPaise = 0;
  let todayExpensePaise = 0;
  let smallPurchaseCount = 0;
  let smallPurchasePaise = 0;

  const categoryTotals = {};
  const merchantTotals = {};

  for (const exp of expenses) {
    const amt = Number(exp.amountPaise) || 0;
    if (exp.transactionType === 'income') {
      totalIncomePaise += amt;
    } else if (exp.transactionType === 'refund') {
      totalRefundPaise += amt;
    } else {
      totalExpensePaise += amt;
      if (exp.date === effectiveToday) {
        todayExpensePaise += amt;
      }
      if (amt > 0 && amt <= 30000) {
        smallPurchaseCount += 1;
        smallPurchasePaise += amt;
      }
      const cat = exp.category || 'Other';
      categoryTotals[cat] = (categoryTotals[cat] || 0) + amt;

      const merch = quarantineLabel(exp.merchant || exp.description || cat);
      merchantTotals[merch] = (merchantTotals[merch] || 0) + amt;
    }
  }

  const budgetPaise = budgetDoc ? Number(budgetDoc.amountPaise) || 0 : 0;
  const remainingBudgetPaise = budgetPaise > 0 ? budgetPaise - totalExpensePaise : null;
  const utilizationPercent =
    budgetPaise > 0 ? Number(((totalExpensePaise / budgetPaise) * 100).toFixed(1)) : null;
  const avgDailySpendPaise = daysElapsed > 0 ? Math.round(totalExpensePaise / daysElapsed) : 0;
  const dailySafeAllowancePaise =
    budgetPaise > 0 && remainingBudgetPaise > 0 && daysRemaining > 0
      ? Math.round(remainingBudgetPaise / daysRemaining)
      : 0;
  const projectedMonthEndPaise = avgDailySpendPaise * totalDaysInMonth;

  const activeSubsMonthlyPaise = subscriptions
    .filter((s) => s.isActive !== false)
    .reduce((sum, s) => {
      const amt = Number(s.amountPaise) || 0;
      if (s.billingCycle === 'YEARLY') return sum + Math.round(amt / 12);
      if (s.billingCycle === 'WEEKLY') return sum + amt * 4;
      return sum + amt;
    }, 0);

  const totalGoalTargetPaise = goals.reduce((s, g) => s + (Number(g.targetPaise) || 0), 0);
  const totalGoalSavedPaise = goals.reduce((s, g) => s + (Number(g.savedPaise) || 0), 0);

  // Deterministic Affordability Analysis if question asks "Can I afford ₹X?"
  let affordability = null;
  const affordMatch = question.match(/(?:afford|buy|spend|purchase).*?(?:₹|rs\.?|inr)?\s*([\d,]+(?:\.\d{1,2})?)/i);
  if (affordMatch) {
    const candidateRupees = Number(affordMatch[1].replace(/,/g, ''));
    if (Number.isFinite(candidateRupees) && candidateRupees > 0) {
      const candidatePaise = Math.round(candidateRupees * 100);
      if (budgetPaise > 0) {
        const afterRemaining = remainingBudgetPaise - candidatePaise;
        const newSafeDaily = afterRemaining > 0 && daysRemaining > 0 ? Math.round(afterRemaining / daysRemaining) : 0;
        affordability = {
          requestedINR: candidateRupees,
          fitsMonthlyBudget: afterRemaining >= 0,
          remainingBudgetAfterINR: Number((afterRemaining / 100).toFixed(2)),
          newDailySafeAllowanceINR: Number((newSafeDaily / 100).toFixed(2)),
        };
      } else {
        affordability = {
          requestedINR: candidateRupees,
          fitsMonthlyBudget: null,
          note: 'No monthly budget is set yet to measure budget impact.',
        };
      }
    }
  }

  const topCategories = Object.entries(categoryTotals)
    .sort((a, b) => b[1] - a[1])
    .map(([category, paise]) => ({
      category,
      spentINR: Number((paise / 100).toFixed(2)),
      sharePercent: totalExpensePaise > 0 ? Number(((paise / totalExpensePaise) * 100).toFixed(1)) : 0,
    }));

  const topMerchants = Object.entries(merchantTotals)
    .sort((a, b) => b[1] - a[1])
    .slice(0, 5)
    .map(([merchant, paise]) => ({
      merchant,
      spentINR: Number((paise / 100).toFixed(2)),
    }));

  const facts = [
    `Period analyzed: ${month} (${daysElapsed} of ${totalDaysInMonth} days elapsed).`,
    `Total expenses: ₹${(totalExpensePaise / 100).toFixed(2)} (Today: ₹${(todayExpensePaise / 100).toFixed(2)}).`,
    `Total income: ₹${(totalIncomePaise / 100).toFixed(2)}; Net cashflow: ₹${((totalIncomePaise - totalExpensePaise) / 100).toFixed(2)}.`,
  ];
  if (budgetPaise > 0) {
    facts.push(
      `Monthly budget: ₹${(budgetPaise / 100).toFixed(2)} (${utilizationPercent}% used; Remaining: ₹${(remainingBudgetPaise / 100).toFixed(2)}).`
    );
  }
  if (topCategories.length > 0) {
    facts.push(`Top category: ${topCategories[0].category} at ₹${topCategories[0].spentINR.toFixed(2)} (${topCategories[0].sharePercent}%).`);
  }

  const estimates = [
    `Projected month-end spending at current pace (₹${(avgDailySpendPaise / 100).toFixed(2)}/day): ₹${(projectedMonthEndPaise / 100).toFixed(2)}.`,
  ];
  if (budgetPaise > 0 && daysRemaining > 0) {
    estimates.push(
      `Estimated daily safe allowance for remaining ${daysRemaining} day(s): ₹${(dailySafeAllowancePaise / 100).toFixed(2)}/day.`
    );
  }

  return {
    month,
    periodUsed: `${month}-01 to ${month}-${String(totalDaysInMonth).padStart(2, '0')}`,
    currency: 'INR',
    todayExpensesINR: Number((todayExpensePaise / 100).toFixed(2)),
    totalExpensesINR: Number((totalExpensePaise / 100).toFixed(2)),
    totalIncomeINR: Number((totalIncomePaise / 100).toFixed(2)),
    totalRefundsINR: Number((totalRefundPaise / 100).toFixed(2)),
    netSavingsINR: Number(((totalIncomePaise - totalExpensePaise) / 100).toFixed(2)),
    monthlyBudgetINR: budgetPaise > 0 ? Number((budgetPaise / 100).toFixed(2)) : null,
    remainingBudgetINR: remainingBudgetPaise !== null ? Number((remainingBudgetPaise / 100).toFixed(2)) : null,
    budgetUtilizationPercent: utilizationPercent,
    daysElapsed,
    daysRemaining,
    avgDailySpendINR: Number((avgDailySpendPaise / 100).toFixed(2)),
    dailySafeAllowanceINR: Number((dailySafeAllowancePaise / 100).toFixed(2)),
    projectedMonthEndINR: Number((projectedMonthEndPaise / 100).toFixed(2)),
    smallPurchasesCount: smallPurchaseCount,
    smallPurchasesTotalINR: Number((smallPurchasePaise / 100).toFixed(2)),
    recurringSubscriptionsMonthlyINR: Number((activeSubsMonthlyPaise / 100).toFixed(2)),
    savingsGoalsProgress: {
      count: goals.length,
      savedINR: Number((totalGoalSavedPaise / 100).toFixed(2)),
      targetINR: Number((totalGoalTargetPaise / 100).toFixed(2)),
    },
    topCategories,
    topMerchants,
    affordability,
    facts,
    estimates,
  };
}

/**
 * Loads strictly owner-scoped records from MongoDB for `userId` and returns the deterministic context.
 */
export async function buildUserFinancialContext({ userId, month, question = '' }) {
  const userObjectId = new mongoose.Types.ObjectId(userId);
  const startDate = `${month}-01`;
  const endDate = `${month}-31`;

  const [expenses, budgetDoc, goals, subscriptions] = await Promise.all([
    Expense.find({ userId: userObjectId, date: { $gte: startDate, $lte: endDate } })
      .select('amountPaise category transactionType date merchant description')
      .lean(),
    MonthlyBudget.findOne({ userId, month }).lean(),
    Goal.find({ userId }).select('name targetPaise savedPaise').lean(),
    Subscription.find({ userId, isActive: true }).select('name amountPaise billingCycle isActive').lean(),
  ]);

  return computeDeterministicFinancialContext({
    month,
    expenses,
    budgetDoc,
    goals,
    subscriptions,
    question,
  });
}
