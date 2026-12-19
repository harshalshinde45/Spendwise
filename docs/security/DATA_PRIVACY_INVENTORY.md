# SpendWise — Complete Data Privacy & Lifecycle Inventory

**Version:** 3.0.0  
**Privacy Philosophy:** *"SpendWise tracks your money, not your conversations."*

---

## 1. Comprehensive Data Inventory Matrix

| Data Category | Purpose of Collection | Storage Location | Encryption at Rest | Transmitted Over Network | Access Control | Retention Policy | Deletion Lifecycle | Shared Externally? |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| **Financial Transactions (Expenses, Income, Refunds, Cash Withdrawals)** | Core ledger, budgeting, analytics, forecasting. | Android Room DB (`spendwise_encrypted.db`) + MongoDB Atlas (`expenses`) | **Yes** — SQLCipher AES-256 (Android) + MongoDB Atlas Disk Encryption (AES-256) | **Yes** — HTTPS/TLS 1.2+ during authenticated sync | Owner only (`userId = req.user.id`) | Until user deletes item or account | Soft-deleted locally with tombstone → server deletes document → local hard-delete; full purge on account deletion. | **No** (aggregated totals only when user invokes AI). |
| **Budgets & Category Limits** | Monthly spending limits, daily safe allowance, threshold alerts. | Android Room DB (`budgets`) + MongoDB Atlas (`monthlybudgets`) | **Yes** — SQLCipher AES-256 + Atlas Disk Encryption | **Yes** — HTTPS/TLS 1.2+ | Owner only | Until user modifies or deletes account | Purged from Room + MongoDB immediately upon account deletion. | **No** (monthly target number only when user invokes AI). |
| **Savings Goals** | Target savings tracking & forecasting. | Android Room DB (`goals`) + MongoDB Atlas (`goals`) | **Yes** — SQLCipher AES-256 + Atlas Disk Encryption | **Yes** — HTTPS/TLS 1.2+ | Owner only | Until user deletes goal or account | Hard-deleted locally & remotely on delete or account deletion. | **No** (goal totals only when user invokes AI). |
| **Recurring Subscriptions** | Upcoming bill reminders & recurring spend analysis. | Android Room DB (`subscriptions`) + MongoDB Atlas (`subscriptions`) | **Yes** — SQLCipher AES-256 + Atlas Disk Encryption | **Yes** — HTTPS/TLS 1.2+ | Owner only | Until user cancels/deletes or deletes account | Hard-deleted locally & remotely on delete or account deletion. | **No** (monthly recurring total only when user invokes AI). |
| **Merchant & Payment Method Metadata** | Categorization, merchant analytics, duplicate prevention. | Embedded in `transactions` / `pending_detections` | **Yes** — SQLCipher AES-256 + Atlas Disk Encryption | **Yes** — HTTPS/TLS 1.2+ | Owner only | Same as parent transaction | Deleted with parent transaction or account deletion. | **No** (top category/merchant summaries only if user invokes AI). |
| **Raw Notification / Shared SMS Text** | Transient on-device parsing into structured transaction fields. | **RAM ONLY (Volatile Memory)** — NEVER written to Room, SharedPreferences, logs, or MongoDB. | N/A (not persisted) | **NEVER transmitted** | In-process parser only | **0 seconds** (discarded immediately after extraction) | Garbage collected immediately after parse call returns. | **NEVER** (never sent to backend or Gemini). |
| **Authentication Credentials & Sessions** | Account login, JWT access, refresh token rotation, device revocation. | Backend `users` (`scrypt` hash), `refreshtokens` (SHA-256 hash); Android `SecureTokenStore` (Keystore AES-256-GCM) | **Yes** — Keystore EncryptedSharedPreferences + salted scrypt / SHA-256 hashes | Password sent only on login/register/reauth over HTTPS; tokens via `Authorization: Bearer` header | User + backend auth middleware | Refresh tokens expire automatically after 30 days (MongoDB TTL index) | Cleared from Android `SecureTokenStore` on logout; revoked/deleted in MongoDB on logout, session revoke, or account deletion. | **NEVER**. |
| **AI Assistant Conversations** | Answering user financial questions & generating monthly guidance. | Client-side in-memory UI state (not permanently logged in backend DB) | Transient RAM on device | User question + aggregated INR summary sent over HTTPS to backend → Gemini API | Owner only | Session lifetime only (cleared on logout/restart) | Cleared on logout or app close. | **Yes (Opt-In per Request):** Only the user's question + anonymized aggregated numeric summary (zero emails, zero raw SMS, zero account numbers) is sent to Google Gemini API. |
| **Device Identifier (`deviceId`)** | Per-device session management & companion sync tracking. | Android `SecureTokenStore` (random UUID v4) + Backend `refreshtokens` / `mobiledevices` | **Yes** — Keystore encrypted locally | **Yes** — HTTPS/TLS 1.2+ | Owner only | While device session is active | Removed on disconnect or account deletion. | **NEVER**. |
| **Security Audit Events & Diagnostics** | Detecting unauthorized logins, password resets, exports, account deletions. | Backend `auditevents` (structured metadata only: `userId`, `eventType`, `clientType`, `createdAt`) | Atlas Disk Encryption | Backend-internal | Admin/Owner audit view | 90 days (MongoDB TTL index) | Auto-purged via TTL index; unlinked/removed on account deletion. | **NEVER**. |

---

## 2. User Privacy Rights & In-App Privacy Center Controls

Inside the SpendWise Android **Privacy Center** (`PrivacyCenterScreen.kt`), every user can:
1. **Inspect Granted Permissions:** Live read-only audit of Android Notification Permission and Notification Access (in `autoDetect` flavor).
2. **Toggle Automatic Tracking & AI Usage:** Enable/disable automatic detection and control whether AI cloud requests are permitted.
3. **Export All Personal Data:** Calls `GET /api/privacy/export` (or exports offline Room ledger when disconnected) to generate a complete JSON snapshot of their profile, transactions, budgets, goals, and subscriptions.
4. **Manage & Revoke Active Sessions:** View all active Web/Android sessions (`GET /api/auth/sessions`) and revoke any device individually.
5. **Delete Account Permanently:** Calls `DELETE /api/auth/account` (requiring password reauthentication), purging **100% of cloud records** across `users`, `expenses`, `monthlybudgets`, `goals`, `subscriptions`, `refreshtokens`, `mobiledevices`, and `auditevents`, followed by immediate local wipe of SQLCipher Room DB, DataStore preferences, and `SecureTokenStore`.

> [!IMPORTANT]
> **Cloud Backup Retention Note:** Live MongoDB documents are deleted immediately upon account deletion. Automated point-in-time cloud snapshots managed by MongoDB Atlas expire naturally according to the cluster's configured snapshot retention window (typically 7–14 days for M10+ clusters; documented in Phase 10 Ops Runbook).
