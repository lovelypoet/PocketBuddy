# PocketBuddy Android — User Stories & User Flows

> **Phiên bản:** v1.0 (Product Discovery & UX Blueprint)
> **Nhánh triển khai:** `feat/android-app` (`frontend/pocketbuddy-android/`)
> **Định hướng kiến trúc:** Offline-first trên Android (Room SQLite), thiết kế mô hình dữ liệu sẵn sàng đồng bộ với Backend `.NET 10` & Web `pocketbuddy-web` ở giai đoạn sau.

---

## 1. Chân dung người dùng mục tiêu (Target Persona)

- **Đối tượng chính:** Cá nhân trẻ tại Việt Nam (sinh viên năm cuối / người mới đi làm, 20–30 tuổi).
- **Thói quen tài chính thực tế:**
  - Tiền nằm rải rác ở 3–5 nguồn: **Tiền mặt**, **2–3 tài khoản ngân hàng** (VCB, TCB, MB, BIDV, ACB, TPBank, VPBank...) và **Ví điện tử** (MoMo, ZaloPay).
  - Phát sinh nhiều khoản chi nhỏ hằng ngày (ăn sáng, cà phê, gửi xe, xăng, Shopee, Grab) và chuyển tiền qua lại giữa các ví của chính mình.
- **Nỗi đau lớn nhất (Pain Points):**
  1. Mở app lên mà phải bấm 6–7 bước mới ghi xong ly cà phê 35k → **bỏ app sau 3 ngày**.
  2. Chuyển khoản xong quên ghi → cuối tuần số dư trong app lệch khỏi số dư thật trong ngân hàng.
  3. Chuyển tiền từ VCB sang MoMo bị tính nhầm là vừa chi 2 triệu vừa thu 2 triệu → báo cáo tháng sai hoàn toàn.
  4. Ngại đăng ký tài khoản hoặc sợ lộ thông tin tài chính cá nhân lên server lạ.

### 4 Nguyên tắc thiết kế (Product Principles)
1. **Quy tắc 5 giây:** Ghi xong một giao dịch phổ thông không quá 5 giây (qua nhập nhanh, nút `+` bàn phím tính tiền, hoặc duyệt thông báo 1 chạm).
2. **Offline-first & Riêng tư:** Mở app là dùng ngay không cần mạng hay đăng nhập; toàn bộ dữ liệu nằm trên máy.
3. **Không tự làm rác sổ:** Thông báo ngân hàng luôn đi qua bộ lọc quảng cáo/OTP và nằm ở **Hộp thư chờ duyệt** để người dùng kiểm soát danh mục & chuyển khoản nội bộ.
4. **Sẵn sàng đồng bộ (Sync-ready):** Giữ tương thích mô hình nghiệp vụ (`Account`, `Category`, `Transaction`, `TransactionItem`, `Budget`) với `PocketBuddy.Domain` của repo chung.

---

## 2. Bản đồ điều hướng (Information Architecture)

```mermaid
flowchart TD
    Launch["Mở ứng dụng PocketBuddy"] --> CheckFirst{"Lần đầu mở app?"}
    CheckFirst -->|"Có"| Onb1["Onboarding 1: Chào mừng & Chọn ví"]
    Onb1 --> Onb2["Onboarding 2: Nhập số dư ban đầu"]
    Onb2 --> Onb3["Onboarding 3: Bật bắt thông báo ngân hàng"]
    Onb3 --> MainShell["Màn hình chính (5 Tab)"]
    CheckFirst -->|"Không"| MainShell

    MainShell --> Tab1["Tab 1: Hôm nay (Home - Trạng thái ngày)"]
    MainShell --> Tab2["Tab 2: Tổng quan (Overall - Tuần/Tháng & Lịch)"]
    MainShell --> Tab3["Tab 3: Giao dịch (Transactions)"]
    MainShell --> Tab4["Tab 4: Ngân sách (Budgets)"]
    MainShell --> Tab5["Tab 5: Ví (Accounts)"]

    MainShell --> TopInbox["Chuông góc trên: Hộp thư ngân hàng (Badge đỏ)"]
    MainShell --> TopSettings["Cài đặt (Settings)"]
    Tab1 --> QuickAdd["Nhập nhanh tối giản 1 dòng"]
    Tab1 --> FabAdd["Nút + (Sheet nhập tay)"]
    Tab3 --> FabAdd
    TopInbox --> Simulator["Giả lập test & Nhật ký Debug"]
    TopSettings --> CatMgr["Quản lý Danh mục"]
    TopSettings --> Backup["Sao lưu / Khôi phục JSON"]
```

---

## 3. Các User Flows cốt lõi

### Flow 1 — Khởi tạo lần đầu (Onboarding Wizard · 3 bước · < 45 giây)

> [!IMPORTANT]
> Mục tiêu của Onboarding là giải quyết trạng thái "màn hình trống `0đ`" ngay khi mới cài app, nhưng **mọi bước đều có nút Bỏ qua** để không tạo ma sát.

```mermaid
flowchart LR
    Start["Mở app lần đầu"] --> S1["Bước 1: Chọn các ví đang dùng"]
    S1 -->|"Tick Tiền mặt, VCB, TCB, MB, MoMo..."| S2["Bước 2: Nhập số dư ban đầu"]
    S2 -->|"Nhập nhanh hoặc Bỏ qua"| S3["Bước 3: Bật bắt thông báo ngân hàng"]
    S3 -->|"Bấm Cấp quyền ngay"| AndroidPerm["Mở Cài đặt Notification Access"]
    AndroidPerm -->|"Quay lại app"| Done["Vào Dashboard (đã có tổng tài sản)"]
    S3 -->|"Để sau"| Done
```

- **Bước 1 (Chọn ví & ngân hàng):** Hiển thị danh sách thẻ chọn nhanh (Tiền mặt, Vietcombank, Techcombank, MB Bank, BIDV, VietinBank, ACB, TPBank, VPBank, MoMo, ZaloPay). Tự động gắn `linkedPackageName` tương ứng với từng ngân hàng user chọn.
- **Bước 2 (Số dư hiện tại):** Cho phép nhập nhanh số dư từng ví đã chọn (tính bằng VND, hỗ trợ bỏ trống = `0đ`).
- **Bước 3 (Bật bắt biến động số dư):** Giải thích ngắn gọn quyền `Notification Access` (chỉ đọc cục bộ trên máy, chặn quảng cáo/OTP), kèm mẹo 1 dòng cho Android 13+ cài APK ngoài (*Cài đặt bị hạn chế*). Bấm **Bắt đầu ngay** → đánh dấu `onboardingCompleted = true` và vào **Tổng quan**.

---

### Flow 2 — Ghi giao dịch hằng ngày (Cân bằng 3 cửa vào)

```mermaid
flowchart TD
    Trigger["Phát sinh thu / chi / chuyển tiền"] --> Entry{"Chọn cách ghi"}

    Entry -->|"Cách 1: Nút + (Nhập tay)"| ManualSheet["Mở Transaction Editor Sheet"]
    ManualSheet --> ChooseType["Chọn Chi / Thu / Chuyển ví"]
    ChooseType --> CalcPad["Nhập tiền bằng bàn phím tính nhanh (+ - × ÷ 000)"]
    CalcPad --> PickCat["1 chạm chọn Danh mục & Ví"]
    PickCat --> OptItems{"Cần tách món hóa đơn?"}
    OptItems -->|"Có"| AddItems["Thêm danh sách TransactionItem"]
    OptItems -->|"Không"| SaveTx["Lưu vào Room SQLite"]
    AddItems --> SaveTx

    Entry -->|"Cách 2: Câu tự nhiên (Dashboard)"| TypeNLP["Gõ: 'phở 55k hôm qua' hoặc 'highlands 65k + bánh 35k'"]
    TypeNLP --> LivePreview["Hiện thẻ Preview tức thì (Loại · Tiền · Danh mục · Ví · Ngày)"]
    LivePreview -->|"1 chạm Lưu ngay"| SaveTx
    LivePreview -->|"Chỉnh sửa thêm"| ManualSheet

    Entry -->|"Cách 3: Tự động từ Ngân hàng"| BankNoti["App ngân hàng bắn thông báo"]
    BankNoti --> Filter{"Lọc Package + Chặn OTP/QC + Chống trùng"}
    Filter -->|"Tin rác / OTP / Trùng"| IgnoreLog["Bỏ qua + ghi Debug Log"]
    Filter -->|"Biến động thật"| Enqueue["Đưa vào Hộp thư (Badge đỏ)"]
    Enqueue --> UserReview["User mở Hộp thư: chọn Danh mục hoặc đổi sang Chuyển nội bộ"]
    UserReview -->|"1 chạm Duyệt & Lưu"| SaveTx
    UserReview -->|"Bỏ qua"| Dismiss["Ẩn khỏi Hộp thư"]

    SaveTx --> UpdateAll["Cập nhật tức thì: Số dư ví · Biểu đồ Donut · Ngân sách · Tự học từ khóa"]
```

---

### Flow 3 — Màn hình Overall (Tuần / Tháng · Lịch dòng tiền · Biểu đồ danh mục)

```mermaid
flowchart TD
    Overall["Tab Tổng quan (Overall)"] --> Mode{"Chọn chế độ [ Tuần | Tháng ]"}

    Mode -->|"Chế độ Tháng"| MonthBar["Thanh tháng (< Tháng 12/2026 📅 >)"]
    MonthBar -->|"Chạm vào dòng Tháng"| ToggleCal["Mở rộng / Thu gọn Calendar tháng ngay trên Overall"]
    ToggleCal --> CalGrid["Lưới lịch 7 cột (T2–CN): hiện số tiền rút gọn dưới mỗi ngày (-55k / +18tr)"]
    CalGrid -->|"Chạm vào 1 ngày bất kỳ"| SqlDay["Query Room SQLite theo ngày (dayStart..dayEnd)"]

    Mode -->|"Chế độ Tuần"| WeekBar["Thanh tuần (< 07/12 – 13/12 >)"]
    WeekBar --> WeekChart["Biểu đồ cột 7 ngày (T2–CN)"]
    WeekChart -->|"Chạm vào 1 cột ngày"| SqlDay

    SqlDay --> DayPanel["Panel chi tiết ngày: Tổng Thu/Chi ngày + danh sách giao dịch + nút Thêm vào ngày này"]
    Overall --> Donut["Biểu đồ Donut theo danh mục của Tuần/Tháng đang xem"]
    Donut -->|"Chạm vào 1 danh mục"| FilteredTx["Mở Tab Giao dịch đã lọc sẵn danh mục đó"]
```

---

### Flow 4 — Quản lý Ví, Chuyển khoản nội bộ & Đối soát số dư (Reconcile)

```mermaid
flowchart TD
    AccTab["Tab Ví & Tài khoản"] --> TapAcc["Chạm vào 1 ví (VD: Vietcombank)"]
    TapAcc --> Action{"Chọn thao tác"}
    Action -->|"Sửa thông tin"| EditAcc["Đổi tên / loại ví / liên kết app ngân hàng"]
    Action -->|"Chuyển tiền sang ví khác"| Transfer["Mở Sheet Chuyển ví (không tính vào Thu/Chi tháng)"]
    Action -->|"Đối soát số dư thực tế"| Reconcile["Nhập số dư thực tế đang thấy trong app ngân hàng"]
    Reconcile --> CalcDiff["App tự tính chênh lệch = Thực tế - Sổ sách"]
    CalcDiff --> AutoAdjust["Tạo 1 giao dịch 'Điều chỉnh số dư' để khớp 100%"]
```

---

### Flow 5 — An toàn dữ liệu & Lộ trình đồng bộ Backend `.NET`

```mermaid
flowchart LR
    LocalDB["Room SQLite trên Android (Nguồn dữ liệu chính)"] --> Export["Xuất file JSON sao lưu (SAF / Google Drive)"]
    Export --> Import["Khôi phục JSON khi đổi máy"]
    LocalDB -.->|"Phase sau: Tùy chọn đăng nhập"| SyncEngine["Sync Queue (clientUuid + updatedAt)"]
    SyncEngine -.->|"REST API + JWT"| Backend["PocketBuddy.Api (.NET 10 + SQL Server)"]
    Backend -.-> Web["pocketbuddy-web (React)"]
```

---

## 4. Danh mục User Stories & Tiêu chí nghiệm thu (Acceptance Criteria)

> **Ký hiệu trạng thái so với bản code v1 hiện tại:**
> - `Đã có` — Đã chạy trên APK & Emulator hiện tại.
> - `Cần nâng cấp` — Đã có khung cơ bản nhưng cần bổ sung tính năng/UX theo spec mới.
> - `Cần xây mới` — Chưa có trong bản v1, ưu tiên triển khai ở Sprint tiếp theo.

### Epic 1 — Onboarding & Trải nghiệm lần đầu

| ID | Ưu tiên | User Story | Tiêu chí nghiệm thu (Acceptance Criteria) | Trạng thái |
| :--- | :---: | :--- | :--- | :---: |
| **US-01** | **P0** | Là người dùng mới, tôi muốn chọn nhanh các ví/ngân hàng mình đang dùng ngay lần đầu mở app để không phải tự tạo lại từ đầu. | Màn hình Onboarding Bước 1 cho tick chọn nhiều ví phổ biến tại VN; các ví ngân hàng tự gắn đúng `linkedPackageName`; chỉ lưu các ví người dùng chọn (tối thiểu 1 ví). | `Cần xây mới` |
| **US-02** | **P0** | Là người dùng mới, tôi muốn nhập nhanh số dư ban đầu của từng ví trong Onboarding (hoặc bỏ qua) để tổng tài sản trên Dashboard đúng ngay lập tức. | Bước 2 hiển thị danh sách ví vừa chọn với ô nhập tiền có định dạng dấu chấm hàng nghìn; nút "Bỏ qua" giữ mặc định `0đ`. | `Cần xây mới` |
| **US-03** | **P0** | Là người dùng mới, tôi muốn được hướng dẫn bật quyền đọc thông báo ngân hàng một cách dễ hiểu (kể cả lưu ý Android 13+) hoặc chọn để sau. | Bước 3 giải thích rõ tính riêng tư offline, có nút mở thẳng `ACTION_NOTIFICATION_LISTENER_SETTINGS`, hiển thị trạng thái đã cấp quyền real-time khi quay lại app, và nút "Để sau". | `Cần xây mới` |

### Epic 2 — Ghi giao dịch đa kênh (3 cửa vào cân bằng)

| ID | Ưu tiên | User Story | Tiêu chí nghiệm thu (Acceptance Criteria) | Trạng thái |
| :--- | :---: | :--- | :--- | :---: |
| **US-04** | **P0** | Là người dùng, tôi muốn bấm nút `+` để nhập giao dịch Thu/Chi/Chuyển ví với **bàn phím máy tính tích hợp (`+ - × ÷ 000 =`)** ngay trong màn hình nhập để tính nhanh khi chia tiền ăn hoặc cộng nhiều món. | Sheet nhập tay có cụm phím số + phép tính (`+`, `-`, `×`, `÷`, `000`, `C`, `=`) tính ra số VND nguyên chính xác; chọn danh mục dạng chip/lưới icon 1 chạm; hỗ trợ Hôm nay / Hôm qua / chọn ngày bất kỳ. | `Cần nâng cấp` |
| **US-05** | **P0** | Là người dùng đang vội, tôi muốn gõ 1 câu tiếng Việt tự nhiên (*"ăn phở 55k hôm qua"*, *"highlands 65k + bánh 35k vcb"*) và lưu trong 1 chạm không cần mở nhiều menu. | Ô nhập nhanh ngay trên Dashboard (1 dòng gọn gàng) parse được tiền (`k`, `tr`, `củ`, `cành`, `rưỡi`, tổng `+`), ngày tương đối, ví, loại Thu/Chi/Chuyển ví; hiện preview rõ ràng trước khi bấm "Lưu ngay". | `Đã có` *(tối ưu 1 dòng)* |
| **US-06** | **P1** | Là người dùng, tôi muốn app tự nhớ thói quen phân loại của mình (ví dụ tôi hay gán *"Highlands"* vào *Cà phê* hoặc *Tiếp khách*) để lần sau gợi ý chính xác hơn. | Khi user lưu hoặc chỉnh sửa danh mục cho một ghi chú/cửa hàng, hệ thống cập nhật bảng `keyword_rules` và ưu tiên luật người dùng hơn từ điển mặc định. | `Đã có` |
| **US-07** | **P1** | Là người dùng đi siêu thị/cửa hàng tiện lợi, tôi muốn tùy chọn tách 1 giao dịch thành nhiều món hàng (`TransactionItem`) để xem lại chi tiết hóa đơn khi cần. | Trong Sheet nhập Chi tiêu có mục mở rộng thêm/xóa từng món (tên món + đơn giá), tự gợi ý tổng số tiền giao dịch và hiển thị badge số món ngoài danh sách. | `Đã có` |
| **US-08** | **P0** | Là người dùng, tôi muốn xem lịch sử giao dịch nhóm theo từng ngày, tìm kiếm theo từ khóa và lọc theo Loại / Ví / Danh mục, đồng thời sửa hoặc xóa giao dịch sai. | Danh sách cuộn mượt (`LazyColumn`), header mỗi ngày hiện tổng Thu/Chi trong ngày; hỗ trợ lọc kết hợp Tìm kiếm + Loại + Ví + Danh mục; chạm vào giao dịch để sửa hoặc xóa (có xác nhận hoặc Hoàn tác). | `Cần nâng cấp` *(thêm lọc danh mục & xác nhận xóa)* |

### Epic 3 — Tự động bắt biến động số dư ngân hàng VN

| ID | Ưu tiên | User Story | Tiêu chí nghiệm thu (Acceptance Criteria) | Trạng thái |
| :--- | :---: | :--- | :--- | :---: |
| **US-09** | **P0** | Là người dùng nhiều ngân hàng VN, tôi muốn app tự động bắt thông báo biến động số dư của 10 ngân hàng/ví phổ biến (VCB, TCB, MB, BIDV, VietinBank, ACB, TPBank, VPBank, MoMo, ZaloPay) khi chạy ngầm. | `BankNotificationListenerService` tách đúng số tiền giao dịch (không nhầm với số dư còn lại), đúng chiều Thu/Chi, tự khớp ví qua `linkedPackageName` và gợi ý danh mục. | `Đã có` |
| **US-10** | **P0** | Là người dùng, tôi muốn app chặn sạch thông báo quảng cáo khuyến mãi, mã OTP và thông báo bắn trùng để Hộp thư không bị rác. | Chặn toàn bộ thông báo OTP/bảo mật, khuyến mãi (*ưu đãi, hoàn ngay, voucher, mở thẻ...*); lọc trùng theo SHA-256 hash trong khung 15 giây. | `Đã có` |
| **US-11** | **P0** | Là người dùng, tôi muốn duyệt thông báo ngân hàng trong **Hộp thư chờ duyệt** chỉ với 1 chạm (hoặc chuyển nhanh thành *Chuyển khoản nội bộ* nếu tôi tự chuyển tiền giữa 2 ví của mình). | Mỗi thẻ trong Hộp thư cho đổi nhanh Chi / Thu / Nội bộ, chọn Ví nguồn/đích, Danh mục và bấm "Duyệt & Lưu" hoặc "Bỏ qua"; icon Tab Hộp thư hiện badge số lượng đang chờ. | `Đã có` |
| **US-12** | **P1** | Là người dùng/developer, tôi muốn có trình **Giả lập thông báo & Nhật ký Debug** ngay trong app để dán thử mẫu tin ngân hàng thật trên máy mình và kiểm tra lý do một tin bị nhận hay bỏ qua. | Sheet Giả lập có sẵn mẫu của 10 ngân hàng + nút thử tin QC/OTP; Nhật ký lưu 60 sự kiện gần nhất ngay trên máy và có nút xóa sạch log. | `Đã có` |

### Epic 4 — Trạng thái Hôm nay (Home), Tổng quan (Overall) & Ngân sách

| ID | Ưu tiên | User Story | Tiêu chí nghiệm thu (Acceptance Criteria) | Trạng thái |
| :--- | :---: | :--- | :--- | :---: |
| **US-12B** | **P0** | Là người dùng mở app trong ngày, tôi muốn màn hình **Hôm nay (Home)** hiển thị gọn gàng Chi tiêu hôm nay, **thanh hạn mức chi tiêu mục tiêu/ngày** (tính từ ngân sách tháng chia số ngày còn lại), thanh nhập nhanh tối giản (không chip gợi ý) và danh sách giao dịch phát sinh hôm nay. | Home chỉ tập trung trạng thái ngày hiện tại; thanh tiến độ đổi màu Xanh/Vàng/Đỏ theo mục tiêu ngày (hoặc gợi ý chạm để đặt ngân sách tháng nếu chưa đặt); nút Chuông góc trên hiện badge số thông báo ngân hàng chưa duyệt. | `Đã có` |
| **US-13A** | **P0** | Là người dùng muốn xem bức tranh chi tiêu dài hơn, tôi muốn vào riêng màn **Tổng quan (Overall)** để chuyển nhanh giữa **Theo tuần** và **Theo tháng**, thấy ngay Dòng tiền ròng, Tổng thu và Tổng chi của kỳ. | Segmented toggle `[ Theo tuần | Theo tháng ]` trên tab riêng **Tổng quan**; Hero Card hiển thị Dòng tiền ròng, Tổng thu, Tổng chi và tổng số giao dịch của kỳ. | `Đã có` |
| **US-13B** | **P0** | Là người dùng ở chế độ Tháng của màn Tổng quan, tôi muốn thấy **Lịch dòng tiền (Calendar)** với số tiền biến động rút gọn hiển thị dưới từng ngày (và chạm vào dòng Tháng để đóng/mở gọn). | Calendar 7 cột (T2–CN); mỗi ô ngày hiện số rút gọn không vỡ dòng (`-55k`, `+18tr`); ngày hôm nay và ngày đang chọn được đánh dấu rõ ràng. | `Đã có` |
| **US-13C** | **P0** | Là người dùng, khi chạm vào một ngày bất kỳ trên Lịch tháng (hoặc một cột ngày ở chế độ Tuần), tôi muốn app truy vấn SQLite ra toàn bộ giao dịch của ngày đó ngay bên dưới. | Truy vấn indexed SQL (`transactionTimeMillis >= dayStart AND < dayEnd`) qua Room `Flow`; hiện tổng Thu/Chi trong ngày, danh sách giao dịch ngày đó và nút `+ Thêm` mở sẵn Sheet nhập với đúng ngày đã chọn. | `Đã có` |
| **US-14** | **P1** | Là người dùng, khi thấy một danh mục chiếm tỷ trọng cao trên biểu đồ Donut, tôi muốn bấm trực tiếp vào danh mục đó để xem danh sách các khoản chi cụ thể. | Chạm vào dòng chú thích danh mục trên biểu đồ Donut sẽ chuyển sang Tab Giao dịch đã lọc sẵn theo danh mục đó. | `Đã có` |
| **US-15** | **P0** | Là người dùng, tôi muốn đặt hạn mức ngân sách theo tháng cho từng danh mục chi tiêu và nhận cảnh báo màu trực quan khi sắp vượt hoặc đã vượt hạn mức. | Thanh tiến độ đổi màu Xanh (`<80%`), Vàng cảnh báo (`80%–100%`), Đỏ vượt mức (`>100%`), hiển thị chính xác số tiền còn lại hoặc số tiền vượt. | `Đã có` |
| **US-16** | **P2** | Là người dùng, tôi muốn tự thêm hoặc xóa các danh mục Thu/Chi riêng (với icon và màu sắc tùy chọn) ngoài bộ mặc định. | Trong Cài đặt có trình quản lý danh mục riêng theo 2 nhóm Chi tiêu / Thu nhập; bảo vệ danh mục mặc định không bị xóa nhầm. | `Đã có` |

### Epic 5 — Quản lý Ví & Đối soát số dư

| ID | Ưu tiên | User Story | Tiêu chí nghiệm thu (Acceptance Criteria) | Trạng thái |
| :--- | :---: | :--- | :--- | :---: |
| **US-17** | **P0** | Là người dùng, tôi muốn quản lý nhiều ví (Tiền mặt, Ngân hàng, Ví điện tử, Thẻ tín dụng) và thấy số dư biến động tự động theo từng giao dịch. | Số dư mỗi ví = `initialBalance + tổng Thu + tổng Chuyển đến - tổng Chi - tổng Chuyển đi`; chuyển tiền nội bộ không làm thay đổi Tổng tài sản và Thu/Chi tháng. | `Đã có` |
| **US-18** | **P1** | Là người dùng hay quên ghi chi tiêu vặt, tôi muốn bấm **"Đối soát số dư"** trên 1 ví và nhập con số thực tế đang thấy trong app ngân hàng để app tự cân bằng lại sổ sách. | Nút "Đối soát số dư" trong màn hình sửa Ví nhận số dư thực tế, hiển thị khoản chênh lệch (+/-) và tạo 1 giao dịch điều chỉnh tự động để số dư khớp tuyệt đối. | `Cần xây mới` |

### Epic 6 — Cài đặt, Sao lưu & Sẵn sàng đồng bộ Backend

| ID | Ưu tiên | User Story | Tiêu chí nghiệm thu (Acceptance Criteria) | Trạng thái |
| :--- | :---: | :--- | :--- | :---: |
| **US-19** | **P1** | Là người dùng, tôi muốn chuyển đổi linh hoạt giữa giao diện Sáng / Tối / Theo hệ thống với bảng màu đồng bộ, dễ nhìn vào ban đêm. | Đổi Theme áp dụng tức thì toàn app (kể cả Bottom Bar, Dialog, Bottom Sheet) và lưu bền vững qua DataStore. | `Cần nâng cấp` *(sửa màu Bottom Bar)* |
| **US-20** | **P1** | Là người dùng dùng app Offline, tôi muốn xuất toàn bộ dữ liệu ra file JSON để sao lưu (lên Drive/máy tính) và khôi phục lại khi đổi điện thoại. | Dùng Storage Access Framework (không cần quyền truy cập bộ nhớ rộng); khôi phục trong 1 Room transaction đảm bảo toàn vẹn dữ liệu. | `Đã có` |
| **US-21** | **P2** | *(Roadmap Phase sau)* Là người dùng dùng cả Web và Android, tôi muốn tùy chọn đăng nhập tài khoản PocketBuddy để đồng bộ dữ liệu hai chiều với Backend `.NET 10`. | Bổ sung trường `syncUuid`, `updatedAt`, `isDeleted` vào các entity Room ở migration v2 và kết nối REST API JWT khi `PocketBuddy.Api` sẵn sàng. | `Roadmap Phase 2` |

---

## 5. Đề xuất Sprint nâng cấp giao diện & UX ngay sau khi chốt Spec

Dựa trên bảng phân tích chênh lệch (Gap Analysis) giữa bản v1 hiện có trên Emulator và bộ User Stories ở trên, **5 hạng mục ưu tiên cao nhất** cho đợt nâng cấp kế tiếp là:

1. **Xây Onboarding Wizard 3 bước (`US-01` → `US-03`):** Chọn ví/ngân hàng VN → Nhập số dư ban đầu → Bật bắt thông báo ngân hàng (chỉ hiện lần đầu cài app, có thể mở lại từ Cài đặt để test).
2. **Nâng cấp Sheet nhập giao dịch với Bàn phím máy tính tài chính (`US-04`):** Tích hợp cụm phím số + `+ - × ÷ 000 =` ngay trong bottom sheet để nhập & chia tiền cực nhanh bằng 1 tay.
3. **Hoàn thiện UI Polish & Tương tác biểu đồ (`US-05`, `US-08`, `US-14`, `US-19`):**
   - Sửa màu Bottom Navigation Bar hết ám tím M3, đồng bộ nền Cream/Surface + viền mảnh.
   - Gọn hóa ô Quick-Add còn 1 dòng sắc nét.
   - Bấm vào danh mục trên biểu đồ Donut ở Dashboard → nhảy thẳng sang Tab Giao dịch lọc sẵn danh mục đó.
   - Thêm hộp thoại xác nhận trước khi xóa giao dịch.
4. **Thêm tính năng Đối soát số dư ví (`US-18`):** Cho phép nhập số dư thực tế của ví để app tự cân bằng chênh lệch trong 1 chạm.
5. **Chuẩn bị trường Sync-ready (`US-21`):** Quy ước sẵn `syncUuid` cho phase kết nối `PocketBuddy.Api` cùng đồng đội.
