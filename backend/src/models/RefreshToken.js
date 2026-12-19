import crypto from 'node:crypto';
import mongoose from 'mongoose';

const refreshTokenSchema = new mongoose.Schema(
  {
    userId: {
      type: mongoose.Schema.Types.ObjectId,
      ref: 'User',
      required: true,
      index: true,
    },
    tokenHash: {
      type: String,
      required: true,
      unique: true,
      index: true,
    },
    familyId: {
      type: String,
      required: true,
      index: true,
    },
    deviceId: {
      type: String,
      trim: true,
      default: null,
    },
    clientType: {
      type: String,
      enum: ['web', 'android'],
      default: 'web',
    },
    expiresAt: {
      type: Date,
      required: true,
      index: { expires: 0 },
    },
    revokedAt: {
      type: Date,
      default: null,
    },
    replacedByTokenHash: {
      type: String,
      default: null,
    },
  },
  { timestamps: true }
);

refreshTokenSchema.statics.hashToken = function (rawToken) {
  return crypto.createHash('sha256').update(String(rawToken)).digest('hex');
};

refreshTokenSchema.statics.generateRawToken = function () {
  return crypto.randomBytes(40).toString('hex');
};

export const RefreshToken =
  mongoose.models.RefreshToken || mongoose.model('RefreshToken', refreshTokenSchema);
