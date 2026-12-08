# PROGRESS — PocketBuddy Backend

> **Stack:** ASP.NET Core Web API (.NET 10) · PostgreSQL · EF Core · ASP.NET Core Identity · xUnit  
> **Branch:** `feat/backend-auth-postgres`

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
    - Standardized on `Guid Id` (`uuid`, 1-to-1 with Android's future `syncUuid`), `DateTimeOffset UpdatedAt` (UTC), and `bool IsDeleted` (soft delete).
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
  - Persists external logins in Identity's `user_logins` table (no extra tables needed).
- **API Endpoints (`AuthController` at `/api/auth`)**:
  - `POST /api/auth/register`
  - `POST /api/auth/login`
  - `POST /api/auth/google`
  - `POST /api/auth/facebook`
  - `POST /api/auth/refresh`
  - `POST /api/auth/logout` (`[Authorize]`)
  - `GET /api/auth/me` (`[Authorize]`)

### 4. EF Core Migration & Live PostgreSQL Verification
- Added `ApplicationDbContextFactory` (`IDesignTimeDbContextFactory`).
- Generated clean `20261208164805_InitialCreate` migration and applied it to local Docker PostgreSQL (`pocketbuddy-postgres-1`).
- Verified live schema via `psql`: all **15 tables** (`__EFMigrationsHistory`, 7 Identity tables, `refresh_tokens`, 6 financial tables), `uuid` PKs/FKs, `UpdatedAt`, `IsDeleted`, all `users("Id")` foreign keys, and filtered unique indexes confirmed.

### 5. Render Deployment Readiness
- Created multi-stage `.NET 10` [backend.Dockerfile](../docker/backend.Dockerfile), [.dockerignore](../.dockerignore), and [render.yaml](../render.yaml) (Render PostgreSQL + Docker Web Service with `/health` check).
- Added opt-in `Swagger:Enabled` and `Database:AutoMigrate` configuration toggles in `Program.cs`.
- Committed and pushed to branch `feat/backend-auth-postgres` (`e0013e6`).

### 6. Verification Results
- `dotnet test PocketBuddy.sln --no-restore`: **Build succeeded (0 Warnings, 0 Errors)** — **Passed: 7 / 7**:
  - `HealthCheckTests` (1/1)
  - `AuthTests` (2/2 — register, login, `/me`, logout, refresh rotation, family reuse detection)
  - `ExternalAuthTests` (4/4 — Google new/returning user, Google auto-link, invalid/unverified rejection, Facebook login & missing-email rejection)

---

## Next Steps
- [ ] Deploy `feat/backend-auth-postgres` on Render and smoke-test `/health` and `/api/auth/*` via Swagger.
- [ ] Implement core financial services & controllers with strict `UserId` JWT isolation:
  - `Accounts` CRUD + archiving + balance calculation
  - `Categories` CRUD (protecting shared system categories)
  - `Transactions` + `TransactionItems` CRUD (atomic updates/reversals, transfers excluded from income/expense)
  - `Budgets` CRUD + monthly expense usage tracking
  - `KeywordRules` CRUD
- [ ] Seed default system categories (`IsDefault = true`, `UserId = null`).
