import { AuditEvent } from '../models/AuditEvent.js';

/**
 * Records a strictly redacted security audit event.
 * Never logs passwords, JWTs, refresh tokens, raw SMS, or monetary amounts.
 */
export async function recordAuditEvent({
  userId,
  eventType,
  clientType = 'unknown',
  deviceId = null,
  outcome = 'success',
}) {
  if (!userId || !eventType) return;
  try {
    await AuditEvent.create({
      userId,
      eventType,
      clientType: clientType === 'android' || clientType === 'web' ? clientType : 'unknown',
      deviceId: typeof deviceId === 'string' && deviceId.trim() ? deviceId.trim().slice(0, 128) : null,
      outcome,
    });
  } catch {
    // Non-blocking audit persistence so primary auth operations never crash on telemetry errors
  }
}
