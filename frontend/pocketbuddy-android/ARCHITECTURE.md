# ARCHITECTURE — PocketBuddy Android

> Tài liệu mô tả công nghệ, cấu trúc thư mục, sơ đồ cơ sở dữ liệu (ERD) và luồng dữ liệu của ứng dụng Android `frontend/pocketbuddy-android/`, đồng bộ với kiến trúc tổng thể repo `PocketBuddy`.

---

## 1. Tech Stack & Toolchain
- **Ngôn ngữ & Build:** Kotlin `2.1.0`, Gradle `8.11.1` (Kotlin DSL + Version Catalog `gradle/libs.versions.toml`), AGP `8.7.3`, KSP `2.1.0-1.0.29`, JDK 17.
- **Android SDK:** `minSdk = 26` (Android 8.0), `compileSdk = 35`, `targetSdk = 35` (Android 15 Edge-to-Edge).
- **UI:** Jetpack Compose (BOM `2024.12.01`) + Material 3 + Navigation Compose `2.8.5` + Material Icons Extended.
- **Lưu trữ cục bộ (Offline-first):** Room SQLite `2.6.1` (reactive `Flow`), DataStore Preferences `1.1.1` (theme & flags), Gson `2.11.0` (JSON Backup/Restore).
- **Concurrency & State:** Kotlin Coroutines `1.9.0`, `StateFlow` / `SharedFlow`, Manual DI qua `AppContainer` + `PocketBuddyViewModel`.
- **Testing:** JUnit 4 + `kotlinx-coroutines-test` + UI Verification qua `adb` / `uiautomator` trên Android Emulator (`D:\Android\avd\PocketBuddy_Pixel.avd`).

---

## 2. Cấu trúc thư mục (đối xứng với `frontend/pocketbuddy-web/`)

```text
frontend/pocketbuddy-android/
  PRD.md | ARCHITECTURE.md | DESIGN.md | RULES.md | TASKS.md | PROGRESS.md
  app/src/main/java/com/pocketbuddy/android/
    app/                  # PocketBuddyApplication, AppContainer, MainActivity, PocketBuddyViewModel, PocketBuddyAppUi, theme/Theme.kt
    components/           # UI primitives tái sử dụng (PocketCard, CategoryBadge, DonutSpendingChart, TransactionRow, IconRegistry)
    domain/
      FormatUtils.kt      # Định dạng VND, tuần T2-CN, mốc ngày/tháng, chuẩn hóa tiếng Việt không dấu
      model/              # Enums.kt, Entities.kt (Room), Models.kt (UI projections)
      parser/             # VietnameseQuickAddParser.kt, VietnameseBankNotificationParser.kt (100% pure JVM Kotlin)
    repository/
      local/              # PocketBuddyDatabase.kt, Daos.kt, Converters.kt, SeedData.kt
      PocketBuddyRepository.kt
      UserPreferencesStore.kt
    services/             # BankNotificationListenerService.kt, BankNotificationProcessor.kt, BackupService.kt
    features/
      home/               # HomeScreen.kt (Trạng thái hôm nay, mục tiêu ngày, nhập nhanh tối giản)
      overall/            # OverallScreen.kt (Tuần/Tháng, Calendar, Biểu đồ 7 cột, Donut)
      dashboard/          # OverallVisuals.kt (OverallPeriodHeader, MonthlyCashflowCalendar, WeeklySpendingBarChart, SelectedDayTransactionsPanel)
      transactions/       # TransactionsScreen.kt, TransactionEditorSheet.kt
      budgets/            # BudgetsScreen.kt
      accounts/           # AccountsScreen.kt
      inbox/              # BankInboxScreen.kt (Duyệt 1 chạm, Trình giả lập 10 ngân hàng, Nhật ký Debug)
      settings/           # SettingsScreen.kt (Theme, Bank toggles, Category Manager, JSON Backup/Restore)
  app/src/test/java/      # Unit tests JVM thuần (Parsers, FormatUtils, Business logic)
```

---

## 3. Luồng dữ liệu một chiều (Unidirectional Data Flow)

```mermaid
flowchart LR
    UI["Compose Screens (Home / Overall / Tx / Budgets / Accounts / Inbox)"] -->|"User Events"| VM["PocketBuddyViewModel"]
    VM -->|"Suspend Writes / Actions"| Repo["PocketBuddyRepository"]
    Repo -->|"Transactions / Queries"| Room[("Room SQLite: pocketbuddy.db")]
    Room -->|"Reactive Flow"| Repo
    Repo -->|"Combined Domain Models"| VM
    VM -->|"StateFlow"| UI

    OSNoti["Android Bank Notification"] --> Service["BankNotificationListenerService"]
    Service --> Processor["BankNotificationProcessor + Parser"]
    Processor -->|"Dedup + Enqueue"| Repo
```

---

## 4. Database Schema v1 & ERD (Room SQLite)

```mermaid
erDiagram
    ACCOUNTS ||--o{ TRANSACTIONS : "accountId / toAccountId"
    CATEGORIES ||--o{ TRANSACTIONS : "categoryId"
    CATEGORIES ||--o{ BUDGETS : "categoryId"
    CATEGORIES ||--o{ KEYWORD_RULES : "categoryId"
    TRANSACTIONS ||--o{ TRANSACTION_ITEMS : "transactionId (CASCADE)"

    ACCOUNTS {
        long id PK
        string name
        string type "CASH|BANK|E_WALLET|CREDIT_CARD"
        long initialBalance
        string iconKey
        long colorHex
        string linkedPackageName "nullable (e.g. com.VCB)"
        boolean isArchived
        long createdAt
    }

    CATEGORIES {
        long id PK
        string name
        string type "EXPENSE|INCOME"
        string iconKey
        long colorHex
        boolean isDefault
        int sortOrder
    }

    TRANSACTIONS {
        long id PK
        string type "EXPENSE|INCOME|TRANSFER"
        long amount "VND integer > 0"
        long accountId FK
        long toAccountId "nullable FK"
        long categoryId "nullable FK"
        string merchantName "nullable"
        string note "nullable"
        long transactionTimeMillis "INDEXED"
        string source "MANUAL|QUICK_TEXT|NOTIFICATION"
        string rawNotificationText "nullable"
        long createdAt
    }

    TRANSACTION_ITEMS {
        long id PK
        long transactionId FK
        string itemName
        double quantity
        long unitPrice
        long lineTotal
    }

    BUDGETS {
        long id PK
        long categoryId FK
        string yearMonth "YYYY-MM (UNIQUE w/ categoryId)"
        long limitAmount
        long updatedAt
    }

    PENDING_NOTIFICATIONS {
        long id PK
        string packageName
        string bankName
        string title
        string rawText
        string dedupHash "SHA-256 (INDEXED)"
        string parsedType
        long parsedAmount
        string parsedMerchant
        long suggestedCategoryId
        long suggestedAccountId
        long receivedAtMillis
        string status "PENDING|APPROVED|DISMISSED"
    }

    KEYWORD_RULES {
        long id PK
        string keyword "normalized lowercase"
        long categoryId FK
        string type
        int usageCount
    }

    NOTIFICATION_DEBUG_LOGS {
        long id PK
        string packageName
        string title
        string rawText
        string outcome
        long receivedAtMillis
    }
```

### Quy ước sẵn sàng đồng bộ Backend `.NET 10` (Giai đoạn 2)
- `TransactionEntity` và `TransactionItemEntity` ánh xạ trực tiếp tới `PocketBuddy.Domain.Entities.Transaction` và `TransactionItem` (đã chuẩn hóa tên trường `lineTotal` thay cho lỗi chính tả `LinePortal` ở backend).
- Khi nâng cấp lên Room schema v2 để đồng bộ cloud, chỉ cần thêm 3 cột vào các bảng lõi: `syncUuid: String`, `updatedAtMillis: Long`, `isDeleted: Boolean` cùng bảng `sync_queue`.
