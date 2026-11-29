import React, { useState, useEffect } from 'react';
import { mobileSyncService } from '../services/mobileSyncService';
import { formatINR } from '../utils/currency';
import { formatDateReadable } from '../utils/dates';
import {
  Smartphone,
  ShieldCheck,
  RefreshCw,
  CheckCircle2,
  AlertCircle,
  Unlink,
  Lock,
  ArrowRight,
  Radio,
  FileText,
  Zap,
} from 'lucide-react';
import './SmsTrackingPage.css';

export function SmsTrackingPage({ embedded = false }) {
  const [syncData, setSyncData] = useState(null);
  const [isLoading, setIsLoading] = useState(true);
  const [isRefreshing, setIsRefreshing] = useState(false);
  const [isDisconnecting, setIsDisconnecting] = useState(false);
  const [error, setError] = useState(null);
  const [showDisconnectModal, setShowDisconnectModal] = useState(false);

  const loadStatus = async (showLoading = true) => {
    if (showLoading) setIsLoading(true);
    setError(null);
    try {
      const data = await mobileSyncService.getSyncStatus();
      setSyncData(data);
    } catch (err) {
      setError(err.message || 'Unable to load mobile companion status.');
    } finally {
      if (showLoading) setIsLoading(false);
      setIsRefreshing(false);
    }
  };

  useEffect(() => {
    loadStatus(true);

    // Lightweight visibility-aware auto-refresh every 30s so incoming Android syncs appear live
    const intervalId = setInterval(() => {
      if (typeof document !== 'undefined' && document.visibilityState === 'visible') {
        loadStatus(false);
      }
    }, 30000);

    return () => clearInterval(intervalId);
  }, []);

  const handleRefresh = () => {
    setIsRefreshing(true);
    loadStatus(false);
  };

  const handleDisconnect = async () => {
    setIsDisconnecting(true);
    try {
      await mobileSyncService.disconnectDevice();
      setShowDisconnectModal(false);
      await loadStatus(false);
    } catch (err) {
      setError(err.message || 'Failed to disconnect companion device.');
    } finally {
      setIsDisconnecting(false);
    }
  };

  const isConnected = Boolean(syncData?.isDeviceConnected && syncData?.device);
  const device = syncData?.device;
  const recentImports = syncData?.recentImports || [];

  return (
    <div className={`sms-tracking-page ${embedded ? 'is-embedded' : ''}`}>
      {/* Header */}
      <div className="sms-tracking-header">
        <div>
          {embedded ? (
            <h2 id="sms-auto-tracking-heading" className="section-title">
              SMS Auto Tracking
            </h2>
          ) : (
            <h1 className="sms-tracking-title">SMS Auto Tracking</h1>
          )}
          <p className="sms-tracking-subtitle">
            Hands-free bank and UPI transaction courier powered by the SpendWise Android companion.
          </p>
        </div>
        <button
          type="button"
          className="refresh-status-btn"
          onClick={handleRefresh}
          disabled={isLoading || isRefreshing}
          title="Refresh sync status"
        >
          <RefreshCw size={16} className={isRefreshing ? 'spin' : ''} />
          <span>Refresh</span>
        </button>
      </div>

      {error && (
        <div className="sms-tracking-error-banner" role="alert">
          <AlertCircle size={18} />
          <span>{error}</span>
        </div>
      )}

      {isLoading ? (
        <div className="sms-loading-state">
          <div className="sms-spinner" />
          <p>Querying companion synchronization status...</p>
        </div>
      ) : (
        <div className="sms-tracking-grid">
          {/* Left Column: Status & Stats */}
          <div className="sms-tracking-main-col">
            {/* Status Hero Card */}
            <div className={`sms-status-card ${isConnected ? 'connected' : 'disconnected'}`}>
              <div className="status-card-top">
                <div className="device-icon-wrap">
                  <Smartphone size={28} />
                </div>
                <div className="device-info-wrap">
                  <span className="device-label">Connected Android Companion</span>
                  <h3 className="device-name">
                    {isConnected ? device?.deviceName || 'Android Device' : 'No Companion Linked'}
                  </h3>
                </div>
                <div className="status-badge-wrap">
                  {isConnected ? (
                    device?.smsTrackingEnabled ? (
                      <span className="status-pill active">
                        <Radio size={12} className="pulse" />
                        Active &amp; Monitoring
                      </span>
                    ) : (
                      <span className="status-pill paused">
                        <AlertCircle size={12} />
                        Tracking Paused
                      </span>
                    )
                  ) : (
                    <span className="status-pill inactive">Awaiting Setup</span>
                  )}
                </div>
              </div>

              {isConnected && (
                <div className="device-meta-row">
                  <div className="meta-stat-item">
                    <span className="meta-stat-label">Total Detected</span>
                    <span className="meta-stat-value">{device?.totalImportedCount || 0}</span>
                  </div>
                  <div className="meta-stat-item">
                    <span className="meta-stat-label">Last Synchronized</span>
                    <span className="meta-stat-value">
                      {device?.lastSyncAt
                        ? new Date(device.lastSyncAt).toLocaleString('en-IN', {
                            dateStyle: 'medium',
                            timeStyle: 'short',
                          })
                        : 'Pending first sync'}
                    </span>
                  </div>
                  <div className="meta-stat-actions">
                    <button
                      type="button"
                      className="disconnect-btn"
                      onClick={() => setShowDisconnectModal(true)}
                    >
                      <Unlink size={14} />
                      <span>Unlink Phone</span>
                    </button>
                  </div>
                </div>
              )}
            </div>

            {/* Recent Imported Transactions */}
            <div className="recent-imports-section">
              <div className="section-header-row">
                <h2 className="section-title">Recently Synced SMS Transactions</h2>
                <span className="source-counter-badge">
                  {recentImports.length} {recentImports.length === 1 ? 'Import' : 'Imports'}
                </span>
              </div>

              {recentImports.length === 0 ? (
                <div className="empty-imports-card">
                  <FileText size={32} className="empty-icon" />
                  <h4>No SMS Transactions Detected Yet</h4>
                  <p>
                    {isConnected
                      ? 'When your bank or UPI provider sends you a transaction SMS, the companion will extract the details and sync them here automatically.'
                      : 'Connect your Android companion phone to start automatically capturing bank and UPI expenses.'}
                  </p>
                </div>
              ) : (
                <div className="recent-imports-list">
                  {recentImports.map((item) => (
                    <div key={item.id} className="import-item-card">
                      <div className="import-item-left">
                        <div className="import-icon-badge">
                          <Zap size={16} />
                        </div>
                        <div className="import-details">
                          <div className="import-title-line">
                            <span className="import-merchant">
                              {item.merchant || item.description || item.category}
                            </span>
                            <span className="source-tag">SMS Auto Tracking</span>
                          </div>
                          <div className="import-meta-line">
                            <span className="import-category">{item.category}</span>
                            <span className="meta-dot">•</span>
                            <span className="import-method">{item.paymentMethod || 'UPI'}</span>
                            <span className="meta-dot">•</span>
                            <time className="import-date">{formatDateReadable(item.date)}</time>
                            {item.transactionReference && (
                              <>
                                <span className="meta-dot">•</span>
                                <span className="import-ref">Ref: {item.transactionReference}</span>
                              </>
                            )}
                          </div>
                        </div>
                      </div>
                      <div className="import-item-right">
                        <span className="import-amount">{formatINR(item.amountPaise)}</span>
                      </div>
                    </div>
                  ))}
                </div>
              )}
            </div>
          </div>

          {/* Right Column: Privacy Pledge & Instructions */}
          <div className="sms-tracking-side-col">
            {/* Sacred Privacy Pledge */}
            <div className="privacy-pledge-card">
              <div className="pledge-header">
                <ShieldCheck size={22} className="shield-icon" />
                <h3>Privacy-First Architecture</h3>
              </div>
              <p className="philosophy-quote">
                &ldquo;SpendWise tracks your money, not your conversations.&rdquo;
              </p>
              <ul className="pledge-points">
                <li>
                  <Lock size={14} className="point-icon" />
                  <span>
                    <strong>Zero Raw Message Uploads:</strong> Full SMS text is never stored or
                    transmitted.
                  </span>
                </li>
                <li>
                  <Lock size={14} className="point-icon" />
                  <span>
                    <strong>Strict OTP Drop:</strong> Passwords, OTPs, and personal chats are
                    instantly discarded on-device.
                  </span>
                </li>
                <li>
                  <Lock size={14} className="point-icon" />
                  <span>
                    <strong>Optional Permission:</strong> Android SMS access is 100% voluntary and
                    revocable anytime.
                  </span>
                </li>
              </ul>
            </div>

            {/* Setup & Connection Guide */}
            <div className="setup-guide-card">
              <h3>Companion Setup Guide</h3>
              <ol className="setup-steps">
                <li>
                  <span className="step-num">1</span>
                  <div className="step-content">
                    <strong>Install Companion APK</strong>
                    <p>Build and install the lightweight companion application onto your Android phone.</p>
                  </div>
                </li>
                <li>
                  <span className="step-num">2</span>
                  <div className="step-content">
                    <strong>Sign In with Your Account</strong>
                    <p>Log in with your current SpendWise credentials to safely link your phone.</p>
                  </div>
                </li>
                <li>
                  <span className="step-num">3</span>
                  <div className="step-content">
                    <strong>Review Privacy &amp; Opt-In</strong>
                    <p>Tap &ldquo;Enable SMS Tracking&rdquo; to begin hands-free expense detection.</p>
                  </div>
                </li>
              </ol>
            </div>
          </div>
        </div>
      )}

      {/* Disconnect Device Confirmation Modal */}
      {showDisconnectModal && (
        <div className="modal-backdrop" onClick={() => !isDisconnecting && setShowDisconnectModal(false)}>
          <div className="modal-content disconnect-modal" onClick={(e) => e.stopPropagation()}>
            <div className="modal-header">
              <h2 className="modal-title">Unlink Companion Phone</h2>
            </div>
            <p className="modal-body-text">
              Are you sure you want to disconnect <strong>{device?.deviceName || 'your Android device'}</strong>?
              Automatic SMS transaction courier service will stop. All your existing expenses and budgets will remain
              intact.
            </p>
            <div className="modal-actions">
              <button
                type="button"
                className="btn-cancel"
                onClick={() => setShowDisconnectModal(false)}
                disabled={isDisconnecting}
              >
                Cancel
              </button>
              <button
                type="button"
                className="btn-confirm-danger"
                onClick={handleDisconnect}
                disabled={isDisconnecting}
              >
                {isDisconnecting ? 'Unlinking...' : 'Confirm Disconnect'}
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
}
