# RULES — Quy tắc lập trình & Các điều AI tuyệt đối không được làm

> File này là hàng rào kỷ luật bắt buộc cho cả team và mọi AI agent khi làm việc trên `PocketBuddy Android`.

---

## 1. Quy tắc Git & Làm việc nhóm trên Repo chung `lovelypoet/PocketBuddy`
1. **KHÔNG BAO GIỜ** sửa trực tiếp trên nhánh `main` và **KHÔNG BAO GIỜ** tự ý `git push --force` hoặc merge vào `main` khi chưa có xác nhận.
2. **KHÔNG BAO GIỜ** sửa file trong `backend/` hoặc `frontend/pocketbuddy-web/` của đồng đội khi đang làm task Android (trừ khi người dùng yêu cầu rõ ràng).
3. Mỗi tính năng/màn hình lớn tách nhánh riêng từ `feat/android-app` (VD: `feat/android-overall-screen`, `feat/android-onboarding`, `feat/android-calculator-sheet`).
4. **Cấu hình 2 tài khoản GitHub trên máy Windows:** Repo `PocketBuddy` dùng riêng `https://phambao0508@github.com/lovelypoet/PocketBuddy.git` và `credential.https://github.com.username = phambao0508` ở mức `--local` — **TUYỆT ĐỐI KHÔNG** sửa `--global` hay xóa credential tài khoản công ty `asc-phambao0508`.
5. **KHÔNG BAO GIỜ** commit file sinh tự động / bí mật: `local.properties`, `.env`, `.gradle/`, `**/build/`, `*.apk`, `*.aab`, `*.jks`, `*.keystore`.

---

## 2. Quy tắc kiến trúc & Code Android (Kotlin / Compose / Room)
1. **Tiền tệ luôn dùng kiểu `Long` (đơn vị minor-unit theo `CurrencyConfig`, VD VND 0 số thập phân, EUR/USD/GBP 2 số thập phân):** Tuyệt đối không dùng `Float` hoặc `Double` để lưu hay cộng trừ số tiền giao dịch/số dư.
2. **Chuyển khoản nội bộ (`TRANSFER`) không bao giờ được cộng vào Tổng Thu hoặc Tổng Chi tháng/tuần/ngày.**
3. **Danh sách dài luôn dùng `LazyColumn` với stable `key` (`key = { "tx_${it.transaction.id}" }`):** Không dùng `Column` + `verticalScroll` cho danh sách giao dịch/log không giới hạn, không dùng index làm key.
4. **Parser phải thuần JVM Kotlin (không phụ thuộc `android.*`):** Toàn bộ `VietnameseQuickAddParser`, `VietnameseBankNotificationParser`, `FormatUtils` phải chạy được bằng `./gradlew testDebugUnitTest` trong vài trăm mili-giây.
5. **Thông báo ngân hàng phải luôn đi qua Hộp thư chờ duyệt (`PendingNotification`):**
   - Bắt buộc qua bộ lọc OTP & Quảng cáo + chống trùng lặp (`dedupHash` trong cửa sổ 15 giây).
   - Không bao giờ tự động ghi thẳng vào bảng `transactions` mà chưa qua người dùng duyệt.
   - Không bao giờ nhầm số dư còn lại (`So du:` / `SD:`) thành số tiền giao dịch; luôn dùng `[ \t]` (horizontal whitespace) trong regex loại trừ số dư để không ăn xuyên qua dấu xuống dòng `\n`.
6. **UI & Accessibility:**
   - Mọi touch target ≥ `48dp`.
   - Không thêm chip gợi ý từ khóa vào ô Nhập nhanh trên màn `Hôm nay` (giữ đúng yêu cầu tối giản).
   - Không dùng màu nền tím nhạt mặc định của Material 3 cho `NavigationBar` — phải ép `containerColor = MaterialTheme.colorScheme.surface` + `tonalElevation = 0.dp`.
   - Mọi `ModalBottomSheet` phải đặt `containerColor = MaterialTheme.colorScheme.surface` và tách Sticky Header / Sticky Footer khi có nội dung cuộn.
   - Không hiển thị tính năng đọc thông báo ngân hàng như "liên kết tài khoản ngân hàng" — mặc định luôn TẮT, tách công tắc `Switch` khỏi danh sách ngân hàng và ẩn hoàn toàn với loại ví `Tiền mặt`.
   - **Quy trình kiểm duyệt UI 2 vai (Builder + Codex CLI Judge):** Với các màn hình UI trọng tâm, Antigravity build & chụp ảnh thật từ Emulator rồi chạy `codex exec --sandbox read-only --ephemeral -i <screenshots...>` để Codex chấm điểm độc lập và tinh chỉnh tối đa 2 vòng trước khi bàn giao.

---

## 3. Quy tắc Môi trường Emulator & Build (Windows)
1. Toàn bộ Android SDK & AVD đặt ở ổ D (`D:\Android\Sdk`, `D:\Android\avd`) — không cài thêm ảnh hệ thống nặng vào ổ C.
2. Khi AI chạy emulator nền `-no-window` để chụp ảnh kiểm tra giao diện: **BẮT BUỘC** dùng cờ `-no-snapshot` để không làm hỏng quick-boot snapshot khi người dùng mở cửa sổ GUI bằng `D:\Android\Mo-May-Ao-PocketBuddy.bat`, và **BẮT BUỘC** tắt sạch tiến trình (`adb emu kill`) trước khi trả kết quả để không giữ khóa `.lock` trên AVD.
3. Giữ `showDeviceFrame = no` và `hw.gpu.enabled = yes` (`angle_indirect`) cho `PocketBuddy_Pixel` để tránh lỗi `UpdateLayeredWindowIndirect failed` trên Windows/AMD Radeon.

---

## 4. Những điều AI TUYỆT ĐỐI KHÔNG ĐƯỢC LÀM
- ❌ **Không tự đoán và thay đổi thiết kế màn hình ngược với `PRD.md` / `DESIGN.md` / `user-stories-and-flows.md`** — nếu thiếu thông tin, phải hỏi trước.
- ❌ **Không báo "đã xong" khi chưa chạy `./gradlew testDebugUnitTest assembleDebug` thành công (exit code 0, 0 test fail)**; với thay đổi UI quan trọng, phải chụp ảnh thực tế trên Emulator và tự soi bằng mắt trước khi bàn giao.
- ❌ **Không hardcode API key, mật khẩu, thông tin ngân hàng thật của người dùng** vào mã nguồn hay log release.
- ❌ **Không gửi dữ liệu giao dịch hoặc nội dung thông báo ngân hàng ra mạng** ở Giai đoạn 1 (Offline-first tuyệt đối).
- ❌ **Không bỏ qua bước cập nhật `TASKS.md` và `PROGRESS.md`** sau mỗi milestone hoặc mỗi lần sửa bug.

---

## 5. Cổng kiểm duyệt bắt buộc (AI Code Review Checklist — theo `PM - WEBSITE TẠO MỌI TEMPLATE.xlsx`)
Trước khi merge bất kỳ nhánh tính năng nào hoặc chuyển từ Coding → Testing, bắt buộc rà soát đủ 7 mục:
1. **Logic vs Spec:** Hành vi khớp 100% với User Story & Acceptance Criteria trong `PRD.md` và `user-stories-and-flows.md`?
2. **Security Audit:** Có lỗ hổng SQL injection (Room luôn dùng bind parameter), rò rỉ PII vào logcat, lộ secret/keystore, hay lọt thông báo OTP/quảng cáo?
3. **Edge Cases & Error Handling:** Đã xử lý số tiền `0`/rỗng, chuỗi có dấu & không dấu, chuyển khoản cùng 1 ví, ví cuối cùng không cho xóa, ngân sách chưa thiết lập, file JSON backup lỗi định dạng?
4. **Performance:** Có query lặp N+1 trong vòng lặp, recomposition dư thừa, thiếu index trên cột query thời gian, hay rò rỉ `CoroutineScope` trong `NotificationListenerService`?
5. **Readability & Convention:** Đặt tên file/class/hàm nhất quán, không còn file chết/code thừa, 0 cảnh báo deprecation?
6. **End-to-End Manual Test:** Đã chạy kiểm thử thực tế full luồng trên Emulator / thiết bị Android thật (Honor)?
7. **Sign-off:** Cập nhật trạng thái trong `TASKS.md` & `PROGRESS.md` (và đồng bộ sang file Excel PM nếu cần).
