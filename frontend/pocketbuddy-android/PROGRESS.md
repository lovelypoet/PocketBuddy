# PROGRESS — PocketBuddy Android Journal & Bug Tracker

> Cập nhật liên tục sau mỗi milestone hoặc mỗi lần phát hiện/sửa bug.
> **Cập nhật gần nhất:** 2026-12-08
> **Nhánh hiện tại:** `feat/android-budgets-reconcile` (tách từ `feat/android-transaction-editor-v2`)

---

## 1. Tóm tắt trạng thái tổng thể

| Phase (theo PM Excel) | Tiến độ hiện tại | Trạng thái |
| :--- | :--- | :---: |
| **Phase 1 — Coding** | Hoàn thiện toàn bộ nhóm màn hình cốt lõi & Smart Experience (`README.md` `UC-01` → `UC-10` + `Reconciliation`): Room v2 đa tiền tệ, Onboarding 5 bước (Codex **9,0/10**), PocketFrog + Splash 60fps + Icon, Ví & Đối soát số dư (Codex **9,1/10**), Ngân sách v2 có vạch mốc tiến độ ngày (Codex **9,0/10**), Thêm giao dịch v2 + Máy tính 5×4 (Codex **8,8/10**), Hộp thư 14 ngân hàng. Còn lại: Nâng cấp UI Quản lý Danh mục (`UC-09`) + Hộp thư (`UC-08`) + Xác nhận Restore (`UC-10`), Dark Mode/Font scale (`C-25`), CI GitHub Actions (`C-04`), Code Review Gate (`C-31→C-37`). | `Đang thực hiện (~94%)` |
| **Phase 2 — Testing & UAT** | Đã có **36/36 unit tests pass** (`QuickAdd: 9`, `BankParser: 8`, `FinanceCalculators: 6`, `Calculator: 5`, `FormatUtils: 4`, `CurrencyConverter: 4`, 0 compiler warnings) + chạy thật trên HONOR VKJ-NX9 + kiểm duyệt visual qua Codex CLI trên Pixel 7 Emulator. Chưa chạy Coverage ≥ 70%, Room integration test, UAT. | `Đang tiến hành (~35%)` |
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
- **Unit Tests & Build:** **36/36 passed**, 0 lỗi, **0 cảnh báo compiler**.

---

## 3. Bug Tracker (Đồng bộ mẫu Sheet `Bug Tracker`)

| Bug # | Ngày phát hiện | Mô tả Bug | Màn hình / Feature | Mức độ | Trạng thái | Cách sửa / Ghi chú |
| :---: | :---: | :--- | :--- | :---: | :---: | :--- |
| **BUG-001** | 2026-12-07 | Thông báo Techcombank (`"Thông báo biến động số dư\n- 65,000 VND"`) bị bỏ qua do `balanceSegmentRegex` dùng `\s*` ăn xuyên qua dấu xuống dòng `\n` sau chữ `"số dư"` ở tiêu đề. | `VietnameseBankNotificationParser` | **Critical** | **Fixed** | Đổi `\s*` thành horizontal whitespace `[ \t]*`; verified bằng unit test 10/10 ngân hàng pass. |
| **BUG-002** | 2026-12-07 | Thanh Bottom Navigation Bar bị ám nền màu tím nhạt mặc định của Material 3 (`surfaceContainer`), lệch tông bảng màu Cream/Sage/Forest. | `PocketBuddyAppUi` | **Minor** | **Fixed** | Ép `containerColor = MaterialTheme.colorScheme.surface`, `tonalElevation = 0.dp` + `HorizontalDivider`; đã kiểm chứng qua screenshot. |
| **BUG-003** | 2026-12-07 | Dòng số ngày (`7..13`) phía dưới các cột `T2..CN` trong biểu đồ Tuần bị cắt nhẹ ở mép dưới do chiều cao khung cố định `148dp`. | `WeeklySpendingBarChart` | **Major** | **Fixed** | Tăng chiều cao khung lên `172dp`; đã chụp ảnh `ov_week_fixed.png` xác nhận hiển thị đủ 100%. |
| **BUG-004** | 2026-12-07 | Máy ảo Android Emulator trên Windows/AMD Radeon báo `UpdateLayeredWindowIndirect failed` và `adb: device offline` sau khi khôi phục snapshot từ lần chạy ẩn `-no-window`. | Môi trường Emulator (`D:\Android\`) | **Major** | **Fixed** | Tắt `showDeviceFrame = no`, bật `hw.gpu.enabled = yes` (`angle_indirect`), xóa snapshot lệch, quy định bắt buộc dùng `-no-snapshot` khi chạy headless QA (đã ghi vào `RULES.md`). |
| **BUG-005** | 2026-12-07 | Chưa có hộp thoại xác nhận trước khi xóa giao dịch trong `TransactionEditorSheet` (chạm nhầm biểu tượng thùng rác sẽ xóa ngay). | `TransactionEditorSheet` | **Minor** | **Fixed** | Đã thêm `AlertDialog` xác nhận xóa rõ ràng trước khi gọi `onDelete`. |

---

## 4. Bước tiếp theo ngay bây giờ (Next Actions)
1. **Commit & Push nhánh `feat/android-budgets-reconcile`** (sau khi người dùng duyệt).
2. **Gói 2 (Chốt đồng bộ 100% UI/UX Phase 1 theo `README.md`):**
   - `UC-09`: Nâng cấp **Quản lý danh mục** (hỗ trợ đủ Thêm · Sửa tên/icon/màu · Xóa trên nền trắng `#FFFFFF`).
   - `UC-08`: Nâng cấp sheet duyệt trong **Hộp thư ngân hàng** (dùng `AccountDropdownSelector`, `TransferWalletPairCard`, `CategoryIconGrid`).
   - `UC-10`: Thêm **Hộp thoại xác nhận trước khi Khôi phục JSON**, mục sửa **Tên hiển thị & Ngày chu kỳ**, và đồng bộ nền trắng sheet Tỷ giá trong `SettingsScreen`.
3. **Final Quality Gate:** Dark Mode + Font scale 150% (`C-25`), GitHub Actions Android CI (`C-04`), và 7 cổng Code Review (`C-31 → C-37`).
