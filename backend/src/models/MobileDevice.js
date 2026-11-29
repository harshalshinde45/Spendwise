import mongoose from 'mongoose';

const mobileDeviceSchema = new mongoose.Schema(
  {
    userId: {
      type: mongoose.Schema.Types.ObjectId,
      ref: 'User',
      required: [true, 'userId is required'],
      index: true,
    },
    deviceId: {
      type: String,
      required: [true, 'deviceId is required'],
      trim: true,
    },
    deviceName: {
      type: String,
      trim: true,
      default: 'Android Companion',
    },
    appVersion: {
      type: String,
      trim: true,
      default: '1.0.0',
    },
    smsTrackingEnabled: {
      type: Boolean,
      default: false,
    },
    lastSyncAt: {
      type: Date,
      default: null,
    },
    totalImportedCount: {
      type: Number,
      default: 0,
      min: 0,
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
  }
);

mobileDeviceSchema.index({ userId: 1, deviceId: 1 }, { unique: true });

export const MobileDevice =
  mongoose.models.MobileDevice || mongoose.model('MobileDevice', mobileDeviceSchema);
