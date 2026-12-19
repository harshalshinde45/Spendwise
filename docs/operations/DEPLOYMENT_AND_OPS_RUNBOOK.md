# SpendWise — Production Deployment, Backup & Incident Response Runbook

**Version:** 3.0.0  
**Stack:** Node.js 20+ / Express 4.21 (`backend/`), MongoDB Atlas, Google Gemini API, Native Android Kotlin/Compose (`android-app/`).

---

## 1. Environments & Secret Management

| Environment | Purpose | Required Secrets (Never Committed) | TLS / CORS Policy |
| :--- | :--- | :--- | :--- |
| **Development** | Local testing (`localhost:5001`) | `backend/.env` (gitignored): `MONGODB_URI`, `JWT_SECRET`, optional `GEMINI_API_KEY` | Localhost CORS + Android `src/debug` cleartext exception |
| **Staging** | Pre-release QA & migration verification | Separate staging MongoDB database + distinct `JWT_SECRET` | Strict HTTPS + staging origin allowlist |
| **Production** | Live users (`https://spendwise-uope.onrender.com`) | Managed in Render Environment Variables / Secret Manager: `NODE_ENV=production`, `MONGODB_URI` (least-privilege DB user), 64-byte random `JWT_SECRET`, `GEMINI_API_KEY`, `CLIENT_ORIGIN` | Mandatory HTTPS + HSTS (`max-age=31536000`), strict CORS allowlist |

> [!CAUTION]
> **Fail-Fast Startup:** In `NODE_ENV=production`, missing `JWT_SECRET` or `MONGODB_URI` causes an immediate startup abort (`process.exit(1)`) — never falls back to a default key.

---

## 2. MongoDB Atlas Security & Backup / Restore Procedure

1. **Least-Privilege Database User:** Create a dedicated application user scoped solely to `readWrite` on the `spendwise` database (never `atlasAdmin` or `readWriteAnyDatabase`).
2. **Network Access:** Restrict IP Access List strictly to Render's outbound static IPs (or VPC peering / PrivateLink on M10+ clusters). Avoid `0.0.0.0/0` in production.
3. **Automated Backups:** Enable MongoDB Atlas Cloud Backups (daily snapshots, 14-day retention, point-in-time recovery).
4. **Quarterly Restore Verification Drill:**
   * Restore latest snapshot to an isolated staging cluster (`spendwise_restore_drill`).
   * Verify collection counts and indexes (`users`, `expenses`, `monthlybudgets`, `goals`, `subscriptions`, `refreshtokens`).
   * Run `npm test` against staging restore target, confirm zero schema corruption, then tear down drill cluster.

---

## 3. Monitoring, Health Checks & Redacted Logging

* **Health Probe:** `GET /api/health` returns HTTP `200` when Express + MongoDB Atlas are healthy (`503` if DB is disconnected). Configure Render health checks and external uptime alerts against `/api/health`.
* **Error Redaction:** `errorHandler.js` suppresses internal stack traces in production (`NODE_ENV=production`). `database.js` redacts passwords in MongoDB URIs before logging. `AuditEvent` logs security actions without monetary values, tokens, or passwords.

---

## 4. Secret Rotation Playbook

| Secret | Rotation Cadence | Procedure |
| :--- | :--- | :--- |
| **`JWT_SECRET`** | Every 90 days or immediately on suspected breach | Generate `openssl rand -hex 64`, update Render env var, redeploy. Existing access tokens expire; clients transparently re-authenticate or refresh as configured. |
| **`MONGODB_URI` Password** | Every 90 days | Create new Atlas DB user with identical `readWrite` role → update Render `MONGODB_URI` → redeploy → verify `/api/health` → delete old DB user. |
| **`GEMINI_API_KEY`** | Every 90 days | Generate fresh key in Google AI Studio with strict API restrictions → update Render env var → redeploy → revoke old key. |
| **Android Signing Key (`spendwise-release.jks`)** | Managed via **Play App Signing** | Keep upload keystore encrypted offline outside Git. Never commit `.jks` or `keystore.properties`. |

---

## 5. Incident Response Checklist

1. **Contain:** Revoke compromised credentials (`JWT_SECRET` rotation / `POST /api/auth/logout-all` / revoke `GEMINI_API_KEY` / disable compromised Atlas DB user).
2. **Assess:** Inspect `auditevents` collection for `TOKEN_REUSE_DETECTED`, spike in `LOGIN_FAILED`, or unauthorized `DATA_EXPORT` events.
3. **Remediate & Patch:** Deploy hotfix through CI (`npm test` + `./gradlew testStandardDebugUnitTest testAutoDetectDebugUnitTest`), verify zero regressions.
4. **Communicate:** Notify affected users transparently if any personal financial data exposure occurred, and force password resets where required.

---

## 6. Release Build & Distribution (Android Dual Flavors)

```bash
cd android-app
./gradlew testStandardDebugUnitTest testAutoDetectDebugUnitTest --no-daemon
./gradlew assembleStandardRelease assembleAutoDetectRelease --no-daemon
```

* **`SpendWise-standard-v3.0.0.apk`:** Zero restricted permissions (no `RECEIVE_SMS`, no `BIND_NOTIFICATION_LISTENER_SERVICE`) — safe for direct APK sideloading without Google Play Protect Enhanced Fraud Protection blocks. Supports Share-to-SpendWise & Smart Paste.
* **`SpendWise-autoDetect-v3.0.0.apk`:** Includes real-time `BankNotificationListener` for automatic UPI & bank notification spend recording — designed for **USB/ADB install** (`adb install -r`) and **Google Play Console (Internal Testing / Production)** distribution.
