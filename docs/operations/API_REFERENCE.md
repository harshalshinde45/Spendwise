# SpendWise — REST API Reference (v3.0.0)

**Base URL (Production):** `https://spendwise-uope.onrender.com/api`  
**Authentication:** `Authorization: Bearer <access_jwt>` (required on all non-public endpoints).  
**Money Convention:** All monetary values are stored and exchanged as exact integer minor units (`amountPaise`, `targetPaise`, `savedPaise`, where `₹1.00 = 100 paise`).

---

## Health
* `GET /api/health` — System & MongoDB connectivity status.

## Authentication & Session Security (`/api/auth`)
* `POST /api/auth/register` — Create account (min 8-char password, `scrypt` hashed, returns JWT + rotating refresh token).
* `POST /api/auth/login` — Authenticate (supports transparent legacy `bcrypt → scrypt` upgrade, 5-attempt brute-force lockout).
* `POST /api/auth/refresh` — Rotate refresh token (replay reuse detection revokes entire token family).
* `POST /api/auth/logout` — Revoke current refresh token.
* `POST /api/auth/logout-all` *(Auth)* — Revoke all sessions across every device and increment `mobileTokenVersion`.
* `GET /api/auth/me` *(Auth)* — Authenticated user profile (`id`, `name`, `email`, `isEmailVerified`).
* `POST /api/auth/verify-email` *(Auth)* — Verify email using hashed 6-digit code.
* `POST /api/auth/resend-verification` *(Auth)* — Issue fresh email verification code.
* `GET /api/auth/sessions` *(Auth)* — List active non-revoked device sessions.
* `DELETE /api/auth/sessions/:familyId` *(Auth)* — Revoke a specific device session owned by user.
* `POST /api/auth/forgot-password` — Prepare short-lived hashed password reset code (generic anti-enumeration response).
* `POST /api/auth/reset-password` — Verify code, update password, revoke all active tokens.
* `DELETE /api/auth/account` *(Auth + Password Reauth)* — Permanently delete user account and purge all collections.

## Expenses & Offline Sync (`/api/expenses`)
* `GET /api/expenses` *(Auth)* — List owner-scoped expenses (optional `?month=YYYY-MM`).
* `POST /api/expenses` *(Auth)* — Create expense/income/refund.
* `PUT /api/expenses/:id` *(Auth)* — Update owner-scoped transaction.
* `DELETE /api/expenses/:id` *(Auth)* — Delete owner-scoped transaction.
* `POST /api/expenses/sync` *(Auth)* — Idempotent batch upsert + conflict resolution + delete sync using UUID `clientId`.

## Budgets, Goals & Subscriptions
* `GET /api/budgets/:month` & `PUT /api/budgets/:month` *(Auth)* — Monthly limit + `categoryLimits` map.
* `GET /api/goals`, `POST /api/goals`, `PUT /api/goals/:id`, `DELETE /api/goals/:id`, `POST /api/goals/:id/contribute`, `POST /api/goals/sync` *(Auth)*.
* `GET /api/subscriptions`, `POST /api/subscriptions`, `PUT /api/subscriptions/:id`, `DELETE /api/subscriptions/:id`, `POST /api/subscriptions/sync` *(Auth)*.

## Specialized Hybrid Financial AI (`/api/ai`) — Per-User Rate Limited
* `GET /api/ai/status` *(Auth)* — Gemini readiness status (never exposes API keys).
* `POST /api/ai/parse-expense` *(Auth)* — Natural-language expense draft parser (**zero-write guarantee**).
* `POST /api/ai/insights` *(Auth)* — Monthly AI spending analysis & category limit recommendations.
* `POST /api/ai/assistant` *(Auth)* — Hybrid financial Q&A grounded in deterministic server facts + prompt-injection protection.

## Privacy & Security Audit (`/api/privacy`)
* `GET /api/privacy/export` *(Auth)* — Complete owner-scoped JSON export (profile, expenses, budgets, goals, subscriptions, devices).
* `GET /api/privacy/audit-log` *(Auth)* — Latest 30 redacted security audit events.
