# SpendWise — Native Android Personal Finance Assistant

A complete, offline-first native Android application built with **Kotlin**, **Jetpack Compose**, **Material 3**, **Room**, **WorkManager**, **DataStore**, and **Retrofit**, backed by the existing SpendWise Node.js + Express + MongoDB + Google Gemini backend.

---

## Architecture & Security Highlights

* **Automatic Real-Time Notification Spend Detection (`BankNotificationListener`):** Monitors incoming notifications locally from 23 Indian UPI & banking apps (GPay, PhonePe, Paytm, BHIM, CRED, Amazon Pay, Navi, Super.money, Jupiter, Fi, Slice, Airtel, HDFC, ICICI, SBI, Axis, Kotak, IDFC, IndusInd, BoB, PNB, Canara) plus SMS/Messages apps (Google Messages, Samsung Messages, Truecaller, SMS Organizer) using strict two-stage bank-sender + transaction-body filtering. Personal chats, OTPs, failed/pending alerts, promos, and UPI collect requests are discarded strictly in memory; verified spends are deduplicated (including 3-minute dual-notification protection for GPay + Bank SMS), auto-recorded to Room immediately (or queued in Review if preferred), and synced to MongoDB via WorkManager.
* **Smart Import Fallback (Share-to-SpendWise & Smart Paste):** Users can also share any bank/UPI text via Android's `ACTION_SEND` share sheet or paste it inside the Review screen.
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
