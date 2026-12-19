import mongoose from 'mongoose';
import { ALLOWED_CATEGORIES, MAX_AMOUNT_PAISE, MAX_DESCRIPTION_LENGTH } from '../utils/validation.js';

const expenseSchema = new mongoose.Schema(
  {
    userId: {
      type: mongoose.Schema.Types.ObjectId,
      ref: 'User',
      required: [true, 'userId is required'],
      index: true,
    },
    amountPaise: {
      type: Number,
      required: [true, 'amountPaise is required'],
      min: [1, 'amountPaise must be at least 1 paisa'],
      max: [MAX_AMOUNT_PAISE, `amountPaise cannot exceed ${MAX_AMOUNT_PAISE}`],
      validate: {
        validator: Number.isInteger,
        message: 'amountPaise must be an integer minor unit (no fractions)',
      },
    },
    category: {
      type: String,
      required: [true, 'category is required'],
      enum: {
        values: ALLOWED_CATEGORIES,
        message: '{VALUE} is not a supported category',
      },
      trim: true,
    },
    date: {
      type: String,
      required: [true, 'date is required'],
      match: [/^\d{4}-\d{2}-\d{2}$/, 'date must be in YYYY-MM-DD format'],
      trim: true,
      index: true,
    },
    description: {
      type: String,
      maxlength: [MAX_DESCRIPTION_LENGTH, `description cannot exceed ${MAX_DESCRIPTION_LENGTH} characters`],
      trim: true,
      default: '',
    },
    // Automatic SMS Tracking Metadata (Phase 4)
    source: {
      type: String,
      enum: ['manual', 'sms'],
      default: 'manual',
      index: true,
    },
    merchant: {
      type: String,
      trim: true,
      maxlength: 100,
      default: null,
    },
    paymentMethod: {
      type: String,
      enum: ['UPI', 'DEBIT_CARD', 'CREDIT_CARD', 'NET_BANKING', 'ATM', 'OTHER'],
      default: 'OTHER',
    },
    transactionReference: {
      type: String,
      trim: true,
      sparse: true,
      default: null,
    },
    fingerprint: {
      type: String,
      trim: true,
      sparse: true,
      default: null,
    },
    rawSender: {
      type: String,
      trim: true,
      maxlength: 20,
      default: null,
    },
    transactionType: {
      type: String,
      enum: ['expense', 'income', 'refund', 'cash_withdrawal'],
      default: 'expense',
    },
    bank: {
      type: String,
      trim: true,
      maxlength: 60,
      default: null,
    },
    currency: {
      type: String,
      trim: true,
      uppercase: true,
      maxlength: 5,
      default: 'INR',
    },
    clientId: {
      type: String,
      trim: true,
      maxlength: 128,
      default: null,
    },
    clientUpdatedAt: {
      type: Date,
      default: null,
    },
    createdAt: {
      type: Date,
      default: Date.now,
    },
    updatedAt: {
      type: Date,
      default: Date.now,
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

// Compound indexes for performant multi-tenant monthly querying and category sorting
expenseSchema.index({ userId: 1, date: -1, createdAt: -1 });
expenseSchema.index({ userId: 1, category: 1, date: -1 });

// Atomic unique partial compound indexes for race-free SMS deduplication
expenseSchema.index(
  { userId: 1, transactionReference: 1 },
  {
    unique: true,
    partialFilterExpression: { transactionReference: { $type: 'string' } },
  }
);
expenseSchema.index(
  { userId: 1, fingerprint: 1 },
  {
    unique: true,
    partialFilterExpression: { fingerprint: { $type: 'string' } },
  }
);
expenseSchema.index(
  { userId: 1, clientId: 1 },
  {
    unique: true,
    partialFilterExpression: { clientId: { $type: 'string' } },
  }
);

export const Expense = mongoose.models.Expense || mongoose.model('Expense', expenseSchema);
