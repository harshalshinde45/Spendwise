# SpendWise — Native Android Personal Finance Assistant

A complete, offline-first native Android application built with **Kotlin**, **Jetpack Compose**, **Material 3**, **Room**, **WorkManager**, **DataStore**, and **Retrofit**, backed by the existing SpendWise Node.js + Express + MongoDB + Google Gemini backend.

---

## Architecture & Security Highlights

* **Google Play Protect Compliant (Zero High-Risk Permissions):** Declares only `INTERNET`, `ACCESS_NETWORK_STATE`, and optional `POST_NOTIFICATIONS`. Does **not** declare `RECEIVE_SMS`, `READ_SMS`, `BIND_NOTIFICATION_LISTENER_SERVICE`, or `BIND_ACCESSIBILITY_SERVICE`, avoiding Google Play Protect's Enhanced Fraud Protection blocks on sideloaded APKs.
* **Privacy-First Smart Import (Share-to-SpendWise & Smart Paste):** Share any bank or UPI transaction text directly to SpendWise via Android's standard `ACTION_SEND` share sheet, or paste it in the **Review** screen. The on-device parser drops OTPs, failed/pending alerts, and promos strictly in memory, stages only structured fields in Room's **Pending Review Queue**, and requires explicit user confirmation before saving.
* **Production Hardening:**
  * Strict HTTPS-only `network_security_config.xml` in release builds (localhost/emulator cleartext is restricted strictly to `src/debug/`).
  * `android:allowBackup="false"`, `android:fullBackupContent="false"`, and `data_extraction_rules.xml` excluding shared preferences and databases from cloud backup / device transfer.
  * R8 code shrinking, obfuscation, and resource shrinking (`isMinifyEnabled = true`, `isShrinkResources = true`, `isDebuggable = false`).
  * Signed with an RSA-2048 release keystore (APK Signature Scheme v2 + v3) via gitignored `keystore.properties`.
  * Branded Android 12+ Splash Screen (`androidx.core:core-splashscreen`) using SpendWise's Deep Indigo (`#051230`) emblem.
* **Offline-First Single Source of Truth (Room):** Every expense, income, edit, delete, and budget is saved immediately to Room (`SpendWiseDatabase`) with a UUID `clientId` idempotency key and `syncStatus` (`LOCAL_ONLY`, `PENDING_SYNC`, `SYNCED`, `FAILED`).
* **Automatic Background Sync (WorkManager):** `FinanceSyncWorker` runs with `NetworkType.CONNECTED` and exponential backoff, batching upserts/deletes to `POST /api/expenses/sync` with last-write-wins conflict resolution and merging remote updates without overwriting unsynced local changes.
* **Refresh-Token Rotation:** `TokenAuthenticator` transparently refreshes expired JWTs via `POST /api/auth/refresh` (with server-side token-family reuse detection) and stores credentials in AES-256 `EncryptedSharedPreferences`.
* **Local Financial Intelligence Engine:** Computes monthly spending, income, remaining budget, **Daily Safe Spending Allowance**, category caps, exhaustion estimates, unusual spending outliers, and configurable budget alerts (`50%`, `75%`, `90%`, `100%`) completely offline.
* **Gemini AI Financial Assistant:** Uses `POST /api/ai/insights` and `POST /api/ai/assistant` on the backend (no API keys in Android) with graceful local fallback when offline.

---

## Building & Testing Locally

### Prerequisites
* **JDK 17** (`JAVA_HOME=/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home`)
* **Android SDK 34** (`platforms;android-34`, `build-tools;34.0.0`, `platform-tools`)

### Commands
```bash
cd android-app
./gradlew testDebugUnitTest      # Run all Kotlin unit tests
./gradlew assembleDebug          # Build Debug APK
./gradlew assembleRelease        # Build R8-shrunk, signed Release APK (requires local keystore.properties)
```

The signed Release APK is generated at `android-app/app/build/outputs/apk/release/app-release.apk` and copied to the repository root deliverable path **`SpendWise.apk`**.
