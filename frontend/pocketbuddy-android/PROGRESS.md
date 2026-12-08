# PROGRESS — PocketBuddy Android Journal & Bug Tracker

> Cập nhật liên tục sau mỗi milestone hoặc mỗi lần phát hiện/sửa bug.
> **Cập nhật gần nhất:** 2026-12-08
> **Nhánh hiện tại:** `feat/android-auth-api` (tách từ `origin/main` sau khi merge PR #5 & PR #6)

---

## 1. Tóm tắt trạng thái tổng thể

| Phase (theo PM Excel) | Tiến độ hiện tại | Trạng thái |
| :--- | :--- | :---: |
| **Phase 1 — Coding** | Hoàn thiện **100% toàn bộ màn hình & Use Cases (`UC-01` → `UC-10` + `Reconciliation`)** trên `README.md` (`origin/main`) đồng bộ Design System v2 (`#1F4E3D/#E4F2EB/#F5F8F6/#FFFFFF`): Onboarding 5 bước (9,0/10), Ví & Đối soát số dư (9,1/10), Ngân sách v2 tiến độ ngày (9,0/10), Thêm giao dịch v2 + Máy tính 5×4 (8,8/10), Hộp thư Ngân hàng v2, Quản lý & Tùy chỉnh Danh mục v2 (15 icon + 12 màu), Cài đặt Hồ sơ + Tỷ giá + Xác nhận Khôi phục JSON. Đã xác nhận **12/12 Full Phase-1 E2E PASS** (bắt & vá nóng `BUG-006`). | `Hoàn tất màn hình (~98%)` |
| **Phase 2 — Testing & UAT** | Đã có **36/36 unit tests pass** (0 warnings) + **12/12 Full E2E Flow PASS** trên Android 15 Emulator + chạy thật trên HONOR VKJ-NX9 + kiểm duyệt visual toàn app qua Codex CLI. | `Đang tiến hành (~50%)` |
| **Phase 3 — Launch** | Chờ hoàn tất Phase 1 & 2. | `Chưa bắt đầu (0%)` |

---

## 2. Nhật ký hoàn thành (Milestones)

### 2026-12-07 — Milestone 1: Khởi tạo kiến trúc & MVP v1 (`feat/android-app` · commit `840e6a5`)
- Clone repo `lovelypoet/PocketBuddy` về `D:\B3-ICT\Self project\PocketBuddy`, tách nhánh `feat/android-app`, cấu hình Git đa tài khoản (`phambao0508` riêng repo này, giữ nguyên `asc-phambao0508`).
- Cài đặt JDK 17 + Android SDK 35 + Emulator `PocketBuddy_Pixel` toàn bộ trên ổ D (`D:\Android\`).
- Xây dựng hoàn chỉnh tầng Room SQLite (8 bảng + Seed 5 ví & 15 danh mục VN), `VietnameseQuickAddParser`, `VietnameseBankNotificationParser` (10 ngân hàng/ví VN), `BankNotificationListenerService`, `BackupService` (JSON SAF).
- Cài đặt thành công & chạy thực tế trên điện thoại thật **HONOR VKJ-NX9 (Android 17)** không crash.
- Tạo bộ tài liệu `docs/architecture/android-app.md` và `docs/product/user-stories-and-flows.md` (5 sơ đồ Mermaid + 21 User Stories).
- Đã push nhánh `feat/android-app` lên `origin`.

### 2026-12-07 — Milestone 2: Tách màn Hôm nay (Home) & Tổng quan (Overall) (`feat/android-overall-screen` · chưa commit)
- Tách kiến trúc điều hướng chuẩn 5 tab: **`Hôm nay · Tổng quan · Giao dịch · Ngân sách · Ví`**, đưa **Hộp thư ngân hàng** lên nút **Chuông có badge đỏ** góc trên TopAppBar.
- **Màn `Hôm nay` (`HomeScreen.kt`):** Trạng thái thu/chi hôm nay, tổng số dư ví, **thanh hạn mức chi tiêu mục tiêu/ngày** (tính từ ngân sách tháng chia số ngày còn lại), thanh nhập nhanh tối giản 1 dòng (không chip từ gợi ý), danh sách giao dịch hôm nay truy vấn trực tiếp từ SQLite.
- **Màn `Tổng quan` (`OverallScreen.kt`):** Chuyển nhanh `[ Theo tuần | Theo tháng ]`, thẻ Dòng tiền ròng, **Lịch dòng tiền 7 cột (`T2–CN`)** (bấm vào từng ngày query SQLite ra chi tiết ngày + nút `+ Thêm` đúng ngày), **Biểu đồ cột 7 ngày Tuần**, **Biểu đồ Donut** chạm lọc thẳng sang Tab Giao dịch.
- **Unit Tests:** **18/18 passed** (`FormatUtilsTest: 4`, `VietnameseBankNotificationParserTest: 6`, `VietnameseQuickAddParserTest: 8`), 0 lỗi, 0 warning deprecation.
- **Visual QA:** Chụp và đối chiếu trực tiếp ảnh thực tế trên `PocketBuddy_Pixel` cho cả `Hôm nay` và `Tổng quan` (Tháng / Calendar / Tuần 7 cột).
- **Hệ thống ghi nhớ & PM Tracking:** Tạo đủ 6 file (`PRD.md`, `ARCHITECTURE.md`, `DESIGN.md`, `RULES.md`, `TASKS.md`, `PROGRESS.md`) đối chiếu 1-1 với `PM - WEBSITE TẠO MỌI TEMPLATE.xlsx`.

### 2026-12-07 — Milestone 3: Đa tiền tệ, Onboarding 3 bước & Nâng cấp UI Ví qua vòng chấm Codex CLI Judge (`feat/android-overall-screen` · chưa commit)
- **Đa tiền tệ Room DB v2 (`MIGRATION_1_2`):** Hỗ trợ `VND`, `EUR`, `USD`, `GBP`, `JPY` với tỷ giá offline tùy chỉnh, chuyển khoản chéo tiền tệ, seed sạch chỉ 1 ví `Tiền mặt` mặc định, bổ sung mẫu parser `SHB`, `BNP Paribas`, `Revolut`, `Wise` (tổng 14 nguồn).
- **Onboarding Wizard 3 bước (`OnboardingScreen.kt`):** Chọn tiền tệ chính → Tự tạo các ví đa tiền tệ → Tùy chọn bật đọc thông báo minh bạch (mặc định tắt).
- **5 Nâng cấp UI/UX nhóm màn `Ví & Tài khoản`, `Thêm ví mới` và `Onboarding` + Vòng lặp Builder (Antigravity) ↔ Judge (Codex CLI `codex exec -s read-only -i ...`):**
  - *Vòng 1 (Codex chấm **8,7/10**):* Chuyển Loại ví sang lưới `WalletTypeGrid2x2` có icon & dấu tích; chuyển Tiền tệ sang `CurrencyDropdownField`; tăng cỡ chữ số dư (`32sp` Tổng tài sản, `24sp` ô nhập, `18sp` từng ví); đồng nhất hệ xanh (`#1F4E3D / #E4F2EB / #F5F8F6 / #FFFFFF`); ẩn/lọc tùy chọn đọc thông báo theo từng loại ví.
  - *Vòng 2 (Codex chấm **9,1/10 — Đủ tiêu chuẩn ship production**):* Cố định Sticky Header & Sticky CTA Footer khi cuộn + Sticky `Bước 2/3` Onboarding; tách công tắc `Switch` Bật/Tắt riêng với lưới pill ngân hàng gọn; thêm nhãn `"Theo tiền tệ:"` và ẩn nhóm tiền `0`; thêm nhãn `"Để trống = 0"` cho ô Số dư ban đầu; đổi Snackbar sang màu xanh Forest thương hiệu và tăng tương phản nút disabled + viền nút trong Onboarding.
- **Unit Tests & Build:** **22/22 passed**, 0 lỗi, **0 cảnh báo compiler** (đã dọn sạch 3 warning tại `TransactionEditorSheet.kt`). Đã commit (`7fa0f0d`) & push lên `origin/feat/android-overall-screen`.

### 2026-12-08 — Milestone 4: Linh vật PocketFrog (Duolingo Style), Animated Splash 60fps, App Icon mới & Vá Parser BNP Paribas (`feat/android-pocketfrog-splash`)
- **Linh vật `PocketFrogMascot` (`components/PocketFrogMascot.kt`):** Thiết kế & kiểm duyệt 2 vòng cùng Codex Art Director (đạt **8,8/10 → V2 polish**), vẽ thuần Jetpack Compose `Canvas` với 4 biểu cảm (`WELCOME`, `HAPPY`, `DETECTIVE`, `BROKE`) + chiếc túi xanh Forest đựng đồng xu `$`.
- **Animated Splash Screen (`PocketBuddySplashOverlay.kt`) & Zero-Flash Android 12+ (`values-v31/themes.xml`):** Nền `#1F4E3D` liền mạch ngay từ frame 0 → hoạt cảnh 60fps (~1,35s, chạm bỏ qua ngay): ếch nhún người → bật nhảy tung đồng xu `$` xoay 3D → đáp đất vẫy tay chào.
- **App Icon Android mới (`ic_launcher_background.xml` + `ic_launcher_foreground.xml`):** Thay icon ví cũ bằng PocketFrog cận mặt nguyên khối trên nền Forest `#1F4E3D`.
- **Tích hợp 5 điểm chạm gọn nhẹ & Nâng cấp Onboarding MVP 5 bước:**
  - Nâng cấp `OnboardingScreen.kt` thành **5 bước tinh gọn** (*1. Welcome · 2. Mục tiêu tài chính · 3. Hồ sơ & Tiền tệ + Ngày chu kỳ · 4. Tạo các ví của bạn · 5. Sẵn sàng + công tắc đọc thông báo tùy chọn + CTA `+ Ghi giao dịch đầu tiên`*) với PocketFrog đổi biểu cảm xuyên suốt (`WELCOME → DETECTIVE → WELCOME → WELCOME → HAPPY`).
  - Lưu thật `userName`, `financialGoals`, `cycleStartDay` vào `UserPreferencesStore` để màn `Hôm nay` chào cá nhân hóa (`"Chào [Tên]!"`) và đổi lời nhắc theo mục tiêu đã chọn.
  - Gắn PocketFrog vào Empty States (`Hôm nay`, `Ngân sách`, `Hộp thư ngân hàng`) và thẻ tổng quan `Ngân sách` (`HAPPY` <80%, `WELCOME` 80–100%, `BROKE` >100%).
- **Vá Parser thông báo thật BNP Paribas (`VietnameseBankNotificationParser.kt`):** Hỗ trợ chính xác mẫu thật `Mes Comptes` (`"Vous avez reçu un virement instantané de 2.00 € de la part de M. GIA PHAM..."` → `INCOME`, `€2,00`, `"M. GIA PHAM"`), số tiền Pháp có khoảng trắng ngăn cách (`1 250,50 €`), và chặn cảnh báo bảo mật `Clé Digitale` / `valider votre opération`.
- **Unit Tests & Build:** **24/24 passed** (`VietnameseBankNotificationParserTest` tăng từ 6 → 8 tests), 0 lỗi, 0 cảnh báo. Đã commit (`94b83be`) & push lên `origin/feat/android-pocketfrog-splash`.

### 2026-12-08 — Milestone 5: Nâng cấp Màn Thêm Giao dịch v2 + Bàn phím Máy tính Tài chính 5×4 + Lịch sử Giao dịch (`feat/android-transaction-editor-v2`)
- **Động cơ máy tính tài chính (`domain/FinancialCalculatorEvaluator.kt` + 5 unit tests):** Hỗ trợ `+ − × ÷` đúng thứ tự ưu tiên, phím nhanh `000` (VND/JPY) và dấu phẩy `,` (EUR/USD/GBP), xử lý an toàn lỗi chia `0`, làm tròn minor-unit chuẩn xác.
- **Bộ Component mới (`components/TransactionFormComponents.kt`):**
  - `FinancialCalculatorKeypad`: Bố cục 5×4 công thái học (tách riêng dải `+10k/+50k/+100k/+500k`, mọi phím số/toán tử cao `48dp`, phím `=`/`Xong` cao 2 hàng góc dưới phải).
  - `AccountDropdownSelector`: Dropdown chọn ví kèm badge tiền tệ, tự ẩn dòng phụ khi tên ví trùng loại (`Tiền mặt`).
  - `TransferWalletPairCard`: Nhóm gọn `Từ ví` → nút **`⇅ Đảo chiều`** → `Đến ví`.
  - `CategoryIconGrid`: Lưới **3 cột** co giãn chiều cao (`heightIn(min = 72.dp)`), hiện đầy đủ 100% tên danh mục tiếng Việt không cắt chữ + dấu tích `CheckCircle`.
- **Nâng cấp `TransactionEditorSheet.kt`:** Sticky Header gọn (đưa đóng lên góc trên phải, giải phóng ~64dp không gian form), Sticky Footer 1 nút hành động chính, tích hợp **Material 3 `DatePickerDialog`**, và thẻ **Số tiền nhận chéo tiền tệ** tách bạch rõ chế độ **`Ước tính`** (kèm tỷ giá tham khảo `1 EUR ≈ 27.500đ`) vs **`Đã nhập thủ công`**.
- **Nâng cấp `TransactionsScreen.kt` & `TransactionRow`:** Thanh tìm kiếm nền trắng, bộ lọc pill gọn, thẻ trống **PocketFrog Detective** (ẩn FAB trùng lặp khi trống), tiêu đề ngày ghi rõ nhãn `Chi/Thu` + đơn vị tiền tệ, dòng chuyển ví chéo tiền tệ căn thẳng cột phải (`500.000đ` / `→ €18,18`) không cắt tên ví.
- **Kiểm duyệt độc lập Codex CLI Judge (3 vòng trên Android 15 Emulator):** **8,4/10 → 8,7/10 → 8,8/10** (riêng màn Trống đạt **9,0/10** và Chuyển ví là màn mạnh nhất bộ).
- **Unit Tests & Build:** **30/30 passed** (`QuickAdd: 9`, `BankParser: 8`, `Calculator: 5`, `FormatUtils: 4`, `CurrencyConverter: 4`), 0 lỗi, **0 cảnh báo compiler**. Đã commit (`f11ea3e`) & push lên `origin/feat/android-transaction-editor-v2`.

### 2026-12-08 — Milestone 6: Đối soát số dư ví (`US-18`) & Nâng cấp Ngân sách v2 có Tiến độ thời gian (`feat/android-budgets-reconcile`)
- **Động cơ tính toán (`domain/FinanceCalculators.kt` + 6 unit tests):** `WalletReconciliationCalculator` (tính chênh lệch dương/âm & hỗ trợ dư nợ thẻ tín dụng) và `BudgetPacingCalculator` (tính tiến độ chi so với tỷ lệ ngày đã trôi qua trong tháng, phân loại `ON_TRACK`/`FAST_PACE`/`OVER_BUDGET` và mức chi mỗi ngày còn lại).
- **Tính năng Đối soát số dư ví (`features/accounts/ReconcileWalletSheet.kt` + `PocketBuddyRepository.reconcileAccountBalance`):**
  - Thêm nút **`Đối soát`** cân đối (`44dp`) ngay bên cạnh **`+ Thêm ví`** trên thẻ Tổng tài sản của `AccountsScreen` (và lối tắt nhanh trong sheet Sửa ví).
  - Giao dịch atomic Room SQLite với 2 lựa chọn kế toán minh bạch: **Tạo giao dịch điều chỉnh** (ghi Thu/Chi vào mục *Chi tiêu khác / Thu nhập khác*) hoặc **Cập nhật số dư ban đầu** (không tính vào Thu/Chi tháng này), kèm dòng tóm tắt hậu quả và nút CTA theo ngữ cảnh (`Điều chỉnh về 1.350.000đ`).
- **Tự động tách dấu chấm hàng nghìn khi nhập tiền (`ThousandGroupedVisualTransformation` trong `LargeBalanceInputField`):** Hiển thị ngay `1.350.000` / `2.000.000` an toàn con trỏ trên toàn bộ màn Ví, Đối soát và Ngân sách.
- **Nâng cấp Màn Ngân sách (`BudgetsScreen.kt` v2):**
  - Thẻ Hero Sage `Còn lại trong ngân sách` gắn PocketFrog theo trạng thái + thanh **`BudgetPacingBar`** có vạch mốc ngày hiện tại (`Đã dùng 45% · qua 26% tháng`) + mức có thể chi mỗi ngày (`Có thể chi ~68.750đ/ngày`).
  - Sửa làm tròn phần trăm `BudgetProgress.percentInt` sang `roundToInt()` (`22,5% → 23%`); bỏ nút thùng rác dễ bấm nhầm trên thẻ danh mục và đưa vào `BudgetEditorSheet` kèm `AlertDialog` xác nhận.
  - Sheet `Tạo ngân sách danh mục` v2 nền trắng `#FFFFFF` dùng `LargeBalanceInputField`, preset nhanh (`500k/1tr/2tr/5tr`), lưới danh mục 3 cột và nút lưu theo tên danh mục.
- **Kiểm duyệt độc lập Codex CLI Judge (2 vòng trên Android 15 Emulator):** **8,8/10 → 9,0/10** (`Ví + Đối soát: 9,1/10`, `Ngân sách trống: 9,1/10`, `Ngân sách tiến độ: 9,0/10`).
- **Unit Tests & Build:** **36/36 passed**, 0 lỗi, **0 cảnh báo compiler**. Đã commit (`bb9178e`) & push lên `origin/feat/android-budgets-reconcile`.

### 2026-12-08 — Milestone 7: Hoàn thiện 100% Màn hình Phase 1 (Gói 2) + Full E2E 12 kịch bản & Vá `BUG-006` (`feat/android-phase1-screens`)
- **Quản lý & Tùy chỉnh Danh mục v2 (`features/settings/CategoryManagerSheet.kt`, `UC-09`):** Hỗ trợ đầy đủ Thêm · Sửa tên/biểu tượng/màu (15 biểu tượng không trùng lặp gồm Thú cưng, Thể thao, Du lịch, Tiết kiệm + 12 màu chọn) · Xóa danh mục tự tạo có xác nhận; ưu tiên hiện danh mục tự tạo ngay đầu danh sách.
- **Cài đặt v2 (`features/settings/SettingsScreen.kt` + `BackupService.inspectJson`, `UC-10`):** Thêm chỉnh sửa **Hồ sơ & Chu kỳ tháng** (`ProfileEditorSheet`), nâng cấp sheet **Tỷ giá offline** nền trắng `#FFFFFF` (`1 EUR → VND` tự tách hàng nghìn), tăng tương phản `Switch` Tắt, và bổ sung **Hộp thoại xem trước & xác nhận trước khi Khôi phục JSON**.
- **Hộp thư Ngân hàng v2 (`features/inbox/BankInboxScreen.kt`, `UC-08`):** Nâng cấp thẻ chờ duyệt & sheet Giả lập lên nền trắng `#FFFFFF`, dùng `AccountDropdownSelector`, `TransferWalletPairCard`, `CategoryIconGrid`, làm rõ `"Nhận lúc ..."` và nhắc kiểm tra ví nếu ngân hàng chưa gắn tự động.
- **Full Phase-1 E2E Test (12 kịch bản `E2E-01 → E2E-12` trên Android 15 Emulator):**
  - Bắt & vá nóng **`BUG-006` (Critical)**: `foreignAmountRegex` dùng `\b?` bị Android ART ICU từ chối (`PatternSyntaxException`) khi phân tích thông báo ngân hàng trên thiết bị Android thật — đã đổi sang `(?![A-Za-z])` và kiểm tra sạch toàn bộ codebase.
  - Xác nhận **12/12 kịch bản E2E PASS · 0 crash · 0 logcat errors** xuyên suốt `Onboarding → Đa ví VND/EUR → Đối soát ví → Máy tính 5×4 → Thu nhập → Chuyển ví đa tiền tệ → Lọc giao dịch → Ngân sách tiến độ → Tổng quan Tuần/Tháng → Hộp thư ngân hàng (chặn OTP + duyệt giao dịch) → Tạo danh mục mới → Chỉnh Hồ sơ & Tỷ giá & Backup`.
- **Codex CLI UI/UX Judge:** Chấm Gói 2 đạt **8,6/10** (Cài đặt **8,9/10**) và đã áp dụng trọn bộ 3 nhóm tinh chỉnh ngay trong bản build cuối. Đã commit (`5afc433`) & push lên `origin/feat/android-phase1-screens`.

### 2026-12-08 — Milestone 8: Song ngữ hoàn chỉnh Tiếng Việt / English (Bilingual VI/EN, `feat/android-bilingual-en-vi`)
- **Kiến trúc song ngữ tức thì 0ms (`domain/AppLanguage.kt`, `app/i18n/AppI18n.kt`, `UserPreferencesStore.kt`, `MainActivity.kt`):**
  - Lưu `app_language` (`vi` / `en`) trong DataStore và cấp phát qua `CompositionLocalProvider(LocalAppLanguage)` bọc toàn bộ `PocketBuddyAppUi` lẫn `PocketBuddySplashOverlay` — chuyển ngôn ngữ tức thì không nháy/không recreate Activity.
  - `LocalizedNames` dịch khứ hồi toàn bộ 15 danh mục mặc định, ví `Tiền mặt` ↔ `Cash`, `AccountType`, `ThemeMode`, tên tiền tệ, đồng thời bảo toàn 100% tên ví/danh mục do người dùng tự đặt.
  - `FormatUtils` & `CurrencyConverter` hỗ trợ định dạng ngày (`Today · 08/12/2026`), tháng (`Dec 2026`), thứ (`Mon–Sun`), và đơn vị rút gọn (`4.0M`/`1.5B` trong EN vs `4.0tr`/`1.5 tỷ` trong VI).
- **Chọn ngôn ngữ ngay Bước 1 Onboarding & trong Cài đặt:**
  - `OnboardingScreen` gắn thanh chuyển nhanh **`🌐 Language [ Tiếng Việt | English ]`** ngay đầu Bước 1, bản địa hóa đủ cả 5 bước và tên ví khởi tạo.
  - `SettingsScreen` bổ sung thẻ **`Ngôn ngữ / Language`** ngay dưới Hồ sơ cá nhân, cho phép đổi qua lại tức thì bất cứ lúc nào.
- **Bản địa hóa 100% màn hình, sheet, hộp thoại, Snackbar & Quick-Add tiếng Anh:**
  - Bao phủ trọn vẹn 5 tab (`Today · Overview · Activity · Budgets · Wallets`), Splash, Onboarding 5 bước, Home, Overview Calendar & Bar Chart, Activity + Search (khớp cả tên danh mục/ví tiếng Anh), Transaction Editor + Máy tính 5×4 (`Done`), Budgets + Pacing Hero, Wallets + Reconciliation (`Actual balance is ... higher/lower`), Bank Inbox + Simulator, Settings + Category Manager, và toàn bộ Snackbar/Log thông báo.
  - `VietnameseQuickAddParser` mở rộng đầy đủ từ khóa tiếng Anh (`coffee`, `lunch`, `dinner`, `uber`, `salary`, `bonus`, `refund`, `transfer to`, `yesterday`, `today`...).
- **Kiểm thử & Kiểm duyệt độc lập:**
  - **42/42 JVM unit tests passed** (thêm `AppLanguageTest` 5 tests + English Quick-Add test), **0 lỗi, 0 cảnh báo compiler**.
  - **Full Bilingual E2E (`scratch/e2e_bilingual_en.py` trên Android 15 Emulator): 9/9 PASS · 0 crash · 0 fatal logcat errors** (chọn `English` ngay Bước 1 Onboarding → xuyên suốt 5 bước + đa ví VND/EUR → Quick-Add `"coffee 4.5 eur"` → Máy tính 5×4 → Overview → Budgets → Reconcile → đổi trực tiếp `EN → VI` trong Settings kiểm tra 0ms switch).
  - **Codex CLI UI/UX Judge (2 vòng trên 7 ảnh màn hình tiếng Anh): 8,6/10 → 9,0/10** (`Onboarding: 9,3`, `Overview: 9,2`, `Budgets: 9,2`, `Editor: 9,1`, `Reconcile: 9,0`, `Settings: 9,0`, 0% lọt chữ tiếng Việt) + xử lý nốt hậu tố `4.0M` thay `4.0tr` cho bản cuối! Đã commit (`c8d05f4`) & push lên `origin/feat/android-bilingual-en-vi`.

### 2026-12-08 — Milestone 9: Thiết kế màn Đăng nhập & Đăng ký (`feat/android-auth-screens` — UI-Only / Sẵn sàng nối Backend)
- **Màn hình `AuthScreen.kt` (`features/auth/AuthScreen.kt`):**
  - Giao diện trọn gói **Đăng nhập (`Login`) & Đăng ký (`Sign Up`)** song ngữ `VI`/`EN` tức thì (gắn chip `VI | EN` ngay thanh trên), dùng linh vật `PocketFrogMascot` (`WELCOME` / `HAPPY`) hòa hợp hệ màu Forest–Sage–Cream của PocketBuddy.
  - **Đăng nhập bằng SĐT & Email:** Bộ chọn mã vùng quốc gia (`VN +84`, `FR +33`, `US +1`, `GB +44`, `JP +81`), chuyển đổi 2 chiều rõ ràng giữa **Mật khẩu** và **Mã OTP SMS** (mở `PhoneOtpVerificationSheet` 6 ô nhập số chuẩn quốc tế `+84 912 ••• 678`), kèm `ForgotPasswordSheet`.
  - **Đăng ký (`Sign Up`):** Họ và tên, Số điện thoại, Email (tùy chọn), Mật khẩu có **thanh đo độ mạnh 3 mức**, Xác nhận mật khẩu kiểm tra khớp trực tiếp và hộp kiểm Điều khoản.
  - **Nút mạng xã hội màu thương hiệu chuẩn:** **Facebook xanh dương (`#166FE5`)** với biểu tượng `f` vector tự vẽ và **Gmail đỏ (`#D93025`)** với biểu tượng `M` vector tự vẽ — đặt gọn dưới vạch ngăn cách `hoặc tiếp tục với`.
  - **Hợp đồng Callback sạch cho đội Backend:** `PhoneLoginPayload`, `EmailLoginPayload`, `SignUpPayload`, `SocialAuthProvider`, `onVerifyOtp`, `onRequestPasswordReset` sẵn sàng nối thẳng vào `PocketBuddy.Api` (.NET 10) mà không cần sửa lại UI.
- **Lối vào tự nhiên & Kiểm thử:** Gắn nút mở trực tiếp từ **Onboarding Bước 1** (`Đã có tài khoản? Đăng nhập / Đăng ký`) và thẻ **`Tài khoản & Đồng bộ đám mây`** ngay đầu **Cài đặt**; xác nhận **8/8 kịch bản UI Auth PASS**, **42/42 unit tests PASS**, **0 cảnh báo compiler** và qua kiểm duyệt **Codex CLI UI/UX Judge (2 vòng: 8,9/10 → 9,2/10 — Login VI 9,3 · OTP 9,3 · Sign Up 9,2–9,3 · Settings Entry 9,2)**! Đã commit (`e75b4a8`) & push lên `origin/feat/android-auth-screens`.

### 2026-12-08 — Milestone 10: Trí tuệ tài chính 100% On-Device — Chặng A (ML/Insights/Voice) + Chặng B (Unbundled ML Kit OCR) (`feat/android-smart-ondevice`)
- **Kiến trúc $0 chi phí LLM · 0 đụng Backend · 0 quyền nhạy cảm mới:**
  - **Chặng A (Pure Kotlin + Android OS, 0 KB thư viện ngoài):**
    - `domain/SmartCategorizer.kt`: Bộ phân loại **Multinomial Naive Bayes tự học cục bộ** (unigram + bigram, làm mượt Laplace, ngưỡng margin tự tin `0.28`) học trực tiếp từ lịch sử Room của người dùng (`< 2ms`), nối vào Priority 3 của `VietnameseQuickAddParser`; kèm `SpokenAmountNormalizer` chuẩn hóa lời nói số tiền VI/EN (`"phở bò năm mươi lăm nghìn"` → `55k`, `"một triệu rưỡi"` → `1.5tr`, `"coffee four point five euros"` → `4.5 eur`).
    - `domain/FinanceInsightsEngine.kt` + `features/dashboard/SmartInsightsCard.kt`: Động cơ phân tích & dự báo chi cuối tháng (tuyến tính minh bạch khi dữ liệu còn thưa, tách trọng số ngày thường/cuối tuần khi đủ dữ liệu, làm tròn VND về `1.000đ`, làm tròn `ceil` ngày chạm hạn mức), phát hiện tăng đột biến danh mục (`>= +35%`), cảnh báo trùng giao dịch 15 phút (chạm mở thẳng tab `Giao dịch`), Radar hóa đơn định kỳ 21 ngày tới — tuyệt đối loại trừ `TRANSFER`, hiển thị song ngữ `VI`/`EN` trên `OverallScreen`.
    - **Voice Quick-Add (`HomeScreen.kt`):** Nút Micro gọi `RecognizerIntent.ACTION_RECOGNIZE_SPEECH` (tự động `vi-VN` / `en-US`, xử lý êm khi máy không cài dịch vụ giọng nói, không cần quyền `RECORD_AUDIO`) và lưu với `TransactionSource.VOICE`.
  - **Chặng B (Unbundled Google Play Services ML Kit OCR, không phình APK):**
    - Thêm `play-services-mlkit-text-recognition:19.0.1` + `play-services-mlkit-document-scanner:16.0.0-beta1` + `kotlinx-coroutines-play-services:1.9.0` (Debug APK chỉ tăng từ `18.21 MB` → `19.92 MB`, Release R8 ước tính chỉ `~0.6 MB`).
    - `domain/parser/ReceiptOcrParser.kt` & `services/ReceiptOcrService.kt`: Nhóm dòng văn bản theo tọa độ 2D (`centerY`), ưu tiên dự đoán danh mục theo tên cửa hàng trước khi fallback sang danh sách món, tự lọc `VAT/TVA/tiền khách đưa/tiền thừa`, hỗ trợ đa tiền tệ `VND/EUR/USD/GBP/JPY`.
    - `features/transactions/ReceiptScannerSheet.kt`: Hỗ trợ Chụp hóa đơn tự căn chỉnh (`GmsDocumentScanning`), Chọn ảnh (`PickVisualMedia`, 0 quyền bộ nhớ), 2 hóa đơn mẫu 2D (`WinMart+ VND` & `Carrefour EUR` gắn badge `Mẫu thử`), hiển thị minh bạch số tiền quy đổi khi khác tiền tệ ví, và tự điền trực tiếp vào `TransactionEditorSheet` (`TransactionSource.OCR`, thu gọn danh mục để hiện toàn bộ danh sách tách món, đối chiếu tổng món + nút `Hoàn tác` khi xóa món).
- **Kiểm thử & Kiểm duyệt độc lập:**
  - **54/54 JVM unit tests PASS** (+12 test mới: `SmartCategorizerTest`, `FinanceInsightsEngineTest`, `ReceiptOcrParserTest`), **0 lỗi, 0 cảnh báo compiler**.
  - **Android 15 Emulator E2E (`scratch/e2e_smart_ondevice.py`): 12/12 PASS · 0 crash · 0% lọt chữ Việt ở bản EN** (Voice/Scan bar → WinMart+ VND OCR → Editor prefill & save → Carrefour EUR cross-currency preview → Spoken VI normalization + Duplicate Guard → SmartInsightsCard song ngữ VI & EN).
  - **Codex CLI UI/UX Judge (2 vòng trên ảnh chụp thật): 7,2/10 → 8,7/10** (Home Quick-Add `9,0`, WinMart Scanner `9,1`, Editor `8,9`, Carrefour EN `8,8`) + chốt luôn 4 tinh chỉnh toán học/ngôn ngữ cuối (fix trọng số cuối tuần khi dữ liệu thưa `295k/8d → ~1.143.000đ`, `ceil` ngày chạm mức `ngày 11`, đồng bộ tên tab `Giao dịch`, bỏ chữ `OCR` thừa).
  - Sửa luôn phép làm tròn tỷ lệ `DonutSpendingChart` để tổng luôn đạt đúng `100%` (khắc phục trường hợp `62% + 37% = 99%`). Đã merge PR #5 vào `main`.

### 2026-12-08 — Milestone 11: Nối xác thực thật JWT/Refresh Token với Render Backend (`feat/android-auth-api`)
- **Kết nối `PocketBuddy.Api` live tại `https://pocketbuddy-api.onrender.com` (`BuildConfig.API_BASE_URL`):**
  - `services/AuthApiService.kt`: Bộ gọi API `/api/auth` thuần `HttpURLConnection + Gson` (0 KB thư viện ngoài, timeout `25s` chịu được cold-start Render free tier), hỗ trợ đủ `register`, `login`, `refresh` (token rotation), `logout`, `me`, và sẵn sàng `google` (`idToken`) / `facebook` (`accessToken`); bóc lỗi `ProblemDetails` + bản địa hóa lỗi `400/401/409/423` song ngữ `VI`/`EN`.
  - `repository/UserPreferencesStore.kt` & `app/PocketBuddyViewModel.kt`: Lưu phiên `AuthSession` trong `DataStore`, tự gia hạn `accessToken` ngầm khi khởi động, đồng bộ hồ sơ `displayName`/`baseCurrency`/`cycleStartDay` từ `/api/auth/me` (tự retry bằng refresh token nếu `401`) và thu hồi token khi Đăng xuất.
  - `features/auth/AuthScreen.kt` & `features/settings/SettingsScreen.kt`: Đặt **Email** làm tab mặc định, yêu cầu Email & khớp chính xác luật mật khẩu ASP.NET Identity (`>= 8` ký tự gồm chữ hoa, chữ thường, chữ số), hiện vòng xoay Loading & lỗi server ngay trong form; hiển thị thẻ **Tài khoản đã kết nối** (`Đồng bộ` · `Đăng xuất` có xác nhận) trong Cài đặt.
- **Kiểm thử & Xác minh live:**
  - **61/61 JVM unit tests PASS** (+4 test mới `AuthApiServiceTest`), **0 cảnh báo compiler**.
  - **Live Render API smoke-test (`https://pocketbuddy-api.onrender.com`):** **5/5 PASS** (`register 201 → me 200 → refresh rotated 200 → login 200 → logout 204`).
  - **Android 15 Emulator Live Auth E2E (`scratch/e2e_auth_api_live.py`):** **7/7 PASS · 0 crash** (`AUTH-01` Email default → `AUTH-02` `POST /api/auth/register` live lên Render & về Home chào đúng tên → `AUTH-03` thẻ Tài khoản đã kết nối trong Cài đặt → `AUTH-04` `GET /api/auth/me` xác thực JWT → `AUTH-05` `POST /api/auth/logout` thu hồi token → `AUTH-06` `POST /api/auth/login` đăng nhập lại → `AUTH-07` logcat sạch) + đã kiểm duyệt trực quan đủ 3 ảnh chụp màn hình.

---

## 3. Bug Tracker (Đồng bộ mẫu Sheet `Bug Tracker`)

| Bug # | Ngày phát hiện | Mô tả Bug | Màn hình / Feature | Mức độ | Trạng thái | Cách sửa / Ghi chú |
| :---: | :---: | :--- | :--- | :---: | :---: | :--- |
| **BUG-001** | 2026-12-07 | Thông báo Techcombank (`"Thông báo biến động số dư\n- 65,000 VND"`) bị bỏ qua do `balanceSegmentRegex` dùng `\s*` ăn xuyên qua dấu xuống dòng `\n` sau chữ `"số dư"` ở tiêu đề. | `VietnameseBankNotificationParser` | **Critical** | **Fixed** | Đổi `\s*` thành horizontal whitespace `[ \t]*`; verified bằng unit test 10/10 ngân hàng pass. |
| **BUG-002** | 2026-12-07 | Thanh Bottom Navigation Bar bị ám nền màu tím nhạt mặc định của Material 3 (`surfaceContainer`), lệch tông bảng màu Cream/Sage/Forest. | `PocketBuddyAppUi` | **Minor** | **Fixed** | Ép `containerColor = MaterialTheme.colorScheme.surface`, `tonalElevation = 0.dp` + `HorizontalDivider`; đã kiểm chứng qua screenshot. |
| **BUG-003** | 2026-12-07 | Dòng số ngày (`7..13`) phía dưới các cột `T2..CN` trong biểu đồ Tuần bị cắt nhẹ ở mép dưới do chiều cao khung cố định `148dp`. | `WeeklySpendingBarChart` | **Major** | **Fixed** | Tăng chiều cao khung lên `172dp`; đã chụp ảnh `ov_week_fixed.png` xác nhận hiển thị đủ 100%. |
| **BUG-004** | 2026-12-07 | Máy ảo Android Emulator trên Windows/AMD Radeon báo `UpdateLayeredWindowIndirect failed` và `adb: device offline` sau khi khôi phục snapshot từ lần chạy ẩn `-no-window`. | Môi trường Emulator (`D:\Android\`) | **Major** | **Fixed** | Tắt `showDeviceFrame = no`, bật `hw.gpu.enabled = yes` (`angle_indirect`), xóa snapshot lệch, quy định bắt buộc dùng `-no-snapshot` khi chạy headless QA (đã ghi vào `RULES.md`). |
| **BUG-005** | 2026-12-07 | Chưa có hộp thoại xác nhận trước khi xóa giao dịch trong `TransactionEditorSheet` (chạm nhầm biểu tượng thùng rác sẽ xóa ngay). | `TransactionEditorSheet` | **Minor** | **Fixed** | Đã thêm `AlertDialog` xác nhận xóa rõ ràng trước khi gọi `onDelete`. |
| **BUG-006** | 2026-12-08 | `VietnameseBankNotificationParser.foreignAmountRegex` dùng lượng từ `\b?` — chạy pass trên OpenJDK JVM desktop nhưng ném `PatternSyntaxException` trên Android ART ICU khi thông báo ngân hàng đầu tiên đến (phát hiện bởi Full Phase-1 E2E test `E2E-10`). | `VietnameseBankNotificationParser` | **Critical** | **Fixed** | Đổi `\b?` thành negative lookahead `(?![A-Za-z])`, quét sạch toàn bộ codebase không còn `\b[?*+]`, verified qua `E2E-10` PASS trên Android 15 Emulator. |
| **BUG-007** | 2026-12-08 | Trên điện thoại thật Honor `VKJ_NX9` (chiều rộng `361dp`), 2 nhãn Bottom Bar `"Tổng quan"` và `"Ngân sách"` bị ngắt dòng tại dấu cách và `maxLines = 1` cắt mất chữ sau (`"Tổng"`, `"Ngân"`) gây lệch căn giữa. | `PocketBuddyAppUi` | **Major** | **Fixed** | Đặt `fontSize = 11.sp`, `letterSpacing = (-0.2).sp`, `softWrap = false`, `textAlign = TextAlign.Center` cho mọi `NavigationBarItem`. |
| **BUG-008** | 2026-12-08 | `AccountDropdownSelector` gắn cả `.menuAnchor(PrimaryNotEditable)` lẫn `.clickable { expanded = !expanded }` gây đảo trạng thái 2 lần trong cùng 1 chạm (`false → true → false`), không thể mở dropdown chọn ví thanh toán. | `TransactionFormComponents` | **Critical** | **Fixed** | Thay bằng bộ chọn ví mở rộng trực tiếp (`AnimatedVisibility` inline accordion) trong `Surface` — miễn nhiễm hoàn toàn lỗi double-toggle và PopupWindow trong `ModalBottomSheet`. |
| **BUG-009** | 2026-12-08 | Ở Bước 4 Onboarding, nếu người dùng điền form ví rồi bấm thẳng nút `Tiếp tục` (không bấm nút phụ `Thêm vào danh sách ví` trước) thì ví vừa nhập bị bỏ qua; mở lại Onboarding từ Cài đặt cũng không nạp ví cũ. | `OnboardingScreen` & `PocketBuddyRepository` | **Critical** | **Fixed** | Tự động gọi `commitDraftWalletIfFilled()` khi bấm `Tiếp tục` (đổi nhãn thành `Lưu ví & Tiếp tục`), nạp sẵn `existingAccounts` khi mở lại Onboarding và chống chèn trùng ví trong `applyOnboardingWallets`. |

---

## 4. Bước tiếp theo ngay bây giờ (Next Actions)
1. **Commit & Push nhánh `feat/android-auth-api`** (sau khi người dùng xác nhận) để tạo PR merge vào `main`.
2. **Tùy chọn nâng cấp Auth sau này:** Gắn Google Credential Manager (`idToken` → `/api/auth/google`) & Facebook SDK (`accessToken` → `/api/auth/facebook`) khi Backend cấu hình xong Client ID trên Render.
3. **Final Quality Gate & Cài đặt bản thật lên điện thoại Honor** khi người dùng sẵn sàng kiểm thử thực tế.
