import mongoose from 'mongoose';

const AUDIT_RETENTION_SECONDS = 90 * 24 * 60 * 60; // 90 days

const auditEventSchema = new mongoose.Schema(
  {
    userId: {
      type: mongoose.Schema.Types.ObjectId,
      ref: 'User',
      required: true,
      index: true,
    },
    eventType: {
      type: String,
      required: true,
      enum: [
        'REGISTER',
        'LOGIN_SUCCESS',
        'LOGIN_FAILED',
        'TOKEN_REUSE_DETECTED',
        'SESSION_REVOKED',
        'LOGOUT_ALL',
        'PASSWORD_RESET',
        'EMAIL_VERIFIED',
        'DATA_EXPORT',
        'ACCOUNT_DELETED',
      ],
    },
    clientType: {
      type: String,
      enum: ['web', 'android', 'unknown'],
      default: 'unknown',
    },
    deviceId: {
      type: String,
      default: null,
      maxlength: 128,
    },
    outcome: {
      type: String,
      enum: ['success', 'blocked', 'failed'],
      default: 'success',
    },
    createdAt: {
      type: Date,
      default: Date.now,
    },
  },
  {
    versionKey: false,
  }
);

auditEventSchema.index({ createdAt: 1 }, { expireAfterSeconds: AUDIT_RETENTION_SECONDS });
auditEventSchema.index({ userId: 1, createdAt: -1 });

export const AuditEvent = mongoose.models.AuditEvent || mongoose.model('AuditEvent', auditEventSchema);
