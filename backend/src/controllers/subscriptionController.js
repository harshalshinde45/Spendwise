import mongoose from 'mongoose';
import { Subscription } from '../models/Subscription.js';
import { ALLOWED_CATEGORIES, MAX_AMOUNT_PAISE, isValidCalendarDate } from '../utils/validation.js';

const VALID_CYCLES = new Set(['WEEKLY', 'MONTHLY', 'YEARLY']);

function validateSubPayload(body) {
  const name = typeof body?.name === 'string' ? body.name.trim() : '';
  if (!name || name.length > 80) {
    return { error: 'Subscription name is required (1-80 characters).' };
  }
  const amountPaise = Number(body?.amountPaise);
  if (!Number.isInteger(amountPaise) || amountPaise < 1 || amountPaise > MAX_AMOUNT_PAISE) {
    return { error: 'Valid positive integer amountPaise is required.' };
  }
  const nextDueDate = typeof body?.nextDueDate === 'string' ? body.nextDueDate.trim() : '';
  if (!isValidCalendarDate(nextDueDate)) {
    return { error: 'nextDueDate must be a valid YYYY-MM-DD date.' };
  }
  const billingCycle = VALID_CYCLES.has(body?.billingCycle) ? body.billingCycle : 'MONTHLY';
  const category = ALLOWED_CATEGORIES.includes(body?.category) ? body.category : 'Entertainment';
  const merchant = typeof body?.merchant === 'string' ? body.merchant.trim().slice(0, 80) : name;
  const isActive = body?.isActive !== false;
  const autoDetected = body?.autoDetected === true;
  const clientId =
    typeof body?.clientId === 'string' && body.clientId.trim()
      ? body.clientId.trim().slice(0, 64)
      : null;

  return {
    data: { name, merchant, amountPaise, billingCycle, nextDueDate, category, isActive, autoDetected, clientId },
  };
}

export async function getSubscriptions(req, res, next) {
  try {
    const items = await Subscription.find({ userId: req.user.id }).sort({ nextDueDate: 1 });
    res.status(200).json(items.map((item) => item.toJSON()));
  } catch (err) {
    next(err);
  }
}

export async function createSubscription(req, res, next) {
  try {
    const { data, error } = validateSubPayload(req.body);
    if (error) {
      return res.status(400).json({ error: 'Validation Error', message: error });
    }
    const created = await Subscription.create({ ...data, userId: req.user.id });
    res.status(201).json(created.toJSON());
  } catch (err) {
    next(err);
  }
}

export async function updateSubscription(req, res, next) {
  try {
    const { id } = req.params;
    if (!mongoose.Types.ObjectId.isValid(id)) {
      return res.status(400).json({ error: 'Validation Error', message: 'Invalid subscription ID.' });
    }
    const { data, error } = validateSubPayload(req.body);
    if (error) {
      return res.status(400).json({ error: 'Validation Error', message: error });
    }
    const updated = await Subscription.findOneAndUpdate(
      { _id: id, userId: req.user.id },
      { $set: data },
      { new: true, runValidators: true }
    );
    if (!updated) {
      return res.status(404).json({ error: 'Not Found', message: 'Subscription not found.' });
    }
    res.status(200).json(updated.toJSON());
  } catch (err) {
    next(err);
  }
}

export async function deleteSubscription(req, res, next) {
  try {
    const { id } = req.params;
    if (!mongoose.Types.ObjectId.isValid(id)) {
      return res.status(400).json({ error: 'Validation Error', message: 'Invalid subscription ID.' });
    }
    const deleted = await Subscription.findOneAndDelete({ _id: id, userId: req.user.id });
    if (!deleted) {
      return res.status(404).json({ error: 'Not Found', message: 'Subscription not found.' });
    }
    res.status(200).json({ status: 'ok', id });
  } catch (err) {
    next(err);
  }
}

export async function syncSubscriptions(req, res, next) {
  try {
    const upserts = Array.isArray(req.body?.upserts) ? req.body.upserts.slice(0, 100) : [];
    const deletes = Array.isArray(req.body?.deletes) ? req.body.deletes.slice(0, 100) : [];
    const userId = req.user.id;

    const synced = [];
    for (const raw of upserts) {
      const { data, error } = validateSubPayload(raw);
      if (error) continue;

      let existing = null;
      if (data.clientId) {
        existing = await Subscription.findOne({ userId, clientId: data.clientId });
      }
      if (!existing && raw?.serverId && mongoose.Types.ObjectId.isValid(raw.serverId)) {
        existing = await Subscription.findOne({ _id: raw.serverId, userId });
      }

      if (existing) {
        Object.assign(existing, data);
        await existing.save();
        synced.push(existing.toJSON());
      } else {
        const created = await Subscription.create({ ...data, userId });
        synced.push(created.toJSON());
      }
    }

    const deletedIds = [];
    for (const idOrClient of deletes) {
      if (typeof idOrClient !== 'string' || !idOrClient.trim()) continue;
      const clean = idOrClient.trim();
      const filter = mongoose.Types.ObjectId.isValid(clean)
        ? { userId, $or: [{ _id: clean }, { clientId: clean }] }
        : { userId, clientId: clean };
      const removed = await Subscription.findOneAndDelete(filter);
      if (removed) deletedIds.push(clean);
    }

    res.status(200).json({
      status: 'ok',
      synced,
      deleted: deletedIds,
      serverTimestamp: new Date().toISOString(),
    });
  } catch (err) {
    next(err);
  }
}
