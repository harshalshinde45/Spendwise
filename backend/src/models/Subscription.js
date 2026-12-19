import mongoose from 'mongoose';
import { ALLOWED_CATEGORIES, MAX_AMOUNT_PAISE } from '../utils/validation.js';

const subscriptionSchema = new mongoose.Schema(
  {
    userId: {
      type: mongoose.Schema.Types.ObjectId,
      ref: 'User',
      required: [true, 'userId is required'],
      index: true,
    },
    clientId: {
      type: String,
      trim: true,
      maxlength: 64,
      default: null,
    },
    name: {
      type: String,
      required: [true, 'Subscription name is required'],
      trim: true,
      maxlength: [80, 'Subscription name cannot exceed 80 characters'],
    },
    merchant: {
      type: String,
      trim: true,
      maxlength: 80,
      default: '',
    },
    amountPaise: {
      type: Number,
      required: [true, 'amountPaise is required'],
      min: [1, 'amountPaise must be positive'],
      max: [MAX_AMOUNT_PAISE, `amountPaise cannot exceed ${MAX_AMOUNT_PAISE}`],
      validate: {
        validator: Number.isInteger,
        message: 'amountPaise must be an integer minor unit',
      },
    },
    billingCycle: {
      type: String,
      enum: ['WEEKLY', 'MONTHLY', 'YEARLY'],
      default: 'MONTHLY',
    },
    nextDueDate: {
      type: String,
      required: [true, 'nextDueDate is required'],
      match: [/^\d{4}-\d{2}-\d{2}$/, 'nextDueDate must be YYYY-MM-DD'],
    },
    category: {
      type: String,
      enum: ALLOWED_CATEGORIES,
      default: 'Entertainment',
    },
    isActive: {
      type: Boolean,
      default: true,
    },
    autoDetected: {
      type: Boolean,
      default: false,
    },
  },
  {
    timestamps: true,
    toJSON: {
      virtuals: true,
      transform: (doc, ret) => {
        ret.id = ret._id.toString();
        delete ret._id;
        delete ret.__v;
        return ret;
      },
    },
    toObject: {
      virtuals: true,
      transform: (doc, ret) => {
        ret.id = ret._id.toString();
        delete ret._id;
        delete ret.__v;
        return ret;
      },
    },
  }
);

subscriptionSchema.index({ userId: 1, nextDueDate: 1 });
subscriptionSchema.index(
  { userId: 1, clientId: 1 },
  { unique: true, partialFilterExpression: { clientId: { $type: 'string' } } }
);

export const Subscription =
  mongoose.models.Subscription || mongoose.model('Subscription', subscriptionSchema);
