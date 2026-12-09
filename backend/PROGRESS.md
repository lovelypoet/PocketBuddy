# PROGRESS — PocketBuddy Backend

> **Stack:** ASP.NET Core Web API (.NET 10) · PostgreSQL · EF Core · ASP.NET Core Identity · xUnit
> **Branch:** `main`

---

## 2026-12-09 — Finance CRUD APIs, Two-Way Sync API, Public Pages, & Interface Refactor

### 1. Finance CRUD APIs & Two-Way Offline-First Sync API (PR #7 — `b9f8fa5`)
- **Finance Services & Controllers** (`PocketBuddy.Services/Finance/` & `PocketBuddy.Api/Controllers/`):
  - `AccountsController` / `AccountService` (`/api/accounts`)
  - `CategoriesController` / `CategoryService` (`/api/categories`, protecting shared system categories)
  - `TransactionsController` / `TransactionService` (`/api/transactions`, including `TransactionItems` and transfer validation)
  - `BudgetsController` / `BudgetService` (`/api/budgets`)
  - `KeywordRulesController` / `KeywordRuleService` (`/api/keyword-rules`)
  - `ProfileController` / `ProfileService` (`/api/profile`)
  - Shared `AuthenticatedControllerBase` and `ServiceResult` for consistent JWT user isolation and ProblemDetails responses.
- **Two-Way Offline-First Sync API** (`PocketBuddy.Services/Sync/` & `SyncController`):
  - `POST /api/sync`: Topological batch push + delta pull using `Guid Id` (`syncUuid`), Last-Write-Wins (LWW) conflict handling on `UpdatedAt`, and soft-delete tombstones (`IsDeleted`).
  - `GET /api/sync/pull?since=...`: Incremental delta pull (or full snapshot when `since` is omitted).
- **Public Compliance Pages** (`PublicPagesController`):
  - Added HTML pages at `/`, `/privacy`, `/terms`, and `/data-deletion` to support Google OAuth and Facebook App Review.
- **Tests**: Added `FinanceAndSyncApiTests.cs` and `PublicPagesTests.cs` (20 backend tests total).

### 2. Android Cloud Sync Integration Merged (PR #8 — `36a01b0`)
- Merged Android's Room SQLite v2 sync schema (`syncUuid`, `updatedAtMillis`, `isDeleted`), `AuthApiService`, `CloudSyncService`, and `SocialAuthHelper` into `main`, connecting the Android app end-to-end to the Render backend API.

### 3. Service Interface Extraction Refactor (`ff0315c`)
- Extracted all 7 embedded service interfaces into their own dedicated files so every interface in `PocketBuddy.Services` lives in its own file:
  - `IAccountService.cs`, `IBudgetService.cs`, `ICategoryService.cs`, `IKeywordRuleService.cs`, `IProfileService.cs`, `ITransactionService.cs`, `ISyncService.cs`.
- Verified clean build (`0 Warnings, 0 Errors`) across all 5 projects.

---

## 2026-12-08 — PostgreSQL Setup, Cloud Domain Schema, Auth (JWT + Google/Facebook), & Render Deploy Config

### 1. Switched Database from SQL Server to PostgreSQL
- Replaced `Microsoft.EntityFrameworkCore.SqlServer` with `Npgsql.EntityFrameworkCore.PostgreSQL` (`10.0.3`) in `PocketBuddy.Repository`.
- Switched `ApplicationDbContext` registration to `UseNpgsql(...)` with automatic parsing for Render's `postgres://` / `postgresql://` `DATABASE_URL` URI (`SslMode = Require`).
- Updated `docker-compose.yml` and `.env.example` from SQL Server 2022 (`1433`) to `postgres:17-alpine` (`${POSTGRES_PORT:-5432}:5432`).

### 2. Cloud Domain Models, Ownership, & EF Core Configurations
- Aligned cloud entities with the Android data contract (`frontend/pocketbuddy-android/ARCHITECTURE.md` & `Entities.kt`) while keeping Android-local notification data off the cloud for privacy:
  - **Enums (`PocketBuddy.Domain/Enums/`)**: `AccountType`, `CategoryType`, `TransactionType`, `TransactionSource` (mapped to exact Android `UPPER_SNAKE_CASE` strings in PostgreSQL and JSON).
  - **Cloud Financial Entities (`PocketBuddy.Domain/Entities/`)**: `Account`, `Category`, `Transaction`, `TransactionItem`, `Budget`, `KeywordRule`.
    - Standardized on `Guid Id` (`uuid`, 1-to-1 with Android's `syncUuid`), `DateTimeOffset UpdatedAt` (UTC), and `bool IsDeleted` (soft delete).
    - Fixed `TransactionItem.LinePortal` → `LineTotal` and aligned VND amounts to `long` (`bigint`) and timestamps to Unix milliseconds.
    - Excluded `PendingNotification`, `NotificationDebugLog`, and `Transaction.RawNotificationText` from Cloud PostgreSQL (kept Android-local for privacy).
  - **User Ownership & Data Isolation**:
    - Added `ApplicationUser : IdentityUser` (`DisplayName`, `BaseCurrency = "VND"`, `CycleStartDay = 1`) in `PocketBuddy.Repository/Identity/`.
    - Mapped all 7 Identity tables explicitly to snake_case (`users`, `roles`, `user_roles`, `user_claims`, `user_logins`, `user_tokens`, `role_claims`).
    - Added `UserId` FK → `users("Id")` (`RESTRICT`) to `accounts`, `transactions`, `budgets`, `keyword_rules`; nullable `UserId` on `categories` (`null` = shared system category, non-null = custom user category); `transaction_items` inherits ownership via `TransactionId` (`CASCADE`).
    - Added filtered unique indexes (`WHERE "IsDeleted" = false`) on `budgets (UserId, CategoryId, YearMonth)` and `keyword_rules (UserId, Keyword, Type)`.
- Created `PocketBuddy.Services/DTOs.cs` with explicit request/response DTOs and `.ToDto()` mappings for all 6 cloud financial entities.

### 3. Authentication & External Login (JWT + Rotating Refresh Tokens + Google/Facebook)
- **Refresh Token Rotation & Reuse Detection**:
  - Added `RefreshToken` entity (`refresh_tokens`) with `FamilyId`, `TokenHash` (SHA-256, unique), `ExpiresAt`, `CreatedAt`, `RevokedAt`, `ReplacedByTokenId` (self-FK), `RevokedReason`, and `DeviceName`.
  - Implemented `JwtTokenService` and `AuthService`: rotating refresh tokens within the same `FamilyId`, and revoking the entire token family if a previously revoked token is reused.
- **Google & Facebook Login**:
  - Added `IExternalAuthVerifier`, `GoogleAuthVerifier` (verifies Google OIDC `IdToken` via Google's cached JWKS), and `FacebookAuthVerifier` (verifies `AccessToken` via Meta Graph API `/debug_token` and `/me`).
  - Auto-links external logins to existing email+password accounts when email is verified; rejects missing email with `400 Bad Request`.
  - Persists external logins in Identity's `user_logins` table.
- **API Endpoints (`AuthController` at `/api/auth`)**:
  - `POST /api/auth/register`, `POST /api/auth/login`, `POST /api/auth/google`, `POST /api/auth/facebook`, `POST /api/auth/refresh`, `POST /api/auth/logout` (`[Authorize]`), `GET /api/auth/me` (`[Authorize]`).

### 4. EF Core Migration & Live PostgreSQL Verification
- Added `ApplicationDbContextFactory` (`IDesignTimeDbContextFactory`).
- Generated clean `20261208164805_InitialCreate` migration and applied it to local Docker PostgreSQL (`pocketbuddy-postgres-1`).
- Verified live schema via `psql`: all **15 tables**, `uuid` PKs/FKs, `UpdatedAt`, `IsDeleted`, all `users("Id")` foreign keys, and filtered unique indexes confirmed.

### 5. Render Deployment Readiness
- Created multi-stage `.NET 10` [backend.Dockerfile](../docker/backend.Dockerfile), [.dockerignore](../.dockerignore), and [render.yaml](../render.yaml) (Render PostgreSQL + Docker Web Service with `/health` check).
- Added opt-in `Swagger:Enabled` and `Database:AutoMigrate` configuration toggles in `Program.cs`.

---

## Next Steps
- [ ] Verify Render auto-deploy of latest `main` (`/health`, `/swagger`, `/api/sync`, `/privacy`, `/terms`, `/data-deletion`).
- [ ] Run full 20/20 backend test suite against local PostgreSQL once Docker Desktop is running.
- [ ] Connect `pocketbuddy-web` (React) to the live backend API.
