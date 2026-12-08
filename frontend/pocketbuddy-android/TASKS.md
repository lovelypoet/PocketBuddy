# TASKS — PocketBuddy Android Execution Plan

> Ánh xạ **1-1 toàn bộ các bước** từ file [PM - WEBSITE TẠO MỌI TEMPLATE.xlsx](../../PM%20-%20WEBSITE%20T%E1%BA%A0O%20M%E1%BB%8CI%20TEMPLATE.xlsx) (`Coding` · `Testing` · `Launch`) sang quy trình chuẩn cho **PocketBuddy Android**.
> **Ký hiệu:** `[x]` Đã hoàn thành · `[/]` Đang thực hiện · `[ ]` Chưa làm · `[-]` Không áp dụng cho bản Offline-first Giai đoạn 1 (chuyển sang Giai đoạn 2 Sync Cloud)

---

## PHASE 1: CODING (AI-Assisted Workflow — Sheet `Coding`)

### 1.1 Setup & Architecture
- [x] **C-01** Khởi tạo cấu trúc thư mục `frontend/pocketbuddy-android/`, Gradle 8.11.1 + Version Catalog, naming convention đồng bộ repo chung
- [x] **C-02** Setup môi trường build dev/release (JDK 17, Android SDK 35 ở `D:\Android\Sdk`, AVD `PocketBuddy_Pixel`, `local.properties` gitignored, `buildTypes` debug/release)
- [ ] **C-04** Setup CI/CD pipeline cơ bản bằng GitHub Actions (`.github/workflows/android-ci.yml`: Kotlin compile → `testDebugUnitTest` → `assembleDebug` → upload APK artifact)
- [x] **C-05** Thiết kế Database schema v1 (8 bảng Room SQLite + index) & ERD trong [ARCHITECTURE.md](./ARCHITECTURE.md)

### 1.2 UI/UX & Design System
- [x] **C-06** Wireframe / User Stories & 5 sơ đồ luồng màn hình chính ([docs/product/user-stories-and-flows.md](../../docs/product/user-stories-and-flows.md))
- [x] **C-07** Màu sắc, typography, component chuẩn (`Theme.kt` hệ xanh đồng nhất `#1F4E3D/#E4F2EB/#F5F8F6/#FFFFFF`, `WalletFormComponents.kt`, `PocketCard`, `CategoryBadge`, `TransactionRow`, `DonutSpendingChart`, `OverallVisuals.kt`) & tài liệu [DESIGN.md](./DESIGN.md) — đã qua 2 vòng chấm điểm độc lập với **Codex CLI UI Judge (9,1/10)**

### 1.3 Core Engine & Data Layer (AI Generate & Review)
- [x] **C-10** Core Feature 1 (Data): CRUD `Transaction` + `TransactionItem`, `Account`, `Category`, `Budget` trong `PocketBuddyRepository`
- [x] **C-11** Core Feature 2 (Logic): `VietnameseQuickAddParser` (offline NLP tiếng Việt + tự học từ khóa `KeywordRule`) kèm 8 unit tests
- [x] **C-12** Core Feature 3 (Logic): `VietnameseBankNotificationParser` (10 ngân hàng/ví VN + chặn OTP/QC + dedup SHA-256) & `BankNotificationProcessor` kèm 6 unit tests
- [x] **C-13** Database seed data mặc định (5 ví phổ biến VN + 15 danh mục Thu/Chi tiếng Việt) & chiến lược Migration cho Room v2
- [x] **C-14** Error handling & logging tập trung (`Result`/`runCatching` trong Backup & Parser, `SnackbarHost` thông báo lỗi rõ ràng, `NotificationDebugLogEntity` giới hạn 60 bản ghi)
- [ ] **C-15** Privacy & Security hardening (tắt debug log mặc định trên bản Release, kiểm tra ProGuard/R8 rules, xác nhận không log PII ra `logcat`)
- [x] **C-16** Tài liệu hóa kiến trúc & hợp đồng dữ liệu (`ARCHITECTURE.md`, `docs/architecture/android-app.md`, chuẩn bị sync contract với `PocketBuddy.Api`)

### 1.4 Android UI Screens (AI Generate & Review)
- [x] **C-17** Setup routing & layout chính (5 tab `Hôm nay · Tổng quan · Giao dịch · Ngân sách · Ví` + TopAppBar Chuông Hộp thư & Cài đặt + FAB `+`)
- [x] **C-18** Màn hình **Onboarding Wizard MVP 5 bước** (`US-01` → `US-03`: Welcome → Mục tiêu tài chính → Hồ sơ/Tiền tệ/Chu kỳ tháng → Tự tạo ví đa tiền tệ → Sẵn sàng + công tắc đọc thông báo tùy chọn + CTA `+ Ghi giao dịch đầu tiên`; lưu `userName`, `financialGoals`, `cycleStartDay`, `onboardingCompleted` vào DataStore, mở lại được trong Cài đặt)
- [-] **C-19** Màn hình Đăng ký / Đăng nhập *(Giai đoạn 2 khi nối `PocketBuddy.Api` — Giai đoạn 1 dùng chế độ Offline Guest)*
- [x] **C-20** Màn hình **Hôm nay (Home)** (`US-12B`: Trạng thái ngày + Thanh mục tiêu chi tiêu/ngày + Banner ngân hàng + Ô nhập nhanh 1 dòng tối giản không chip gợi ý + Giao dịch hôm nay)
- [x] **C-21** Màn hình **Tổng quan (Overall)** (`US-13A/B/C`, `US-14`: `[ Theo tuần | Theo tháng ]`, Calendar tháng 7 cột + query SQLite chi tiết theo ngày + nút `+ Thêm`, Biểu đồ cột 7 ngày Tuần, Biểu đồ Donut chạm lọc danh mục)
- [x] **C-22** Màn hình **Giao dịch (Transactions) & Sheet nhập tay** (`US-04`, `US-07`, `US-08`):
  - [x] Danh sách nhóm theo ngày (ghi rõ nhãn `Chi/Thu` + đơn vị tiền, dòng chuyển ví chéo tiền tệ căn thẳng cột phải không cắt tên ví), tìm kiếm nền trắng, bộ lọc pill Loại / Ví / Danh mục, thẻ trống **PocketFrog Detective** (ẩn FAB trùng lặp khi trống)
  - [x] Hộp thoại xác nhận trước khi xóa giao dịch (`BUG-005`) + Material 3 `DatePickerDialog` chọn ngày tùy ý
  - [x] Nâng cấp toàn diện `TransactionEditorSheet`: **Bàn phím máy tính tài chính 5×4 (`+ − × ÷ 000 / , =`)**, lưới danh mục 3 cột trực quan có dấu tích, thẻ chuyển ví cặp `Từ ví ⇄ Đến ví` kèm nút `Đảo chiều` & thẻ **Ước tính / Thực nhận** chéo tiền tệ minh bạch tỷ giá tham khảo (qua 3 vòng Codex CLI Judge đạt **8,8/10**)
- [x] **C-23** Màn hình **Ngân sách & Ví & Hộp thư ngân hàng**:
  - [x] Ngân sách tháng v2 (`BudgetsScreen`: thẻ Sage tổng quan còn lại, thanh `BudgetPacingBar` có vạch mốc hôm nay so sánh `% đã dùng` vs `% tháng`, mức chi/ngày, `BudgetEditorSheet` nền trắng với `LargeBalanceInputField` tự tách hàng nghìn + preset nhanh + lưới danh mục 3 cột + xác nhận xóa — Codex CLI Judge chấm **9,0/10**)
  - [x] Ví tự tạo đa tiền tệ (`VND/EUR/USD/GBP/JPY`, lưới loại ví 2×2, dropdown tiền tệ, Sticky Header/Footer — Codex UI Judge **9,1/10**) + Hộp thư hỗ trợ 14 mẫu VN + quốc tế (gồm SHB, BNP Paribas, Revolut, Wise)
  - [x] Tính năng **Đối soát số dư thực tế (`ReconcileWalletSheet`, `US-18`)** trong màn hình Ví (tự tính chênh lệch dư/thiếu, 2 chế độ `Tạo giao dịch điều chỉnh` vs `Cập nhật số dư ban đầu`, giao dịch atomic Room SQLite)
- [x] **C-24** Màn hình **Cài đặt (Settings) v2** (Chỉnh Hồ sơ & Chu kỳ tháng, Đổi Sáng/Tối/Hệ thống, bật/tắt Bank Listener & Debug Log với Switch tương phản rõ, Quản lý & Tùy chỉnh Danh mục đầy đủ 15 icon + 12 màu, sheet Tỷ giá offline nền trắng, Sao lưu/Khôi phục JSON kèm hộp thoại xem trước & xác nhận)
- [ ] **C-25** Kiểm tra tương thích màn hình & font scaling (`360dp` compact, `412dp` standard, Dark Mode toàn bộ 7 màn hình, phóng chữ 130%–200%)
- [-] **C-26** Kết nối API client wrapper & auto refresh token *(Giai đoạn 2 khi Backend `.NET 10` hoàn thiện API)*

### 1.5 OS & Third-Party Integrations
- [-] **C-27** Payment gateway *(Không áp dụng — app cá nhân miễn phí)*
- [x] **C-28** OS Integration: `BankNotificationListenerService` + Android Storage Access Framework (JSON Export/Import)
- [-] **C-29** Analytics (GA4/Firebase) *(Tùy chọn Giai đoạn 2 nếu phát hành rộng rãi — Giai đoạn 1 giữ 100% offline)*
- [ ] **C-30** Crash / Error capture cục bộ (tùy chọn xuất crash log hoặc tích hợp Firebase Crashlytics khi lên beta mở rộng)

### 1.6 Code Review AI-Generated Code Checklist (BẮT BUỘC trước khi chuyển Phase Testing)
- [ ] **C-31** Review: Logic đúng 100% với `PRD.md` & User Stories chưa?
- [ ] **C-32** Review Security: Room query parameterized (0 SQL injection), không lộ secret, không rò rỉ nội dung ngân hàng ra logcat, chặn sạch OTP/quảng cáo?
- [ ] **C-33** Review Edge Cases & Error Handling: số tiền 0/âm/quá lớn, xóa ví cuối, file JSON hỏng, ngày cuối tháng/năm nhuận, chuyển khoản trùng ví?
- [ ] **C-34** Review Performance: kiểm tra query index, recomposition, memory leak trong `NotificationListenerService` (`serviceScope.cancel()`), cuộn 500+ giao dịch mượt 60fps?
- [ ] **C-35** Review Readability & Convention: dọn sạch file thừa (`features/dashboard/` gộp gọn sang `features/overall/`), 0 warning compiler/lint (`./gradlew lintDebug`)
- [ ] **C-36** Final End-to-End Manual Test toàn bộ luồng trên Emulator + điện thoại Honor thật
- [ ] **C-37** Code freeze sign-off chuyển sang **Phase 2: Testing**

---

## PHASE 2: TESTING & QA (Sheet `Testing`)

### 2.1 Unit & Integration Testing
- [x] **T-01** Viết unit test cho các module lõi (42/42 passed):
  - [x] `VietnameseQuickAddParserTest` (10 tests — gồm đa tiền tệ `4.5€`, `$15`, `25 euro` và câu lệnh tiếng Anh `lunch 12.5$ yesterday`, `salary 2500€ bnp`, `transfer to cash 500k from vcb`)
  - [x] `AppLanguageTest` (5 tests — chuyển mã ngôn ngữ, dịch khứ hồi 15 danh mục mặc định + ví Cash/Tiền mặt, ngày/tháng/thứ & số rút gọn `4M`/`4tr` VI↔EN)
  - [x] `VietnameseBankNotificationParserTest` (8 tests — 14 mẫu VN + quốc tế + mẫu thật BNP Paribas `2.00 € / M. GIA PHAM`, số tiền Pháp `1 250,50 €` & chặn `Clé Digitale`)
  - [x] `FormatUtilsTest` (4 tests)
  - [x] `CurrencyConverterTest` (4 tests — quy đổi tỷ giá offline, làm tròn minor-unit & `formatExchangeRateLabel`)
  - [x] `FinancialCalculatorEvaluatorTest` (5 tests — thứ tự ưu tiên nhân/chia trước cộng/trừ, chia 0, phím `000`/`,`, làm tròn minor-unit VND/EUR)
  - [x] `FinanceCalculatorsTest` (6 tests — đối soát dư/thiếu/thẻ tín dụng âm & tốc độ tiến độ ngân sách tháng `ON_TRACK`/`FAST_PACE`/`OVER_BUDGET`/tháng cũ)
- [ ] **T-02** Viết integration / instrumented test cho `PocketBuddyRepository` (Room in-memory DB: cộng trừ số dư, chuyển ví không lệch Thu/Chi, đối soát, dedup 15s, backup/restore)
- [ ] **T-03** Test truy vấn database theo ngày/tuần/tháng & tính toàn vẹn khóa ngoại CASCADE (`Transaction` → `TransactionItem`, `Category` → `Budget`)
- [ ] **T-04** Xuất báo cáo JaCoCo Coverage cho tầng `domain` & `repository` — **mục tiêu ≥ 70%**

### 2.2 Functional Testing (Manual)
- [ ] **T-05** Test luồng Onboarding lần đầu (chọn ví → nhập số dư → cấp quyền/bỏ qua → mở lại app không hiện Onboarding nữa)
- [ ] **T-06 / T-07** Test Core Feature 1 (**Hôm nay & Nhập tay/Máy tính/Tách món**): happy path + edge cases (số 0, chia cho 0, sửa/xóa giao dịch)
- [ ] **T-08 / T-09** Test Core Feature 2 (**Tổng quan Tuần/Tháng + Calendar + Donut**): chuyển tháng/năm, bấm từng ngày query SQLite, thêm giao dịch ngày cũ, chạm Donut lọc danh mục
- [ ] **T-10 / T-11** Test Core Feature 3 (**Bắt thông báo 10 ngân hàng VN + Hộp thư**): giả lập cả 10 ngân hàng, tin QC/OTP bị chặn, tin bắn trùng trong 15s bị bỏ qua, duyệt thành Chi/Thu/Chuyển nội bộ
- [ ] **T-12** Test Cài đặt (Sáng/Tối/Hệ thống, thêm/xóa danh mục, xuất JSON → xóa app cài lại → khôi phục JSON nguyên vẹn)
- [ ] **T-13** Test điều hướng Back gesture / predictive back & giữ trạng thái khi xoay màn hình / chuyển tab

### 2.3 Compatibility Testing (Adapted for Android)
- [ ] **T-14** Test trên **Android Emulator Pixel 7 (Android 15 / API 35)** — Light & Dark Mode
- [ ] **T-15** Test trên điện thoại thật **HONOR VKJ-NX9 (MagicOS / Android 17)** — kể cả thông báo ngân hàng thật & chạy ngầm
- [ ] **T-16** Test trên thiết bị màn nhỏ (`360dp`) & chế độ chữ lớn (`Font scale 150%–200%`)
- [ ] **T-17** Test bật quyền Notification Access khi cài APK ngoài (Android 13+ *Restricted Settings*) và tắt tối ưu pin trên Honor/Xiaomi/Samsung

### 2.4 Performance Testing (Adapted for Android)
- [ ] **T-18** Cold start time < 2 giây trên máy thật
- [ ] **T-19** Truy vấn SQLite theo ngày / tháng & chuyển tab < 100ms
- [ ] **T-20** Seed thử 1.000 giao dịch kiểm tra cuộn `LazyColumn` & tính số dư không giật lag
- [ ] **T-21** Kiểm tra tiêu thụ pin & bộ nhớ của `BankNotificationListenerService` sau 24h chạy ngầm

### 2.5 Security & Privacy Testing
- [ ] **T-22** Kiểm tra toàn bộ DAO query không nối chuỗi SQL thô (0 SQL injection)
- [ ] **T-23** Kiểm tra không có API key / secret / thông tin cá nhân hardcoded trong repo & APK
- [ ] **T-24** Xác nhận ứng dụng không xin quyền nguy hiểm thừa (không `READ_SMS`, không `INTERNET` nếu chưa bật sync)
- [ ] **T-25** Bật `isMinifyEnabled = true` (R8) cho bản Release và kiểm tra Gson Backup/Restore không bị lỗi obfuscation

### 2.6 Bug Tracking & Fix
- [/] **T-26 → T-31** Log mọi lỗi vào `PROGRESS.md` (mục Bug Tracker) + file Excel PM, phân loại Critical/Major/Minor, fix 100% Critical & Major, re-test và sign-off trước UAT

### 2.7 UAT (User Acceptance Testing)
- [ ] **T-32** Chọn 3–5 người dùng thử thật (bạn bè / đồng đội dùng Android + ngân hàng VN)
- [ ] **T-33** Chuẩn bị kịch bản test ngắn (5 tác vụ thực tế trong 10 phút)
- [ ] **T-34 → T-37** Thu thập feedback UAT → ưu tiên → sửa toàn bộ điểm Critical → UAT Sign-off

---

## PHASE 3: LAUNCH & POST-LAUNCH (Sheet `Launch`)

### 3.1 Release Build & Distribution
- [ ] **L-01** Tạo Release Keystore (lưu ngoài repo, tuyệt đối không commit!) và cấu hình signing cho `assembleRelease` / `bundleRelease`
- [/] **L-02** Chốt `versionCode`, `versionName` (`1.0.0`), icon/splash (**đã hoàn thiện App Icon & Animated Splash 60fps linh vật PocketFrog trên nền `#1F4E3D`**), tên ứng dụng chính thức
- [ ] **L-03** Kiểm tra sao lưu/khôi phục JSON hoạt động ổn định trên bản Release
- [ ] **L-04** Build file Release APK (cho cài trực tiếp) & AAB (nếu đưa lên Google Play Internal Testing)
- [ ] **L-05** Smoke test cài mới hoàn toàn (Clean Install) trên thiết bị thật

### 3.2 Pre-Launch & Launch Day
- [ ] **L-06** Viết mô tả sản phẩm, Release Notes / Changelog, và hướng dẫn cấp quyền Notification Access có hình minh họa
- [ ] **L-07** Chụp bộ ảnh & quay video demo 30 giây các tính năng chính (Home · Overall Calendar · Nhập nhanh · Bắt thông báo ngân hàng)
- [ ] **L-08** Chia sẻ bản v1.0.0 cho nhóm người dùng đầu tiên & theo dõi lỗi trong 24–48 giờ đầu

### 3.3 Post-Launch Tracking & Phase 2 Backlog
- [ ] **L-09** Tổng hợp feedback tuần đầu sử dụng thực tế (các mẫu tin ngân hàng mới chưa khớp regex, nhu cầu danh mục/báo cáo)
- [ ] **L-10** Hotfix nhanh các mẫu regex ngân hàng phát sinh từ thông báo thật (nếu có)
- [ ] **L-11** Chốt Backlog Giai đoạn 2: Đồng bộ Cloud với `PocketBuddy.Api` (.NET 10) & `pocketbuddy-web`, Home Screen Widget (Glance), Giao dịch định kỳ *(Đã hoàn thành sớm Quét hóa đơn OCR On-Device + Smart Insights/Forecast + Voice Quick-Add trên nhánh `feat/android-smart-ondevice`!)*
- [ ] **L-12** Retrospective team: rút kinh nghiệm Giai đoạn 1
