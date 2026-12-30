# TÀI LIỆU KỸ THUẬT HOÀN CHỈNH — DỰ ÁN PURRCHAT (WEBMAILREALTIME)

> **Trạng thái:** Đã triển khai hoàn chỉnh Full-Stack trên nhánh `main` (`https://github.com/askaan-oss/WebmailRealtime`), đã tích hợp gói nâng cấp Đề tài 9 (Phân quyền, Kênh nhóm chuẩn 3NF), tính năng Đính kèm Tệp/Ảnh (25MB/60MB) và cấu hình Deploy Docker + MySQL lên Railway.

---

## 1. Tổng quan Kiến trúc & Công nghệ

- **Tên ứng dụng hiển thị:** PurrChat (Repository & Maven Artifact: `WebmailRealtime`).
- **Backend:** Java EE 8 (Target JDK 17), chạy trên Apache Tomcat 9.
  - HTTP REST API: `javax.servlet-api` 4.0.1 (`@WebServlet`, `@MultipartConfig`, `HttpSession`).
  - Real-time Full-Duplex: `javax.websocket-api` 1.1 (`@ServerEndpoint("/ws")`, `ServerEndpointConfig.Configurator`).
  - CSDL: MySQL 8 (`mysql-connector-j` 8.3.0), JDBC thuần với `PreparedStatement` và Transaction.
  - Bảo mật & JSON: `jbcrypt` 0.4 (băm mật khẩu BCrypt cost 10), `gson` 2.10.1.
- **Frontend:** HTML5, CSS3, Bootstrap 5.3, Bootstrap Icons, Vanilla JavaScript (ES6 `fetch` API, `FormData`, Native `WebSocket`).
- **Triển khai Cloud:** Multi-stage `Dockerfile` (`maven:3.9-eclipse-temurin-17` -> `tomcat:9.0-jdk17-temurin`, đóng gói `ROOT.war`) trên Railway kèm Railway MySQL và Volume lưu tệp.

### Kiến trúc phân tầng (Layered Architecture)
1. **Controller Layer (`com.webmail.controller`):** Tiếp nhận HTTP Request/Response JSON & Multipart, xác thực `HttpSession`, kiểm tra phân quyền `ADMIN`, quản lý vòng đời WebSocket (`/ws`) và tự khởi tạo CSDL (`DatabaseInitializer`).
2. **Service Layer (`com.webmail.service`):** Xử lý nghiệp vụ (`AuthService`, `EmailService`), điều phối lưu DB và kích hoạt đẩy thông báo Real-time qua `NotificationSender`.
3. **DAO Layer (`com.webmail.dao`):** Truy vấn MySQL an toàn (`UserDAOImpl`, `EmailDAOImpl`, `GroupDAOImpl`, `AttachmentDAOImpl`), gom truy vấn đính kèm tránh N+1 query, sử dụng Transaction khi lưu thư/tạo nhóm.
4. **Notification Layer (`com.webmail.notification`):** Tách biệt qua interface `NotificationSender`, cài đặt bởi `WebSocketNotificationSender` và `WebSocketSessionManager` (`ConcurrentHashMap<Integer, Set<Session>>` an toàn đa luồng).
5. **Model & Util (`com.webmail.model`, `com.webmail.util`):** `User`, `Email`, `EmailNotificationDTO`, `NotificationGroup`, `EmailAttachment`, `DBContext`, `PasswordUtil`, `JsonUtil`, `UploadUtil`.

---

## 2. Cơ sở dữ liệu MySQL Chuẩn 3NF (6 Bảng)

Tất cả các bảng đều dùng engine `InnoDB`, mã hóa `utf8mb4_unicode_ci`, tuân thủ khóa ngoại `ON DELETE CASCADE` và đạt chuẩn **3NF** (không phụ thuộc bắc cầu, tách quan hệ N–N qua bảng trung gian):

1. **`users`**: `id` (PK), `email` (UNIQUE), `password_hash` (BCrypt), `full_name`, `role ENUM('USER','ADMIN') DEFAULT 'USER'`, `created_at`.
2. **`emails`**: `id` (PK), `sender_id` (FK -> `users.id`), `subject`, `body`, `sent_at`.
3. **`email_recipients`**: `id` (PK), `email_id` (FK -> `emails.id`), `recipient_id` (FK -> `users.id`), `is_read`, `is_starred`, `is_deleted`. *(Tách riêng trạng thái đọc/sao/xóa theo từng người nhận — chuẩn 3NF).*
4. **`notification_groups`** *(Đề tài 9)*: `id` (PK), `name` (UNIQUE), `description`, `created_by` (FK -> `users.id`), `created_at`.
5. **`group_members`** *(Đề tài 9)*: `group_id` (FK), `user_id` (FK), `joined_at`, `PRIMARY KEY (group_id, user_id)` *(quan hệ N–N chuẩn 3NF)*.
6. **`email_attachments`**: `id` (PK), `email_id` (FK -> `emails.id`), `file_name` (tên gốc UTF-8), `stored_name` (tên UUID trên đĩa), `content_type`, `file_size`, `is_image`, `created_at`.

### Tài khoản mẫu mặc định (mật khẩu `123456`, đã xác thực jBCrypt)
- `user1@webmail.com` — **Nguyễn Văn A** — Quyền **`ADMIN`**
- `user2@webmail.com` — **Trần Thị B** — Quyền **`USER`**
- Kênh nhóm mẫu: **`General`** (gồm thành viên 1 và 2). Người dùng mới đăng ký tự động được thêm vào nhóm `General`.

---

## 3. Cơ chế WebSocket Real-time (Backend & Frontend)

### Phía Backend
- **`WebSocketConfigurator` (`com.webmail.controller`):** Kế thừa `ServerEndpointConfig.Configurator`, đọc `userId` từ `HttpSession` trong bước `modifyHandshake` và lưu vào `ServerEndpointConfig.getUserProperties()`.
- **`WebSocketEndpoint` (`@ServerEndpoint(value = "/ws", configurator = WebSocketConfigurator.class)`):**
  - `@OnOpen`: kiểm tra `userId` (đóng kết nối `VIOLATED_POLICY` nếu chưa đăng nhập), đăng ký `Session` vào `WebSocketSessionManager`.
  - `@OnMessage`: nhận `{"type":"PING"}` và phản hồi `{"type":"PONG"}` để giữ kết nối sống.
  - `@OnClose` & `@OnError`: xóa `Session` khỏi `ConcurrentHashMap`.
- **`WebSocketSessionManager` (`com.webmail.notification`):** Singleton lưu `ConcurrentHashMap<Integer, Set<Session>>` (hỗ trợ 1 user mở nhiều tab cùng lúc), đồng bộ `synchronized (session)` khi gửi để tránh lỗi ghi đồng thời.
- **`NotificationSender` & `WebSocketNotificationSender`:** Hỗ trợ 3 phương thức:
  1. `sendNewEmailNotification(int recipientUserId, EmailNotificationDTO)` — đẩy 1–1.
  2. `sendToGroup(List<Integer> recipientUserIds, EmailNotificationDTO)` — đẩy đồng thời tới tất cả thành viên nhóm đang online.
  3. `broadcast(EmailNotificationDTO)` — đẩy toàn hệ thống.

### Phía Frontend
- **`assets/js/websocket.js` (`WebmailSocketClient`):**
  - Tự động dựng URL `ws://<host>/WebmailRealtime/ws` (local NetBeans) hoặc `wss://<host>/ws` (Railway HTTPS `ROOT.war`).
  - **Heartbeat Ping/Pong 30s:** gửi `{"type":"PING"}` mỗi 30 giây khi socket đang `OPEN`.
  - **Auto-Reconnect:** tự động kết nối lại theo độ trễ tăng dần (3s -> 6s -> 12s -> tối đa 30s) nếu rớt mạng hoặc server restart.
- **`assets/js/app.js`:** Khi nhận JSON `{"type":"NEW_EMAIL", ...}` -> bật **Popup Toast** ở góc dưới-phải màn hình, tự cập nhật Hộp thư đến (kèm tệp/ảnh đính kèm nếu có) và tăng badge chưa đọc mà không cần tải lại trang (F5).

---

## 4. Danh sách đầy đủ REST API Endpoints

| Method & URL | Servlet | Phân quyền | Mô tả & Hợp đồng JSON |
| :--- | :--- | :---: | :--- |
| `POST /api/login` | `LoginServlet` | Public | Request: `{"email","password"}`. Xác thực BCrypt, tạo `HttpSession` (`user`, `userId`). Trả `{"status":"success","user":{"id","fullName","email","role"}}`. |
| `POST /api/register` | `RegisterServlet` | Public | Request: `{"fullName","email","password"}`. Băm mật khẩu BCrypt, tạo user quyền `USER` và thêm vào nhóm `General`. |
| `POST /api/logout` | `LogoutServlet` | Public | Hủy `HttpSession`. |
| `GET /api/emails?type=inbox\|sent\|trash` | `EmailListServlet` | Đã đăng nhập (`401`) | Trả danh sách email (kèm mảng `attachments`), sắp xếp mới nhất lên đầu. |
| `POST /api/send` | `SendEmailServlet` | Đã đăng nhập (`401`) | Hỗ trợ cả `application/json` và `multipart/form-data` (`recipientEmail`, `subject`, `body`, `files`, `images`). Lưu DB + lưu đĩa + đẩy WebSocket 1–1. |
| `POST /api/read` | `ReadEmailServlet` | Đã đăng nhập (`401`) | Request: `{"emailId", "action": "read\|star\|delete"}`. Cập nhật đã đọc, đảo trạng thái sao, chuyển vào thùng rác hoặc xóa vĩnh viễn. |
| `GET /api/groups` | `GroupServlet` | Đã đăng nhập (`401`) | Trả danh sách kênh nhóm kèm số thành viên (`memberCount`). |
| `GET /api/users` | `GroupServlet` | Chỉ `ADMIN` (`403`) | Trả danh sách tài khoản (`id`, `fullName`, `email`, `role` — ẩn `passwordHash`) để Admin chọn thành viên tạo nhóm. |
| `POST /api/groups` | `GroupServlet` | Chỉ `ADMIN` (`403`) | Request: `{"name","description","memberIds":[1,2]}`. Tạo nhóm mới và lưu thành viên theo Transaction. |
| `POST /api/send-group` | `GroupServlet` | Chỉ `ADMIN` (`403`) | Request: `{"groupId","subject","body"}`. Lưu 1 bản ghi `emails` + batch `email_recipients`, đẩy WebSocket `sendToGroup(...)`. |
| `GET /api/attachment?id={id}` | `AttachmentServlet` | Người gửi/nhận (`401`/`404`) | Trả ảnh dạng `inline` (hiển thị trực tiếp trên giao diện) hoặc ép tải xuống (`&download=1`) giữ nguyên tên UTF-8. |

---

## 5. Tính năng Đính kèm Tệp & Ảnh (Soạn thư + Khung đọc)

- **Giới hạn dung lượng đồng bộ Client + Server:**
  - Tối đa **25 MB / tệp hoặc ảnh**.
  - Tổng dung lượng tối đa **60 MB / thư** (`@MultipartConfig(maxFileSize = 25MB, maxRequestSize = 62MB)`).
  - Tối đa **5 tệp/ảnh** mỗi thư.
- **Lưu trữ an toàn (`UploadUtil.java`):** Lưu tại thư mục bền vững (`UPLOAD_DIR` env var trên Railway Volume hoặc `~/webmail_uploads` ở local) với tên sinh bằng UUID chống trùng lặp và chống path traversal.
- **Bảo mật tải xuống (`AttachmentServlet.java`):** Kiểm tra `AttachmentDAOImpl.findByIdForUser(attachmentId, currentUser.getId())` — chỉ người gửi hoặc người nhận của bức thư đó mới được xem/tải tệp.
- **Trải nghiệm Frontend:** Hai nút tách biệt **Thêm tệp** và **Thêm ảnh**, xem trước thumbnail ảnh & dung lượng từng tệp trước khi gửi, icon kẹp giấy ở danh sách thư, lưới ảnh hiển thị trực tiếp (click mở phóng to Lightbox) và thẻ tải tệp trong khung đọc.

---

## 6. Triển khai Cloud (Railway) & Khởi tạo Tự động

- **`Dockerfile` (2 stage):** Build `.war` bằng `maven:3.9-eclipse-temurin-17` rồi copy thành `/usr/local/tomcat/webapps/ROOT.war` trên `tomcat:9.0-jdk17-temurin`. Tự động thay cổng Tomcat theo `${PORT:-8080}` và mở `maxSwallowSize="-1"`, `maxPostSize="65011712"`.
- **`DBContext.java`:** Tự động đọc biến môi trường Railway (`MYSQLHOST`, `MYSQLPORT`, `MYSQLDATABASE`, `MYSQLUSER`, `MYSQLPASSWORD`); nếu chạy local tự fallback về `localhost:3306 / webmail_db / root / ""`.
- **`DatabaseInitializer.java` (`@WebListener`):** Tự động chạy khi Tomcat khởi động để tạo đủ 6 bảng `IF NOT EXISTS` và nạp 2 tài khoản mẫu + nhóm `General` nếu CSDL còn trống.
