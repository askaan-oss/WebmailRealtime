# Lộ trình làm giao diện MVP — Dự án WebmailRealtime (TV3 - Frontend)

Tài liệu này tổng hợp cấu trúc thư mục, lộ trình triển khai từng giai đoạn và hợp đồng giao tiếp API dành cho **Thành viên 3 (TV3 - Frontend UI & Client Logic)**.

---

## 1. Cấu trúc thư mục sở hữu (`src/main/webapp/`)

Hiển thị dưới mục **Web Pages** trên Apache NetBeans 32. Để tránh xung đột mã nguồn (Git conflict), TV3 chỉ tạo và chỉnh sửa file trong thư mục này.

```text
src/main/webapp/                # [TV3 - Frontend] Giao diện người dùng & Client JS
├── login.html                  # Trang Đăng nhập & Đăng ký
├── index.html                  # Trang Webmail chính (3 cột + Modal Soạn thư + Toast)
├── WEB-INF/
│   └── web.xml                 # Cấu hình triển khai Java EE 8 (tùy chọn)
└── assets/
    ├── css/
    │   └── style.css           # Tùy chỉnh giao diện & trạng thái thư chưa đọc
    └── js/
        ├── api.js              # Gọi REST API (/api/login, /api/emails, /api/send...)
        ├── websocket.js        # Kết nối /ws, Auto-Reconnect, Ping/Pong 30s
        └── app.js              # Điều khiển DOM, render danh sách thư & bật Popup Toast
```

* **Công nghệ sử dụng:** HTML5, CSS3, Bootstrap 5, Vanilla JavaScript (ES6 Fetch API & Native WebSocket).

---

## 2. Lộ trình triển khai 5 giai đoạn

### Giai đoạn 1: Khởi tạo & Chuẩn bị nhánh Git
- [ ] Tạo và chuyển sang nhánh `feat/frontend-ui` từ nhánh gốc `main`.
- [ ] Tạo đầy đủ cây thư mục `assets/css/` và `assets/js/` bên trong `src/main/webapp/`.

### Giai đoạn 2: Dựng khung giao diện tĩnh (Nhịp 2 — Đợt 1)
- [ ] **Trang Đăng nhập & Đăng ký (`login.html`):**
  - Thiết kế form chuyển đổi linh hoạt giữa Đăng nhập và Đăng ký.
  - Ghi chú sẵn 2 tài khoản mẫu để tiện kiểm thử (`user1@webmail.com` và `user2@webmail.com`, mật khẩu `123456`).
- [ ] **Trang Webmail chính (`index.html`):**
  - Bố cục 3 cột chuẩn Gmail: Menu điều hướng (`inbox`, `sent`, `trash`), Danh sách thư, và Khung đọc chi tiết.
  - Tích hợp **Modal Soạn thư** (`recipientEmail`, `subject`, `body`).
  - Đặt sẵn khung **Popup Toast** ở góc màn hình để hiển thị thông báo đẩy.
- [ ] **Định dạng CSS (`assets/css/style.css`):**
  - Căn chỉnh bố cục toàn màn hình (100% chiều cao khung nhìn).
  - Tùy chỉnh trạng thái trực quan: thư **chưa đọc** phải được in đậm.

### Giai đoạn 3: Lập trình Logic cơ bản & Test độc lập bằng dữ liệu giả
Chưa cần chờ Backend (TV1, TV2) hoàn thành, TV3 có thể test toàn bộ luồng tương tác trước:
- [ ] **Tạo tầng giao tiếp API (`assets/js/api.js`):**
  - Khai báo tạm mảng dữ liệu giả `MOCK_EMAILS` trong `api.js` để test giao diện ngay trên trình duyệt.
  - Viết các hàm gọi `fetch()` theo đúng hợp đồng JSON dùng chung (xem Mục 3).
- [ ] **Xử lý hiển thị DOM (`assets/js/app.js`):**
  - Render danh sách thư ra cột giữa, bắt sự kiện click để hiển thị chi tiết thư sang cột phải.
  - Bắt sự kiện chuyển thư mục, submit form soạn thư, gắn sao (`star`), đánh dấu đã đọc (`read`) và xóa thư (`delete`).

### Giai đoạn 4: Tích hợp Real-time WebSocket (Nhịp 3 — Đợt 2)
Hoàn thiện tính năng cốt lõi của MVP: nhận thông báo đẩy tức thì mà không cần tải lại trang (F5).
- [ ] **Viết `assets/js/websocket.js`:**
  - Khởi tạo kết nối `new WebSocket("ws://localhost:8080/WebmailRealtime/ws")`.
  - Cài đặt cơ chế tự động kết nối lại (`Auto-Reconnect`) nếu mất mạng hoặc server khởi động lại.
  - Cài đặt bộ đếm thời gian gửi gói tin `Ping` mỗi 30 giây/lần để giữ kết nối sống.
- [ ] **Xử lý sự kiện nhận thư mới trong `app.js`:**
  - Lắng nghe gói tin JSON loại `NEW_EMAIL` từ server đẩy xuống.
  - Kích hoạt hiệu ứng **Popup Toast** hiển thị người gửi/tiêu đề và tự động chèn thư mới vào danh sách hộp thư đến.
- [ ] **Kiểm thử độc lập Toast:**
  - Mở trình duyệt (F12 Console) và gọi thủ công hàm nhận thông báo với một object JSON mẫu để chắc chắn Toast trượt lên đúng thiết kế và cập nhật đúng DOM.

### Giai đoạn 5: Ghép nối API thật & Kiểm thử tích hợp (Integration Test)
- [ ] Gỡ bỏ dữ liệu giả `MOCK_EMAILS` trong `api.js`, chuyển sang gọi API thật của TV2.
- [ ] Tạo Pull Request để gộp nhánh `feat/frontend-ui` vào nhánh `main`.
- [ ] **Nghiệm thu MVP cùng toàn nhóm:**
  - Mở song song 2 cửa sổ trình duyệt: cửa sổ thường đăng nhập `user1`, cửa sổ ẩn danh đăng nhập `user2`.
  - Gửi thư từ cửa sổ 1 và xác nhận cửa sổ 2 bật **Popup Toast** đồng thời cập nhật hộp thư đến ngay lập tức mà không cần tải lại trang.

---

## 3. Hợp đồng giao tiếp API & WebSocket dùng chung

1. **Đăng nhập (`POST /api/login`):**
   - Request: `{"email": "user1@webmail.com", "password": "123456"}`
   - Response: `{"status": "success", "user": {"id": 1, "fullName": "Nguyen Van A", "email": "user1@webmail.com"}}`
2. **Lấy danh sách thư (`GET /api/emails?type=inbox|sent|trash`):**
   - Response: `[{"id": 10, "senderName": "...", "senderEmail": "...", "subject": "...", "body": "...", "isRead": false, "isStarred": false, "sentAt": "2026-12-09 15:30:00"}]`
3. **Gửi thư mới (`POST /api/send`):**
   - Request: `{"recipientEmail": "user2@webmail.com", "subject": "Tieu de", "body": "Noi dung thu"}`
   - Response: `{"status": "success", "message": "Đã gửi thư"}`
4. **Cập nhật trạng thái thư (`POST /api/read`):**
   - Request: `{"emailId": 10, "action": "read|star|delete"}`
   - Response: `{"status": "success"}`
5. **Thông báo đẩy WebSocket (`ws://localhost:8080/WebmailRealtime/ws`):**
   - Server Push JSON: `{"type": "NEW_EMAIL", "emailId": 105, "senderName": "...", "senderEmail": "...", "subject": "...", "preview": "...", "timestamp": "..."}`