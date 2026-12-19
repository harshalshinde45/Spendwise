# SpendWise — Native Android Personal Finance Assistant

A complete, offline-first native Android application built with **Kotlin**, **Jetpack Compose**, **Material 3**, **Room**, **WorkManager**, **DataStore**, and **Retrofit**, backed by the existing SpendWise Node.js + Express + MongoDB + Google Gemini backend.

---

## Architecture Highlights

* **Offline-First Single Source of Truth (Room):** Every expense, income, edit, delete, and budget is saved immediately to Room (`SpendWiseDatabase`) with a UUID `clientId` idempotency key and `syncStatus` (`LOCAL_ONLY`, `PENDING_SYNC`, `SYNCED`, `FAILED`).
* **Automatic Background Sync (WorkManager):** `FinanceSyncWorker` runs with `NetworkType.CONNECTED` and exponential backoff, batching upserts/deletes to `POST /api/expenses/sync` with last-write-wins conflict resolution and merging remote updates without overwriting unsynced local changes.
* **Refresh-Token Rotation:** `TokenAuthenticator` transparently refreshes expired JWTs via `POST /api/auth/refresh` (with server-side token-family reuse detection) and stores credentials in AES-256 `EncryptedSharedPreferences`.
* **Local Financial Intelligence Engine:** Computes monthly spending, income, remaining budget, **Daily Safe Spending Allowance**, category caps, exhaustion estimates, unusual spending outliers, and configurable budget alerts (`50%`, `75%`, `90%`, `100%`) completely offline.
* **Privacy-First Automatic Detection:**
  * Opt-in `SmsReceiver` (never requested on launch; explicit user consent dialog).
  * Play-Store-friendly optional `BankNotificationListener` (`NotificationListenerService`) restricted to 8 whitelisted Indian bank/UPI packages.
  * Raw SMS and notification texts are processed strictly in memory—never stored or uploaded. Detected transactions enter Room's **Pending Review Queue** so users can **Confirm**, **Edit**, or **Reject** them before saving.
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
```

The installable APK is generated at `android-app/app/build/outputs/apk/debug/app-debug.apk` and copied to the repository root deliverable path **`SpendWise.apk`**.
