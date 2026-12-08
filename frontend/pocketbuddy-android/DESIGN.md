# DESIGN — PocketBuddy Android Design System

> Chuẩn hóa màu sắc, typography, spacing, components và quy tắc trải nghiệm di động (đồng bộ bộ nhận diện thương hiệu từ `frontend/pocketbuddy-web/src/index.css` và Material Design 3).

---

## 1. Phong cách tổng thể (Visual Direction)
- **Calm Personal Finance:** Tối giản, điềm tĩnh, dễ đọc trong 1 giây, không rối biểu đồ hay màu neon gây mỏi mắt.
- **Mobile-First · Touch-First:** Thiết kế tối ưu cầm 1 tay (ngón cái dễ chạm 5 tab Bottom Bar + FAB `+`), ưu tiên khoảng thở (whitespace) và số tiền nổi bật rõ phân cấp.

---

## 2. Bảng màu (Color Tokens)

### Brand Palette (Unified Calm Green-Neutral System — Đã kiểm duyệt qua Codex UI Judge 9,1/10)
| Token | Hex | Vai trò |
| :--- | :---: | :--- |
| `PocketForest` | `#1F4E3D` | Primary Light, Hero Card, FAB, Snackbar nền xanh thương hiệu, tiêu đề chính |
| `PocketForestLight` | `#2D6A54` | Secondary Light |
| `PocketSage` | `#E4F2EB` | PrimaryContainer, thẻ Tổng tài sản, ô chọn active (Loại ví 2×2 / Calendar / Tab), pill đơn vị tiền |
| `PocketMint` | `#9AC5AF` | Outline Light, Primary Dark, accent nhẹ |
| `PocketCream` | `#F5F8F6` | Nền chính (`background`) chế độ Sáng (trung tính ánh xanh dịu mắt) |
| `PocketSurfaceLight` | `#FFFFFF` | Nền Card, ModalBottomSheet & Bottom Navigation Bar chế độ Sáng (**cấm** dùng nền tím nhạt M3 mặc định) |
| `PocketDarkBg` | `#0F1613` | Nền chính chế độ Tối |
| `PocketDarkSurface` | `#17221D` | Nền Card, Sheet & Bottom Bar chế độ Tối |
| `PocketDarkSurfaceVariant` | `#203029` | Surface nổi cấp 2 chế độ Tối |

### Semantic Finance Colors (`LocalFinanceColors`)
| Ý nghĩa | Light Hex | Dark Hex | Sử dụng |
| :--- | :---: | :---: | :--- |
| **Thu nhập (Income)** | `#1B7A46` | `#72DA9E` | Số `+`, thanh ngân sách an toàn (`<80%`), chấm Thu |
| **Chi tiêu (Expense)** | `#C44536` | `#F49084` | Số `-`, cột biểu đồ chi, ngân sách vượt mức (`>100%`) |
| **Chuyển ví (Transfer)** | `#2463A6` | `#88BAF4` | Giao dịch chuyển nội bộ, icon liên kết thông báo ngân hàng |
| **Cảnh báo (Warning)** | `#B7791F` | `#F3C66E` | Ngân sách đạt `80%–100%`, cảnh báo chưa cấp quyền thông báo |

---

## 3. Typography & Số tiền
- **Font:** System sans-serif (Roboto / Android default), luôn dùng `sp` cho chữ và `dp` cho kích thước hình học để hỗ trợ phóng to chữ hệ thống tới 200%.
- **Scale chuẩn (`PocketTypography` & Hero Balances):**
  - Tổng tài sản Hero (`AccountsScreen`): **`32sp` Bold** (kèm dòng phụ `"Theo tiền tệ:"` chỉ hiện nhóm tiền khác 0).
  - Ô nhập số dư (`LargeBalanceInputField`): **`24sp` Bold** kèm nhãn `"Để trống = 0"` và pill mã tiền (`VND`/`EUR`...).
  - Số dư từng ví (`AccountsScreen`): **`18sp` Bold** (kèm dòng quy đổi `≈ ...` cỡ `labelSmall` khi khác tiền tệ chính).
  - `headlineMedium` (`26sp` Bold): Số tiền chính trên Hero Card `Hôm nay` / `Tổng quan`.
  - `headlineSmall` (`22sp` SemiBold): Tổng tài sản, tổng hạn mức.
  - `titleLarge` (`20sp` SemiBold): Tiêu đề Modal Bottom Sheet.
  - `titleMedium` (`16sp` SemiBold): Tiêu đề phần, thanh chọn kỳ.
  - `titleSmall` (`14sp` Medium/Bold): Tên giao dịch, tên thẻ.
  - `bodyMedium` (`14sp` Regular): Nội dung phụ, empty state.
  - `labelSmall` (`11sp` Medium) & `9–10sp`: Số rút gọn trong ô Calendar (`-55k`, `+18tr`) — **bắt buộc `maxLines = 1`, `softWrap = false`**.
- **Định dạng VND:** Dấu chấm ngăn cách hàng nghìn + hậu tố `đ` (VD: `55.000đ`, `18.500.000đ`). Trong ô lịch nhỏ dùng `formatCalendarAmount()` (`55k`, `1.2tr`, `18tr`).

---

## 4. Layout, Spacing & Touch Targets
- **Hệ lưới 8dp:** Padding lề ngang màn hình `16dp`; khoảng cách giữa các card `12dp–14dp`; padding trong card `16dp` (Hero Card `20dp`).
- **Bo góc (Border Radius):**
  - Hero Card: `24dp`
  - `PocketCard`: `20dp` + viền mảnh `1dp` (`cardBorder`), `shadowElevation = 0.dp`
  - Input / Pill / Period Bar: `14dp–16dp`
  - Ô ngày Calendar: `11dp–12dp`
- **Vùng chạm tối thiểu (Accessibility):** Mọi nút bấm, icon, ô ngày trên lịch phải đạt tối thiểu **`48dp × 48dp`** (hoặc `height >= 48dp`).

---

## 5. Danh mục Component chuẩn (`components/` & `features/dashboard/OverallVisuals.kt`)
1. **`PocketCard`:** Thẻ phẳng nền `surface`, viền mảnh `cardBorder`, bo góc `20dp`.
2. **`CategoryBadge`:** Hình tròn nền màu danh mục alpha `14%` + icon Vector ở giữa.
3. **`TransactionRow`:** 1 dòng gọn gồm `CategoryBadge` + tiêu đề/mô tả + nguồn gốc (`AutoAwesome` / `NotificationsActive`) + ví/giờ + số tiền có dấu và màu theo loại.
4. **`OverallPeriodHeader`:** Segmented toggle `[ Theo tuần | Theo tháng ]` + thanh `< Kỳ >` bấm được để thu gọn/mở rộng Calendar.
5. **`MonthlyCashflowCalendar`:** Lưới 7 cột (`T2–CN`), ô cao `54dp`, hiện số `+Thu` / `-Chi` rút gọn; chạm ngày chọn viền `1.5dp` Forest + nền Sage.
6. **`WeeklySpendingBarChart`:** 7 cột `T2–CN` chiều cao khung `172dp` (không bị cắt số ngày bên dưới), có chấm xanh báo ngày có thu nhập.
7. **`SelectedDayTransactionsPanel`:** Panel hiện ngay dưới Lịch / Biểu đồ tuần, hiển thị kết quả query Room SQLite của ngày đang chọn + nút `+ Thêm` điền sẵn đúng ngày đó.
8. **`DonutSpendingChart`:** Biểu đồ tròn Compose Canvas + danh sách chú thích bấm được để lọc thẳng sang Tab Giao dịch.
9. **`WalletTypeGrid2x2` (`components/WalletFormComponents.kt`):** Lưới 2×2 thẻ loại ví (`Tiền mặt`, `Ngân hàng`, `Ví điện tử`, `Thẻ tín dụng`) có icon Vector và dấu tích `CheckCircle` rõ trạng thái chọn.
10. **`CurrencyDropdownField` (`components/WalletFormComponents.kt`):** Dropdown Material 3 hiển thị badge khu vực (`VN`/`EU`/`US`/`GB`/`JP`) + mã và tên đầy đủ đơn vị tiền tệ.
11. **`LargeBalanceInputField` (`components/WalletFormComponents.kt`):** Ô nhập số dư chữ lớn `24sp` Bold tích hợp `ThousandGroupedVisualTransformation` (tự tách dấu chấm hàng nghìn `1.350.000` / `2.000.000` an toàn con trỏ) + pill mã tiền bên phải + helper ngữ cảnh.
12. **`PocketFrogMascot` & `PocketBuddySplashOverlay` (`components/PocketFrogMascot.kt`, `PocketBuddySplashOverlay.kt`):** Linh vật Ếch Xanh Mập Ú (`#45C486` + bụng kem `#EDF8F2` + túi xanh Forest `#1F4E3D` đựng đồng xu `$` vàng `#F7C644`) vẽ thuần Compose Canvas với 4 biểu cảm (`WELCOME`, `HAPPY`, `DETECTIVE`, `BROKE`), Splash Screen hoạt cảnh ếch nhảy tung xu 3D (~1,35s, chạm để bỏ qua, nối mượt không chớp trắng từ `values-v31/themes.xml`) và Android Adaptive App Icon nền `#1F4E3D`.
13. **`FinancialCalculatorKeypad` (`components/TransactionFormComponents.kt` + `domain/FinancialCalculatorEvaluator.kt`):** Bàn phím máy tính tài chính 5×4 (`+ − × ÷ 000 / , =`, mọi phím cao ≥ `48dp`), tách riêng hàng cộng nhanh theo đơn vị tiền (`+10k/+50k/+100k/+500k` cho VND hoặc `+2/+5/+10/+50` cho EUR/USD), phím `=`/`Xong` cao 2 hàng ở góc dưới phải.
14. **`AccountDropdownSelector`, `TransferWalletPairCard` & `CategoryIconGrid` (`components/TransactionFormComponents.kt`):** Bộ chọn ví gọn ẩn phụ đề trùng tên; thẻ chuyển ví theo cặp `Từ ví ⇄ Đến ví` có nút `Đảo chiều` và khung quy đổi đa tiền tệ phân biệt rõ `Ước tính` vs `Đã nhập thủ công` kèm tỷ giá tham khảo; lưới danh mục **3 cột** co giãn chiều cao (`heightIn(min = 72.dp)`) chống cắt chữ và gắn dấu tích `CheckCircle` khi chọn.
15. **`ReconcileWalletSheet` & `BudgetPacingBar` (`features/accounts/ReconcileWalletSheet.kt`, `features/budgets/BudgetsScreen.kt`):** Sheet đối soát số dư ví (`US-18`) hiển thị trực tiếp chênh lệch dư/thiếu, 2 chế độ ghi nhận minh bạch hậu quả kế toán (`Tạo giao dịch điều chỉnh` vs `Cập nhật số dư ban đầu`) và CTA theo ngữ cảnh; thanh `BudgetPacingBar` gắn vạch mốc ngày hiện tại so sánh trực tiếp `% đã dùng` vs `% thời gian tháng`.

---

## 6. Quy tắc màn hình đặc thù đã chốt với chủ sản phẩm
- **Bottom Navigation Bar (5 tab cố định):** `Hôm nay · Tổng quan · Giao dịch · Ngân sách · Ví`. Luôn đặt `containerColor = MaterialTheme.colorScheme.surface`, `tonalElevation = 0.dp` + `HorizontalDivider` phía trên.
- **ModalBottomSheet & Snackbar:** Mọi `ModalBottomSheet` bắt buộc đặt `containerColor = MaterialTheme.colorScheme.surface` (trắng tinh `#FFFFFF` ở Light Mode), có Sticky Header & Sticky Footer khi nội dung cuộn. `Snackbar` dùng nền xanh thương hiệu `MaterialTheme.colorScheme.primary` bo góc `14dp`.
- **Màn `Ví & Tài khoản` & `Thêm ví mới` (Progressive Disclosure):**
  - `Tiền mặt`: ẩn hoàn toàn mục đọc thông báo.
  - `Ngân hàng` / `Ví điện tử` / `Thẻ tín dụng`: tách công tắc **`Switch` Bật/Tắt** riêng khỏi danh sách pill ngân hàng/ví tương ứng; luôn hiện chú thích minh bạch không đăng nhập hay liên kết ngân hàng.
- **Top App Bar:** Có nút **Chuông** (mở Hộp thư ngân hàng, hiện badge đỏ khi có tin chưa duyệt) và nút **Cài đặt**; trên các màn con (`Hộp thư`, `Cài đặt`) ẩn Bottom Bar và hiện nút Back.
- **Màn `Hôm nay`:** Chỉ giữ trạng thái hôm nay + thanh mục tiêu chi tiêu/ngày + **ô Nhập nhanh 1 dòng KHÔNG chip từ gợi ý** + danh sách giao dịch hôm nay.
- **Màn `Tổng quan`:** Chuyên trách phân tích Tuần / Tháng, Calendar, Biểu đồ cột 7 ngày và Biểu đồ Donut — không trộn ô nhập nhanh vào màn này.
- **Chế độ Song ngữ tức thì (`VI` / `EN` — `LocalAppLanguage` + `AppI18n.kt` + `LocalizedNames`):**
  - Bộ chọn ngôn ngữ `[ Tiếng Việt | English ]` có mặt ngay ở **Bước 1 Onboarding** và ngay đầu màn **Cài đặt** — chuyển đổi tức thì 0ms qua `CompositionLocalProvider(LocalAppLanguage)` không khởi động lại Activity.
  - Tự động dịch 15 danh mục mặc định, ví `Tiền mặt` ↔ `Cash`, định dạng ngày/tháng/thứ (`Tháng 12/2026` ↔ `Dec 2026`, `T2–CN` ↔ `Mon–Sun`, `4tr` ↔ `4M`), nhãn enum và gợi ý Quick-Add tiếng Anh, đồng thời giữ nguyên 100% tên ví/danh mục do người dùng tự đặt.
  - Đã kiểm duyệt bản tiếng Anh qua **Codex CLI UI/UX Judge: 9,0/10** (Onboarding 9,3 · Overview 9,2 · Budgets 9,2 · Editor 9,1 · Reconcile 9,0 · Settings 9,0 · 0% lọt chữ tiếng Việt).
- **Màn hình Đăng nhập & Đăng ký (`features/auth/AuthScreen.kt` — UI-Only / Sẵn sàng nối Backend):**
  - Hai lối vào tự nhiên (Onboarding Bước 1 + thẻ `Tài khoản & Đồng bộ đám mây` trong Cài đặt), vẫn giữ nguyên lối thoát `Tiếp tục dùng offline` theo triết lý Offline-first.
  - Hỗ trợ Đăng nhập bằng **Số điện thoại (`+84`/`+33`/`+1`/`+44`/`+81`, mật khẩu hoặc mã OTP 6 chữ số)**, **Email**, **Quên mật khẩu**, và Đăng ký (Họ tên, SĐT, Email tùy chọn, thanh đo độ mạnh mật khẩu 3 bậc, xác nhận điều khoản).
  - Nút mạng xã hội thương hiệu rõ ràng & đạt chuẩn tương phản WCAG AA: **Facebook xanh dương (`#166FE5`)** với biểu tượng `f` vector trắng và **Gmail đỏ (`#D93025`)** với biểu tượng phong bì `M` vector trắng (đồng nhất hình tròn `26dp`).
- **Trí tuệ tài chính 100% On-Device ($0 API / 0 đụng Backend — `feat/android-smart-ondevice`):**
  - **Chặng A (Pure Kotlin + Android OS, 0 KB thư viện ngoài):**
    - `OnDeviceNaiveBayesCategorizer` & `SpokenAmountNormalizer` (`domain/SmartCategorizer.kt`): Phân loại tự học cục bộ từ lịch sử Room (`< 2ms`), chuẩn hóa số lượng giọng nói VI/EN (`"năm mươi lăm nghìn"` → `55k`, `"four point five euros"` → `4.5 eur`).
    - `FinanceInsightsEngine` + `SmartInsightsCard` (`features/dashboard/SmartInsightsCard.kt`): Dự báo chi cuối tháng minh bạch (tính tuyến tính khi dữ liệu còn thưa, tách trọng số ngày thường/cuối tuần khi đủ cả 2 nhóm, làm tròn VND về `1.000đ`), phát hiện tăng đột biến danh mục (`>= +35%`), cảnh báo trùng giao dịch 15 phút (chạm mở thẳng tab `Giao dịch`), và Radar hóa đơn định kỳ 21 ngày tới — tuyệt đối loại trừ `TRANSFER`.
    - **Voice Quick-Add (`HomeScreen.kt`):** Nút Micro (`RecognizerIntent.ACTION_RECOGNIZE_SPEECH`, không cần quyền `RECORD_AUDIO`) gắn cạnh nút Quét hóa đơn sau vạch ngăn mảnh ở ô Nhập nhanh.
  - **Chặng B (Unbundled Google Play Services ML Kit OCR, ~0.6 MB Release / +1.71 MB Debug):**
    - `ReceiptOcrParser` (`domain/parser/ReceiptOcrParser.kt`) & `ReceiptOcrService` (`services/ReceiptOcrService.kt`): Tái cấu trúc dòng hóa đơn bằng tọa độ 2D (`centerY`), ưu tiên nhận diện danh mục theo Merchant trước rồi mới fallback danh sách món, lọc thuế VAT/TVA/tiền thừa, hỗ trợ đa tiền tệ `VND/EUR/USD/GBP/JPY`.
    - `ReceiptScannerSheet` (`features/transactions/ReceiptScannerSheet.kt`): Chụp hóa đơn (`GmsDocumentScanning` tự căn chỉnh) + Chọn ảnh (`PickVisualMedia` không cần quyền bộ nhớ) + 2 hóa đơn mẫu (`WinMart+ VND`, `Carrefour EUR`) gắn badge `Mẫu thử`, hiện rõ dòng quy đổi chéo tiền tệ khi khác ví đích và khung Tổng hóa đơn xanh Forest thanh lịch.
    - `TransactionEditorSheet` OCR Prefill: Tự điền nguồn `TransactionSource.OCR`, hiện nhãn xuất xứ `Đã điền từ hóa đơn`, thu gọn lưới 10 danh mục thành pill đã chọn + `Đổi danh mục` để đẩy danh sách tách món lên trên màn hình, kèm đối chiếu tổng các món và nút `Hoàn tác` khi xóa món.
