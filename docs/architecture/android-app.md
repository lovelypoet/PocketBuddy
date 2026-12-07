# PocketBuddy Android Architecture (`feat/android-app`)

Ứng dụng Android gốc (Kotlin + Jetpack Compose + Room SQLite) đặt tại `frontend/pocketbuddy-android/` để song hành cùng `frontend/pocketbuddy-web/` trong repo `PocketBuddy`.

## Cấu trúc thư mục (đồng bộ với kiến trúc repo)

```text
frontend/pocketbuddy-android/
  app/src/main/java/com/pocketbuddy/android/
    app/            # PocketBuddyApplication, AppContainer, MainActivity, NavHost, Material 3 Theme (Sage/Mint/Cream/Forest)
    components/     # Shared UI primitives (PocketCard, DonutSpendingChart, MonthSelectorBar, TransactionRow, IconRegistry)
    domain/
      model/        # Entities & UI models (Account, Category, Transaction, TransactionItem, Budget, PendingNotification, KeywordRule)
      parser/       # VietnameseQuickAddParser (offline NLP) & VietnameseBankNotificationParser (10 ngân hàng/ví VN)
    repository/     # Room PocketBuddyDatabase, DAOs, SeedData, PocketBuddyRepository, UserPreferencesStore
    services/       # BankNotificationListenerService, BankNotificationProcessor, BackupService (JSON export/import)
    features/       # Feature-owned screens (mirroring frontend/pocketbuddy-web/src/features/)
      dashboard/    # Tổng quan số dư, biểu đồ Donut, thanh nhập nhanh offline
      transactions/ # Lịch sử giao dịch nhóm theo ngày, tìm kiếm/lọc, Editor Sheet (+ tách món hóa đơn TransactionItem)
      budgets/      # Ngân sách theo danh mục & tháng, cảnh báo 80%/100%
      accounts/     # Quản lý ví & liên kết app ngân hàng
      inbox/        # Hộp thư chờ duyệt biến động ngân hàng + Trình giả lập test + Nhật ký Debug
      settings/     # Dark/Light mode, quyền Notification Listener, quản lý danh mục, sao lưu/khôi phục JSON
```

## Lệnh build & test

Yêu cầu: JDK 17 + Android SDK (`platforms;android-35`, `build-tools;35.0.0`).

```powershell
Set-Location frontend\pocketbuddy-android
.\gradlew.bat testDebugUnitTest
.\gradlew.bat assembleDebug
```

File APK debug được xuất tại:
`frontend\pocketbuddy-android\app\build\outputs\apk\debug\app-debug.apk`

## Lưu ý khi cài APK & bật bắt thông báo ngân hàng trên Android 13+

Khi cài đặt trực tiếp file `.apk` (không qua Google Play), Android 13+ bật chế độ **Cài đặt bị hạn chế (Restricted settings)** với quyền `Notification Access`:
1. Vào **Cài đặt điện thoại → Ứng dụng → PocketBuddy**.
2. Bấm dấu **3 chấm (`⋮`) góc trên bên phải → Cho phép cài đặt bị hạn chế**.
3. Quay lại app PocketBuddy → tab **Hộp thư → Cấp quyền ngay** và bật quyền cho PocketBuddy.
