# SpendWise — Offline-First Synchronization Protocol Specification

**Version:** 3.0.0  
**Local Source of Truth:** Encrypted Room SQLite Database (SQLCipher AES-256)  
**Background Transport:** Android WorkManager (`FinanceSyncWorker`) over HTTPS REST API

---

## 1. Core Architectural Guarantees

1. **Zero-Network Write Availability:** Every expense, income, edit, delete, budget update, savings goal, and subscription writes to encrypted Room **immediately** (< 20ms) without waiting on network I/O.
2. **Client-Generated Idempotency Keys:** Every mutable entity receives a client-generated UUID v4 (`clientId`) on creation. Retrying a timed-out HTTP sync request **never** creates duplicate server records.
3. **Tombstone Deletions:** Deleting a record that has already synced (`serverId != null`) sets `isDeleted = true`, `syncStatus = PENDING_SYNC`, `updatedAt = nowMs`. It disappears immediately from UI queries and is only hard-purged locally once the server acknowledges deletion. Records that have never synced (`serverId == null`) are hard-deleted locally immediately.
4. **No Silent Overwrites:** Pulling remote server changes **never** overwrites a local record whose `syncStatus` is `PENDING_SYNC`, `LOCAL_ONLY`, or `FAILED`.

---

## 2. Synchronization State Machine

```mermaid
stateDiagram-v2
    [*] --> LOCAL_ONLY: Created Offline
    LOCAL_ONLY --> PENDING_SYNC: Enqueued in WorkManager
    PENDING_SYNC --> SYNCED: Server 200 OK (serverId bound)
    PENDING_SYNC --> FAILED: Server 4xx Validation Error
    PENDING_SYNC --> PENDING_SYNC: Network / 5xx (WorkManager Exponential Backoff)
    SYNCED --> PENDING_SYNC: Local Edit or Soft-Delete Tombstone
    FAILED --> PENDING_SYNC: User Retry / Edit Fix
```

---

## 3. Protocol Sequence (`FinanceSyncWorker.doWork()`)

1. **Pre-Flight Auth Check:** Verify `SecureTokenStore.isLoggedIn()` and non-blank `userId`. If logged out, terminate cleanly (`Result.success()`).
2. **Phase A — Push Expenses (`POST /api/expenses/sync`):**
   * Query `transactionDao.getUnsyncedForUser(userId)` (batched up to 100 items per call).
   * Split into `upserts` (`!isDeleted`) and `deletes` (`isDeleted`).
   * Send `clientId`, `serverId`, `amountPaise`, `category`, `date` (`YYYY-MM-DD`), `transactionType`, `merchant`, `paymentMethod`, `bank`, `currency`, `source`, `transactionReference`, `fingerprint`, and UTC ISO-8601 `clientUpdatedAt`.
   * **Conflict Resolution (Last-Write-Wins with Conflict Receipt):**
     * Server compares `clientUpdatedAt` against `existing.updatedAt`.
     * If `server.updatedAt > clientUpdatedAt` on a conflicting server edit, server returns the authoritative `serverRecord` inside `conflicts[]` so client updates Room cleanly without silent loss.
     * On `synced[]`, client binds `serverId` and marks `syncStatus = SYNCED`.
     * On confirmed `deletes[]`, client hard-deletes local tombstones.
3. **Phase B — Push Budgets (`PUT /api/budgets/:month`):**
   * Push every dirty `BudgetEntity` (`monthlyLimitPaise` + `categoryLimits`) and mark `SYNCED`.
4. **Phase C — Push Goals (`POST /api/goals/sync`) & Subscriptions (`POST /api/subscriptions/sync`):**
   * Same idempotent `clientId` upsert + tombstone delete pattern for `GoalEntity` and `SubscriptionEntity`.
5. **Phase D — Incremental Delta Pull (`GET /api/expenses?since=<cursor>`, `/api/budgets`, `/api/goals`, `/api/subscriptions`):**
   * Pull updates modified after `lastSyncServerCursor` (or full initial hydration on fresh login).
   * Merge into Room **skipping any row where local `syncStatus != SYNCED`**.
   * Persist `lastSyncTimestamp` and `lastSyncServerCursor` in `UserPreferencesRepository`.
6. **Failure & Retry Handling:**
   * Network / 5xx errors return `Result.retry()` with WorkManager exponential backoff (`15s → 30s → 60s → ...`).
   * 401 Unauthorized is intercepted transparently by `TokenAuthenticator` (`POST /api/auth/refresh`) before failing.
   * After 3 consecutive failures, post a single non-intrusive local notification (`CHANNEL_SYNC_STATUS`) assuring the user their data is safely stored offline.

---

## 4. Timezone & Currency Correctness

* **Monetary Values:** Stored strictly as 64-bit integer minor units (`amountPaise: Long` on Android, integer `amountPaise` in MongoDB) to eliminate IEEE-754 floating-point drift.
* **Accounting Dates:** Stored as timezone-independent calendar strings `YYYY-MM-DD` evaluated in the user's local device timezone (`LocalDate.now()`), while sync conflict timestamps (`createdAt`, `updatedAt`, `clientUpdatedAt`) use UTC epoch milliseconds / ISO-8601 instants.
