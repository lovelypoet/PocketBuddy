# PRD — PocketBuddy Android

> **Sản phẩm:** PocketBuddy Android (`com.pocketbuddy.android`)
> **Giai đoạn hiện tại:** Giai đoạn 1 — Ứng dụng Android Offline-first (Sync-ready với `PocketBuddy.Api` & `pocketbuddy-web`)
> **Chi tiết User Stories & Mermaid Flows:** Xem thêm [docs/product/user-stories-and-flows.md](../../docs/product/user-stories-and-flows.md)

---

## 1. Mục tiêu sản phẩm (What & Why)
Xây dựng ứng dụng Android quản lý thu chi cá nhân tốc độ cao cho người dùng tại Việt Nam, giải quyết 4 vấn đề cốt lõi:
1. **Ghi chi tiêu chậm dẫn đến bỏ dở:** Đảm bảo quy tắc **≤ 5 giây / giao dịch** qua 3 cửa nhập liệu cân bằng (Nút `+` có bàn phím tính nhanh · Thanh nhập câu tiếng Việt tự nhiên Offline · Duyệt biến động ngân hàng 1 chạm).
2. **Tiền nằm rải rác nhiều ngân hàng & ví điện tử:** Quản lý tập trung Tiền mặt + ngân hàng VN (VCB, TCB, MB, BIDV, VietinBank, ACB, TPBank, VPBank) + MoMo/ZaloPay, xử lý đúng **Chuyển khoản nội bộ** không làm sai lệch Thu/Chi tháng.
3. **Khó biết hôm nay còn được tiêu bao nhiêu & ngày nào tiêu lố:** Tách rõ màn **Hôm nay (Home)** theo trạng thái ngày + mục tiêu chi tiêu/ngày và màn **Tổng quan (Overall)** theo Tuần (7 cột) & Tháng (Calendar + truy vấn chi tiết theo ngày).
4. **Quyền riêng tư tài chính:** 100% dữ liệu lưu cục bộ trên máy (Room SQLite), không ép đăng nhập, không gửi tin nhắn ngân hàng lên server bên ngoài.

---

## 2. Chân dung người dùng (Target Persona)
- **Người dùng chính:** Sinh viên năm cuối / người đi làm trẻ tại Việt Nam (20–30 tuổi), sử dụng điện thoại Android.
- **Tần suất sử dụng:** Mở app 3–6 lần/ngày để ghi nhanh khoản chi nhỏ hoặc duyệt biến động số dư; xem Tổng quan 1–2 lần/tuần và cuối tháng.

---

## 3. Phạm vi tính năng Giai đoạn 1 (In-Scope)

| Nhóm | Tính năng cốt lõi | Trạng thái |
| :--- | :--- | :---: |
| **Onboarding** | Wizard MVP 5 bước cùng linh vật PocketFrog: Welcome → Mục tiêu tài chính → Hồ sơ & Tiền tệ chính (biệt danh + ngày chu kỳ) → Tạo ví đa tiền tệ → Sẵn sàng & Ghi giao dịch đầu tiên (có nút Bỏ qua) | Đã có |
| **Màn Hôm nay (Home)** | Trạng thái chi/thu hôm nay + Tổng ví + Thanh mục tiêu chi tiêu/ngày + Banner ngân hàng + Ô nhập nhanh tối giản (không chip gợi ý) + Danh sách giao dịch hôm nay | Đã có |
| **Màn Tổng quan (Overall)** | Chuyển `[ Theo tuần \| Theo tháng ]`, Dòng tiền ròng, Calendar 7 cột (bấm ngày query SQLite chi tiết + nút `+ Thêm`), Biểu đồ cột 7 ngày Tuần, Biểu đồ Donut chạm lọc danh mục | Đã có |
| **Giao dịch (Transactions)** | Danh sách nhóm theo ngày, tìm kiếm & lọc đa chiều (Loại / Ví / Danh mục), Sheet nhập/sửa Thu/Chi/Chuyển ví, **tách món hóa đơn (`TransactionItem`)**, **Bàn phím máy tính tài chính (`+ - × ÷ 000 =`)**, xác nhận xóa | Đang hoàn thiện |
| **Ngân sách (Budgets)** | Hạn mức theo tháng & danh mục chi tiêu, cảnh báo 3 mức (Xanh `<80%`, Vàng `80–100%`, Đỏ `>100%`), liên thông tính mục tiêu/ngày cho Home | Đã có |
| **Ví (Accounts)** | Quản lý nhiều ví, liên kết package app ngân hàng, **Đối soát số dư thực tế (Reconcile)** | Đang hoàn thiện |
| **Hộp thư ngân hàng (Inbox)** | Icon Chuông có badge đỏ góc trên, `NotificationListenerService` cho 10 ngân hàng/ví VN, chặn quảng cáo/OTP, chống trùng 15s, duyệt 1 chạm (Chi/Thu/Nội bộ), Trình giả lập test & Nhật ký Debug 60 dòng | Đã có |
| **Cài đặt & An toàn dữ liệu** | Sáng/Tối/Theo hệ thống, Quản lý danh mục riêng, Sao lưu & Khôi phục JSON offline qua Android SAF | Đã có |

---

## 4. Ngoài phạm vi Giai đoạn 1 (Out-of-Scope → Giai đoạn 2)
- Đăng nhập / Đồng bộ cloud 2 chiều với `PocketBuddy.Api` (.NET 10 + SQL Server) & `pocketbuddy-web` (nhưng thiết kế data model sẵn sàng sync).
- Quét ảnh hóa đơn OCR bằng LLM / Cloud AI.
- Giao dịch định kỳ tự động & Home Screen Widget (Jetpack Glance).
- Quỹ chung cho cặp đôi / gia đình.

---

## 5. Chỉ số thành công (Success Criteria)
- **Tốc độ nhập liệu:** ≤ 5 giây cho 1 giao dịch phổ thông.
- **Độ chính xác Parser:** ≥ 95% trên bộ test câu tiếng Việt tự nhiên và 100% mẫu chuẩn của 10 ngân hàng/ví VN (0% nhận nhầm tin OTP/quảng cáo mẫu).
- **Chất lượng kỹ thuật (theo PM Launch Tracker):** Unit test coverage phần Domain/Parser ≥ 70%, 0 lỗi Critical/Major trước khi UAT, cold start < 2 giây, không crash trên Android 8–17.
