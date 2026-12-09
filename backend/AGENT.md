# AGENTS.md — PocketBuddy Backend

## 1. Project Overview

PocketBuddy is an offline-first personal finance application.

This folder contains the Backend component, which is responsible for:
- Providing REST APIs for the Android application.
- Managing financial data and enforcing business rules.
- Persisting server-side data in PostgreSQL.
- Preparing the system for future account authentication and cloud synchronization.
- Maintaining data consistency between Backend and Android.

### Role & Collaboration

The Backend and Android applications are developed as separate components of the same product.

**Backend development must follow the shared product requirements and the Android data contract.**

Reference documents:
- `frontend/pocketbuddy-android/PRD.md` — Product requirements.
- `frontend/pocketbuddy-android/ARCHITECTURE.md` — Android architecture, Room schema and data flow.
- `frontend/pocketbuddy-android/DESIGN.md` — Android UI and design decisions.
- `frontend/pocketbuddy-android/RULES.md` — Frontend development rules.
- `frontend/pocketbuddy-android/TASKS.md` — Frontend task tracking.
- `frontend/pocketbuddy-android/PROGRESS.md` — Frontend implementation progress.

Read the relevant documents before changing shared data models or business behavior.

### Core Product Principles

1. **Offline-first:** Android must remain usable without a Backend connection.
2. **Data integrity:** Financial calculations and database operations must remain consistent.
3. **Contract consistency:** Backend models and API responses must align with Android's data model.
4. **Privacy:** Financial and notification data must not be exposed unnecessarily.
5. **Simplicity:** Prefer straightforward solutions over unnecessary abstractions.
6. **Sync-ready:** Keep future synchronization in mind without implementing it prematurely.

---

## 2. Tech Stack & Commands

### Tech Stack

| Component | Technology |
|---|---|
| Language | C# |
| Backend Framework | ASP.NET Core Web API |
| Runtime | .NET 10 |
| Database | PostgreSQL |
| ORM | Entity Framework Core |
| API Style | REST API |
| Testing | xUnit / compatible .NET testing framework |
| Version Control | Git |

Use the versions and packages already configured in the repository. Do not upgrade dependencies without a clear reason.

### Common Commands

Run commands from the Backend project or solution directory.

**General**

```bash
dotnet --version
dotnet restore
dotnet build
dotnet run
dotnet test
```

**Entity Framework Core**

```bash
dotnet ef migrations add MigrationName
dotnet ef database update
dotnet ef migrations script
```

**Important:**
- Inspect the existing solution and project structure before running commands.
- Do not create migrations just to experiment.
- Do not apply migrations to production without explicit approval.
- Do not modify existing migrations to rewrite database history unless explicitly requested.
- Verify that the application builds and tests pass after changes.

---

## 3. Backend Architecture & Data Contract

### 3.1 Architecture Principles

Follow the existing Backend architecture.

Use clear separation of responsibilities:

- **API:** HTTP endpoints, request validation, response formatting.
- **Application:** Application workflows and business operations.
- **Domain:** Core entities, business rules and domain behavior.
- **Infrastructure:** PostgreSQL, EF Core, repositories and external integrations.

The intended request flow is:

```text
Android Application
       |
       | HTTP Request
       v
API Controller
       |
       v
Application Service
       |
       v
Domain Rules
       |
       v
Repository / Infrastructure
       |
       v
PostgreSQL
```

For data retrieval, return the result through the same layers to the API.

**Architecture rules:**
- Controllers must remain thin.
- Do not put financial business rules directly in Controllers.
- Keep database access inside the Infrastructure layer.
- Use Dependency Injection.
- Use asynchronous operations for I/O.
- Do not introduce CQRS, MediatR, event sourcing or other architectural patterns unless the project genuinely requires them.
- Do not create excessive interfaces, services or abstractions for simple operations.
- Follow the existing naming and layering conventions before introducing new ones.

### 3.2 Shared Domain Model

The Backend must maintain compatibility with the Android data model.

Use the following concepts and naming consistently:

| Android concept | Backend concept |
|---|---|
| `ACCOUNTS` | `Account` |
| `CATEGORIES` | `Category` |
| `TRANSACTIONS` | `Transaction` |
| `TRANSACTION_ITEMS` | `TransactionItem` |
| `BUDGETS` | `Budget` |
| `PENDING_NOTIFICATIONS` | `PendingNotification` |
| `KEYWORD_RULES` | `KeywordRule` |
| `NOTIFICATION_DEBUG_LOGS` | `NotificationDebugLog` |

Do not rename `Account` to `Wallet`, or change other shared concepts, without agreement between Backend and Frontend.

### 3.3 Transaction Contract

Transaction types must match Android:

```text
EXPENSE
INCOME
TRANSFER
```

Important fields:

| Field | Meaning |
|---|---|
| `id` | Transaction identifier |
| `type` | EXPENSE / INCOME / TRANSFER |
| `amount` | Positive VND amount |
| `accountId` | Source or primary account |
| `toAccountId` | Destination account for transfers |
| `categoryId` | Nullable category reference |
| `merchantName` | Optional merchant |
| `note` | Optional description |
| `transactionTimeMillis` | Transaction time |
| `source` | MANUAL / QUICK_TEXT / NOTIFICATION |

Additional rules:
- `amount` must be greater than zero.
- `accountId` must reference an existing account.
- `toAccountId` is required for TRANSFER.
- `toAccountId` must be different from `accountId`.
- `categoryId` must be compatible with the transaction type when applicable.
- TRANSFER must not be treated as INCOME or EXPENSE.
- Do not silently change a transaction type or infer missing financial information.

### 3.4 Transaction Items

A Transaction can contain multiple TransactionItems.

Relationship:

```text
Transaction 1 -------- N TransactionItem
```

Each item belongs to exactly one transaction.

Fields:
- `transactionId`
- `itemName`
- `quantity`
- `unitPrice`
- `lineTotal`

Rules:
- Deleting a transaction must handle its items consistently.
- Do not allow orphaned TransactionItems.
- Preserve the relationship when editing a transaction.
- Keep the total amount and item totals consistent according to the agreed product rules.

### 3.5 Account Contract

Account types must match Android:

```text
CASH
BANK
E_WALLET
CREDIT_CARD
```

Relevant fields:
- `name`
- `type`
- `initialBalance`
- `iconKey`
- `colorHex`
- `linkedPackageName`
- `isArchived`
- `createdAt`

Do not assume that all account types behave identically. In particular, credit card balance semantics must follow an explicitly agreed business rule.

### 3.6 Category Contract

Category types:

```text
EXPENSE
INCOME
```

Relevant fields:
- `name`
- `type`
- `iconKey`
- `colorHex`
- `isDefault`
- `sortOrder`

A category must not be used with an incompatible transaction type.

### 3.7 Budget Contract

A Budget is associated with a Category and a monthly period.

Relevant fields:
- `categoryId`
- `yearMonth` — format `YYYY-MM`
- `limitAmount`
- `updatedAt`

Rules:
- Budget usage is calculated from eligible EXPENSE transactions only.
- INCOME and TRANSFER must not increase budget usage.
- Prevent duplicate budgets for the same category and period.
- Validate that the referenced category exists and is an EXPENSE category.

### 3.8 Money & Time Conventions

**Money**
- Android stores VND amounts as integer values (`Long`).
- Backend must preserve the same monetary representation.
- Use C# `long` and PostgreSQL `bigint` for VND integer amounts.
- Do not use `float` or `double` for monetary calculations.
- Do not silently convert amounts between integer and floating-point representations.
- Validate amount boundaries before persistence.

**Time**
- Android currently uses Unix timestamps in milliseconds for fields such as `transactionTimeMillis` and `receivedAtMillis`.
- Preserve the agreed timestamp unit across API requests and responses.
- Use explicit UTC handling internally where appropriate.
- Never mix seconds and milliseconds.
- Do not silently interpret a local date as UTC or vice versa.

**Naming**
- Keep API JSON field names compatible with Android.
- Use consistent enum values and nullability.
- Document intentional differences between C# property names and API JSON names.

---

## 4. Business Logic & Data Integrity

Financial operations must be correct before they are considered complete.

### 4.1 Transaction Rules

**Create Expense**
- Validate the account.
- Validate the category.
- Validate the positive amount.
- Apply the expense to the correct account balance.
- Include it in eligible budget calculations.

**Create Income**
- Validate the account.
- Validate the category.
- Validate the positive amount.
- Apply the income to the correct account balance.

**Create Transfer**
- Validate both accounts.
- Ensure source and destination accounts are different.
- Decrease the source account balance.
- Increase the destination account balance.
- Do not count the transfer as income or expense.
- Total assets across the two accounts must remain unchanged, assuming both account balances use the same balance convention.

**Update Transaction**
- Reverse the previous financial impact.
- Apply the new financial impact.
- Update associated items and related data consistently.
- Do not apply the new amount on top of the old amount without reversing the old operation.

**Delete Transaction**
- Reverse its financial impact.
- Handle related TransactionItems according to the relationship rules.
- Keep reports and budget calculations consistent.

### 4.2 Database Transactions

Financial changes that depend on one another must be atomic.

For example, a Transfer should not decrease the source account if increasing the destination account fails.

Use database transactions where multiple writes must succeed or fail together.

### 4.3 Account & Category Deletion

- Do not physically delete financial records when doing so would destroy transaction history.
- Prefer archiving where appropriate.
- Define foreign-key and delete behaviors explicitly.
- Never introduce cascading deletion that could unintentionally remove financial history.

### 4.4 Validation

Validate data on the Backend even if Android already validates it.

Never trust client-side validation as the only protection.

Reject invalid or ambiguous financial operations with meaningful API errors.

### 4.5 Reporting

Keep the following concepts separate:

- Total Balance: sum of account balances under the agreed balance convention.
- Income: sum of eligible INCOME transactions.
- Expense: sum of eligible EXPENSE transactions.
- Net Cash Flow: Income minus Expense.
- Budget Usage: eligible EXPENSE transactions within the budget period.

Transfers must not distort income, expense or net cash flow reports.

---

## 5. API Design & Frontend Collaboration

### 5.1 API Principles

- Use REST conventions.
- Use appropriate HTTP methods and status codes.
- Keep request and response DTOs explicit.
- Do not expose EF Core entities directly as API responses.
- Validate request data before executing business operations.
- Return consistent error responses.
- Avoid unnecessary API endpoints that duplicate existing operations.
- Do not make Android depend on internal Backend implementation details.

### 5.2 Contract Changes

Before changing a shared entity, enum, field, relationship or API response:

1. Inspect the corresponding Android model.
2. Identify which screens, repositories and business flows depend on it.
3. Determine whether the change is backward-compatible.
4. Update the Backend and Android contract documentation.
5. Communicate the change before implementing incompatible behavior.

Never silently rename or remove a shared field.

### 5.3 Offline-first & Future Synchronization

Android is the primary offline-first application.

Backend must not assume that every transaction is immediately created on the server.

Future synchronization may introduce:

```text
syncUuid
updatedAtMillis
isDeleted
sync_queue
```

Rules for future compatibility:
- Do not rely exclusively on server-generated IDs for identifying records across devices.
- Avoid destructive updates that make synchronization impossible.
- Keep deletion and update semantics explicit.
- Consider duplicate requests and retry behavior when designing future synchronization APIs.
- Do not implement synchronization prematurely unless requested.
- Do not introduce authentication or cloud dependencies without an agreed product requirement.

### 5.4 Bank Notifications

Android currently handles bank notification listening and parsing.

Backend must respect the distinction between:

- A notification received from Android.
- A parsed notification candidate.
- A financial transaction confirmed by the user.

A pending notification is not automatically a real transaction.

Rules:
- Do not automatically create a financial transaction from an unconfirmed notification.
- Do not assume Backend has direct access to Android notification events.
- Do not store or log OTPs.
- Avoid unnecessary storage or exposure of raw notification content.
- Do not upload notification data without an explicit product requirement and user authorization.

---

## 6. Security & Protected Areas

### Security Rules

- Never hardcode passwords, API keys, connection strings or secrets.
- Never commit `.env` files or production credentials.
- Do not expose sensitive configuration in API responses or logs.
- Validate and authorize access to financial data.
- When authentication is introduced, enforce user-level data isolation on the Backend.
- Do not trust client-provided user IDs as proof of ownership.
- Avoid logging sensitive financial or notification information.
- Do not add external services or send user data to third parties without approval.

### Files & Areas Requiring Caution

Do not modify these without understanding the consequences:

- Existing EF Core migrations.
- Database configuration and connection settings.
- Authentication and authorization configuration.
- Production environment configuration.
- Generated files and build outputs.
- Dependency lockfiles or package versions without an intentional reason.

Never run destructive database operations against production.

### Scope Control

Do not introduce the following without explicit approval:

- Cloud synchronization.
- New authentication providers.
- AI services or LLM integrations.
- Receipt OCR services.
- Third-party banking integrations.
- Unnecessary architectural frameworks.
- Breaking changes to shared Android data models.

---

## 7. Verification Before Completion

Before reporting a task as complete, verify the relevant changes.

### Backend Verification

- [ ] Project builds successfully.
- [ ] Relevant unit tests pass.
- [ ] Relevant integration tests pass.
- [ ] API request and response contracts are correct.
- [ ] Database relationships and constraints are correct.
- [ ] EF Core migrations are valid when schema changes are made.
- [ ] No secrets or sensitive data are exposed.

### Financial Logic Verification

For changes involving financial data, test relevant cases:

- [ ] Amount must be greater than zero.
- [ ] Invalid account references are rejected.
- [ ] Invalid category types are rejected.
- [ ] Transfer cannot use the same source and destination account.
- [ ] Transfer does not affect income or expense reports.
- [ ] Editing a transaction correctly reverses its previous impact.
- [ ] Deleting a transaction correctly reverses its financial impact.
- [ ] TransactionItems remain consistent with their parent transaction.
- [ ] Budget usage includes eligible expenses only.
- [ ] Multi-step financial operations are atomic.

### Frontend Compatibility Verification

When changing shared contracts:

- [ ] Compare the changes with `frontend/pocketbuddy-android/ARCHITECTURE.md`.
- [ ] Preserve field names, enum values and timestamp units.
- [ ] Check nullable fields and relationships.
- [ ] Confirm that Android can consume the API response.
- [ ] Document any required Frontend changes.

### Completion Report

When finishing a task, report:

1. What was changed.
2. Which files or components were affected.
3. Important implementation decisions.
4. Tests and commands executed.
5. Test results, including failures.
6. Any remaining issues or required Frontend coordination.

Never claim that a test, build, migration or API call succeeded unless it was actually executed and verified.

---

## 8. Agent Working Principles

- Read existing code and documentation before making changes.
- Understand the current implementation before proposing a new architecture.
- Plan before making non-trivial changes.
- Keep changes focused on the requested task.
- Prefer simple, readable and maintainable code.
- Follow existing project conventions.
- Keep Backend and Android contracts consistent.
- Ask for clarification when a business rule is ambiguous.
- Do not invent product requirements or silently make financial decisions.
- Do not over-engineer simple functionality.
- Preserve existing behavior unless a change is explicitly requested.
- Explain important technical decisions and trade-offs.
- Make incremental changes and verify them before moving on.

**The primary responsibility of the Backend is to provide reliable APIs and enforce correct financial business rules while remaining compatible with the Android application's offline-first architecture.**