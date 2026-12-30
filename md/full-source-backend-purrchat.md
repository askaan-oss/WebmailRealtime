# FULL SOURCE CODE & LUỒNG XỬ LÝ BACKEND — PURRCHAT (WEBMAILREALTIME)

Tài liệu này tổng hợp đầy đủ **luồng hoạt động, cơ chế xử lý** và **toàn bộ mã nguồn Backend Java EE 8** của dự án **PurrChat (WebmailRealtime)** (Apache Tomcat 9, JDK 17, MySQL 3NF, Native WebSocket, Upload 25MB/60MB, Docker Railway).

---

## PHẦN 1: LUỒNG HOẠT ĐỘNG & XỬ LÝ PHÍA BACKEND

### 1.1. Luồng Khởi động ứng dụng & Tự động tạo CSDL (Railway / Local)
1. Khi Apache Tomcat 9 khởi chạy ứng dụng (`ROOT.war` trên Railway hoặc `WebmailRealtime` ở local), container tự động gọi `DatabaseInitializer.contextInitialized(...)` (nhờ annotation `@WebListener`).
2. `DBContext.getConnection()` ưu tiên đọc biến môi trường Railway (`MYSQLHOST`, `MYSQLPORT`, `MYSQLDATABASE`, `MYSQLUSER`, `MYSQLPASSWORD`), nếu không có sẽ fallback về local XAMPP (`localhost:3306/webmail_db`, `root`, `""`).
3. `DatabaseInitializer` thực thi `CREATE TABLE IF NOT EXISTS` cho đủ 6 bảng chuẩn 3NF (`users`, `emails`, `email_recipients`, `notification_groups`, `group_members`, `email_attachments`). Nếu bảng `users` rỗng, hệ thống tự nạp 2 tài khoản mẫu (`user1@webmail.com` — ADMIN, `user2@webmail.com` — USER, mật khẩu `123456` đã băm jBCrypt), kênh `General` và 2 thư chào mừng.

### 1.2. Luồng Đăng ký & Đăng nhập (BCrypt + HttpSession)
1. **Đăng ký (`POST /api/register` -> `RegisterServlet` -> `AuthService.register`):**
   - Kiểm tra hợp lệ họ tên, email, mật khẩu (>= 6 ký tự) và kiểm tra trùng email qua `UserDAOImpl.findByEmail`.
   - Băm mật khẩu bằng `PasswordUtil.hashPassword` (jBCrypt cost 10), lưu `users` với `role = 'USER'` và tự động thêm `user_id` mới vào nhóm `General` trong `group_members`.
2. **Đăng nhập (`POST /api/login` -> `LoginServlet` -> `AuthService.login`):**
   - Tìm user theo email, so khớp mật khẩu bằng `PasswordUtil.verifyPassword`.
   - Tạo `HttpSession`, lưu `session.setAttribute("user", user)` và `session.setAttribute("userId", user.getId())`. Trình duyệt tự động nhận cookie `JSESSIONID`.
   - Trả JSON `{"status":"success","user":{"id","fullName","email","role"}}` (không bao giờ trả `passwordHash`).
3. **Đăng xuất (`POST /api/logout` -> `LogoutServlet`):** Gọi `session.invalidate()`.

### 1.3. Luồng Kết nối WebSocket Real-time (`/ws`)
1. Khi trình duyệt mở `ws://.../ws` hoặc `wss://.../ws`, cookie `JSESSIONID` được gửi kèm trong HTTP Upgrade request.
2. `WebSocketConfigurator.modifyHandshake(...)` trích xuất `userId` từ `HttpSession` đưa vào `ServerEndpointConfig.getUserProperties()`.
3. `WebSocketEndpoint.@OnOpen` kiểm tra `userId` (nếu chưa đăng nhập sẽ đóng socket với mã `VIOLATED_POLICY`), sau đó đăng ký `Session` vào `WebSocketSessionManager` (`ConcurrentHashMap<Integer, Set<Session>>`). Một người dùng đăng nhập nhiều thiết bị/tab sẽ có nhiều `Session` trong cùng một `Set`.
4. `WebSocketEndpoint.@OnMessage` lắng nghe `{"type":"PING"}` (client gửi 30 giây/lần) và phản hồi `{"type":"PONG"}` để giữ kết nối sống qua proxy/firewall.
5. Khi đóng tab hoặc mất mạng, `@OnClose` / `@OnError` tự động gỡ `Session` khỏi `WebSocketSessionManager`.

### 1.4. Luồng Gửi thư 1–1, Đính kèm Tệp/Ảnh (25MB/60MB) & Đẩy Real-time
1. `SendEmailServlet` (`POST /api/send`, gắn `@MultipartConfig(maxFileSize=25MB, maxRequestSize=62MB)`) kiểm tra phiên đăng nhập (`401` nếu chưa đăng nhập).
2. Hỗ trợ đồng thời 2 định dạng:
   - `application/json`: thư văn bản thuần.
   - `multipart/form-data`: đọc `recipientEmail`, `subject`, `body` và duyệt các `Part` (`files`, `images`). Kiểm tra tối đa 5 mục, <= 25 MB/mục, tổng <= 60 MB. Gọi `UploadUtil.savePartToDisk` lưu tệp ra `UPLOAD_DIR` (hoặc `~/webmail_uploads`) bằng tên UUID chống trùng lặp. Nếu có lỗi giữa chừng, tự động xóa các tệp rác đã ghi đĩa.
3. `EmailService.sendEmail` kiểm tra người nhận tồn tại -> gọi `EmailDAOImpl.saveEmail` (Transaction chèn `emails` + `email_recipients`) -> gọi `AttachmentDAOImpl.saveAttachments` lưu metadata vào `email_attachments`.
4. Tạo `EmailNotificationDTO` (preview tối đa 120 ký tự, có tiền tố `[Đính kèm N tệp]` nếu có tệp) -> gọi `WebSocketNotificationSender.sendNewEmailNotification(recipientId, dto)` -> `WebSocketSessionManager` đẩy JSON `NEW_EMAIL` tới tất cả tab đang online của người nhận.

### 1.5. Luồng Đọc thư, Trạng thái & Tải tệp an toàn
1. `EmailListServlet` (`GET /api/emails?type=inbox|sent|trash`): truy vấn `EmailDAOImpl.getEmailsByType`, sau đó nạp gom toàn bộ đính kèm qua `AttachmentDAOImpl.findByEmailIds` (tránh N+1 query).
2. `ReadEmailServlet` (`POST /api/read`): cập nhật `is_read = TRUE` (`read`), đảo `is_starred` (`star`), hoặc chuyển vào thùng rác / xóa vĩnh viễn (`delete`).
3. `AttachmentServlet` (`GET /api/attachment?id=...`): kiểm tra quyền sở hữu qua `AttachmentDAOImpl.findByIdForUser(attachmentId, currentUser.getId())` (chỉ người gửi hoặc người nhận mới được truy cập). Ảnh mặc định trả `Content-Disposition: inline` để hiển thị trực tiếp, tệp hoặc tham số `&download=1` trả `attachment` giữ tên gốc UTF-8.

### 1.6. Luồng Phân quyền ADMIN, Tạo nhóm & Phát thông báo nhóm (Đề tài 9)
1. `GroupServlet` quản lý `/api/groups`, `/api/users`, `/api/send-group`.
2. Mọi thao tác `GET /api/users`, `POST /api/groups`, `POST /api/send-group` đều kiểm tra `"ADMIN".equalsIgnoreCase(currentUser.getRole())` — nếu là `USER` thường sẽ bị chặn ngay bằng **`403 Forbidden`**.
3. **Tạo nhóm (`POST /api/groups`):** `GroupDAOImpl.createGroup` chạy Transaction chèn `notification_groups` + batch chèn `group_members`, bắt lỗi trùng tên nhóm (MySQL error 1062).
4. **Phát thông báo nhóm (`POST /api/send-group`):** `EmailService.sendGroupEmail` lấy danh sách `user_id` từ `group_members`, lưu 1 bản ghi `emails` + batch `email_recipients`, rồi gọi `notificationSender.sendToGroup(targetIds, dto)` đẩy Popup Toast đồng thời tới toàn bộ thành viên online.

---

## PHẦN 2: FULL SOURCE CODE BACKEND


### Cấu hình Build, Docker, Web & CSDL

#### `pom.xml`
```xml
<?xml version="1.0" encoding="UTF-8"?>
<project xmlns="http://maven.apache.org/POM/4.0.0"
         xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
         xsi:schemaLocation="http://maven.apache.org/POM/4.0.0 http://maven.apache.org/xsd/maven-4.0.0.xsd">
    <modelVersion>4.0.0</modelVersion>

    <groupId>com.webmail</groupId>
    <artifactId>WebmailRealtime</artifactId>
    <version>1.0-SNAPSHOT</version>
    <packaging>war</packaging>

    <name>WebmailRealtime</name>

    <properties>
        <project.build.sourceEncoding>UTF-8</project.build.sourceEncoding>
        <maven.compiler.source>17</maven.compiler.source>
        <maven.compiler.target>17</maven.compiler.target>
        <failOnMissingWebXml>false</failOnMissingWebXml>
    </properties>

    <dependencies>
        <!-- Java EE 8 Servlet API (Tương thích Tomcat 9.0.125) -->
        <dependency>
            <groupId>javax.servlet</groupId>
            <artifactId>javax.servlet-api</artifactId>
            <version>4.0.1</version>
            <scope>provided</scope>
        </dependency>

        <!-- Java EE 8 WebSocket API (Tương thích Tomcat 9.0.125) -->
        <dependency>
            <groupId>javax.websocket</groupId>
            <artifactId>javax.websocket-api</artifactId>
            <version>1.1</version>
            <scope>provided</scope>
        </dependency>

        <!-- Driver kết nối MySQL -->
        <dependency>
            <groupId>com.mysql</groupId>
            <artifactId>mysql-connector-j</artifactId>
            <version>8.3.0</version>
        </dependency>

        <!-- Thư viện chuyển đổi JSON (Gson) -->
        <dependency>
            <groupId>com.google.code.gson</groupId>
            <artifactId>gson</artifactId>
            <version>2.10.1</version>
        </dependency>

        <!-- Thư viện mã hóa mật khẩu BCrypt -->
        <dependency>
            <groupId>org.mindrot</groupId>
            <artifactId>jbcrypt</artifactId>
            <version>0.4</version>
        </dependency>
    </dependencies>

    <build>
        <plugins>
            <!-- Nâng cấp Compiler Plugin tương thích JDK 25 / 27 -->
            <plugin>
                <groupId>org.apache.maven.plugins</groupId>
                <artifactId>maven-compiler-plugin</artifactId>
                <version>3.13.0</version>
                <configuration>
                    <source>17</source>
                    <target>17</target>
                </configuration>
            </plugin>

            <!-- Nâng cấp WAR Plugin lên 3.4.0 để sửa lỗi trên JDK 27 -->
            <plugin>
                <groupId>org.apache.maven.plugins</groupId>
                <artifactId>maven-war-plugin</artifactId>
                <version>3.4.0</version>
            </plugin>
        </plugins>
    </build>
</project>

```

#### `Dockerfile`
```dockerfile
# Stage 1: Build WAR with Maven + JDK 17
FROM maven:3.9-eclipse-temurin-17 AS builder
WORKDIR /app

COPY pom.xml .
RUN mvn -B dependency:go-offline

COPY src ./src
RUN mvn -B clean package -DskipTests

# Stage 2: Run on Apache Tomcat 9 + JDK 17
FROM tomcat:9.0-jdk17-temurin
RUN rm -rf /usr/local/tomcat/webapps/*

COPY --from=builder /app/target/*.war /usr/local/tomcat/webapps/ROOT.war

EXPOSE 8080

CMD ["sh", "-c", "sed -i \"s/port=\\\"8080\\\"/port=\\\"${PORT:-8080}\\\" maxSwallowSize=\\\"-1\\\" maxPostSize=\\\"65011712\\\"/g\" /usr/local/tomcat/conf/server.xml && catalina.sh run"]

```

#### `.dockerignore`
```text
target/
.git/
.gitignore
md/
*.log
.idea/
.vscode/
nbproject/
nb-configuration.xml

```

#### `webmail_db.sql`
```sql
CREATE DATABASE IF NOT EXISTS webmail_db CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
USE webmail_db;

-- Xóa bảng cũ theo thứ tự khóa ngoại (nếu chạy lại script từ đầu)
DROP TABLE IF EXISTS email_attachments;
DROP TABLE IF EXISTS group_members;
DROP TABLE IF EXISTS notification_groups;
DROP TABLE IF EXISTS email_recipients;
DROP TABLE IF EXISTS emails;
DROP TABLE IF EXISTS users;

-- 1. Bảng người dùng (có phân quyền USER / ADMIN theo Đề tài 9)
CREATE TABLE users (
    id INT AUTO_INCREMENT PRIMARY KEY,
    email VARCHAR(100) NOT NULL UNIQUE,
    password_hash VARCHAR(255) NOT NULL,
    full_name VARCHAR(100) NOT NULL,
    role ENUM('USER', 'ADMIN') NOT NULL DEFAULT 'USER',
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB;

-- 2. Bảng nội dung thư
CREATE TABLE emails (
    id INT AUTO_INCREMENT PRIMARY KEY,
    sender_id INT NOT NULL,
    subject VARCHAR(255) NOT NULL,
    body TEXT NOT NULL,
    sent_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    FOREIGN KEY (sender_id) REFERENCES users(id) ON DELETE CASCADE
) ENGINE=InnoDB;

-- 3. Bảng người nhận thư (chuẩn 3NF: tách riêng trạng thái đọc/sao/xóa cho từng người nhận)
CREATE TABLE email_recipients (
    id INT AUTO_INCREMENT PRIMARY KEY,
    email_id INT NOT NULL,
    recipient_id INT NOT NULL,
    is_read BOOLEAN DEFAULT FALSE,
    is_starred BOOLEAN DEFAULT FALSE,
    is_deleted BOOLEAN DEFAULT FALSE,
    FOREIGN KEY (email_id) REFERENCES emails(id) ON DELETE CASCADE,
    FOREIGN KEY (recipient_id) REFERENCES users(id) ON DELETE CASCADE
) ENGINE=InnoDB;

-- 4. Bảng kênh / nhóm thông báo (Đề tài 9)
CREATE TABLE notification_groups (
    id INT AUTO_INCREMENT PRIMARY KEY,
    name VARCHAR(100) NOT NULL UNIQUE,
    description VARCHAR(255),
    created_by INT NOT NULL,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    FOREIGN KEY (created_by) REFERENCES users(id) ON DELETE CASCADE
) ENGINE=InnoDB;

-- 5. Bảng trung gian liên kết người dùng - nhóm (quan hệ N-N, đạt chuẩn 3NF)
CREATE TABLE group_members (
    group_id INT NOT NULL,
    user_id INT NOT NULL,
    joined_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (group_id, user_id),
    FOREIGN KEY (group_id) REFERENCES notification_groups(id) ON DELETE CASCADE,
    FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
) ENGINE=InnoDB;

-- 6. Bảng tệp & ảnh đính kèm của thư (chuẩn 3NF)
CREATE TABLE email_attachments (
    id INT AUTO_INCREMENT PRIMARY KEY,
    email_id INT NOT NULL,
    file_name VARCHAR(255) NOT NULL,
    stored_name VARCHAR(255) NOT NULL,
    content_type VARCHAR(120) NOT NULL,
    file_size BIGINT NOT NULL,
    is_image BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    FOREIGN KEY (email_id) REFERENCES emails(id) ON DELETE CASCADE
) ENGINE=InnoDB;

-- Dữ liệu mẫu tài khoản (mật khẩu mặc định đã xác thực jBCrypt: 123456)
INSERT INTO users (email, password_hash, full_name, role) VALUES
('user1@webmail.com', '$2a$10$pxSew7WYctE/SEjjKZuUpO1kWZC88uYeRjfWpQbH2epk3u3gKuqES', 'Nguyễn Văn A', 'ADMIN'),
('user2@webmail.com', '$2a$10$pxSew7WYctE/SEjjKZuUpO1kWZC88uYeRjfWpQbH2epk3u3gKuqES', 'Trần Thị B', 'USER');

-- Dữ liệu mẫu kênh nhóm thông báo
INSERT INTO notification_groups (name, description, created_by) VALUES
('General', 'Kênh thông báo chung toàn hệ thống', 1);

INSERT INTO group_members (group_id, user_id) VALUES
(1, 1),
(1, 2);

-- Dữ liệu mẫu email ban đầu
INSERT INTO emails (sender_id, subject, body) VALUES
(1, 'Chào mừng đến với PurrChat', 'Xin chào Trần Thị B,\n\nChào mừng bạn tham gia hệ thống PurrChat. Thư mới sẽ được đẩy tức thì qua WebSocket mà không cần tải lại trang!'),
(2, 'Xác nhận nhận thông báo Real-time', 'Chào Nguyễn Văn A,\n\nMình đã nhận được thư chào mừng và sẵn sàng kiểm thử tính năng gửi thông báo theo kênh nhóm General.');

INSERT INTO email_recipients (email_id, recipient_id, is_read, is_starred, is_deleted) VALUES
(1, 2, FALSE, TRUE, FALSE),
(2, 1, FALSE, FALSE, FALSE);

```

#### `src/main/webapp/WEB-INF/web.xml`
```xml
<?xml version="1.0" encoding="UTF-8"?>
<web-app xmlns="http://xmlns.jcp.org/xml/ns/javaee"
   xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
   xsi:schemaLocation="http://xmlns.jcp.org/xml/ns/javaee http://xmlns.jcp.org/xml/ns/javaee/web-app_4_0.xsd"
   version="4.0">
    <welcome-file-list>
        <welcome-file>login.html</welcome-file>
        <welcome-file>index.html</welcome-file>
    </welcome-file-list>
    <session-config>
        <session-timeout>
            30
        </session-timeout>
    </session-config>
</web-app>

```

#### `src/main/webapp/META-INF/context.xml`
```xml
<?xml version="1.0" encoding="UTF-8"?>
<Context path="/WebmailRealtime"/>

```


### Model Layer (com.webmail.model)

#### `src/main/java/com/webmail/model/Email.java`
```java
package com.webmail.model;

import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.List;

public class Email {
    private int id;
    private int senderId;
    private String senderName;
    private String senderEmail;
    private String subject;
    private String body;
    private boolean isRead;
    private boolean isStarred;
    private boolean isDeleted;
    private Timestamp sentAt;
    private List<EmailAttachment> attachments = new ArrayList<>();

    public Email() {}

    public int getId() { return id; }
    public void setId(int id) { this.id = id; }
    public int getSenderId() { return senderId; }
    public void setSenderId(int senderId) { this.senderId = senderId; }
    public String getSenderName() { return senderName; }
    public void setSenderName(String senderName) { this.senderName = senderName; }
    public String getSenderEmail() { return senderEmail; }
    public void setSenderEmail(String senderEmail) { this.senderEmail = senderEmail; }
    public String getSubject() { return subject; }
    public void setSubject(String subject) { this.subject = subject; }
    public String getBody() { return body; }
    public void setBody(String body) { this.body = body; }
    public boolean isRead() { return isRead; }
    public void setRead(boolean read) { isRead = read; }
    public boolean isStarred() { return isStarred; }
    public void setStarred(boolean starred) { isStarred = starred; }
    public boolean isDeleted() { return isDeleted; }
    public void setDeleted(boolean deleted) { isDeleted = deleted; }
    public Timestamp getSentAt() { return sentAt; }
    public void setSentAt(Timestamp sentAt) { this.sentAt = sentAt; }
    public List<EmailAttachment> getAttachments() { return attachments; }
    public void setAttachments(List<EmailAttachment> attachments) {
        this.attachments = (attachments != null) ? attachments : new ArrayList<>();
    }
}

```

#### `src/main/java/com/webmail/model/EmailAttachment.java`
```java
package com.webmail.model;

import java.sql.Timestamp;

public class EmailAttachment {
    private int id;
    private int emailId;
    private String fileName;
    private transient String storedName;
    private String contentType;
    private long fileSize;
    private boolean isImage;
    private Timestamp createdAt;

    public EmailAttachment() {}

    public int getId() { return id; }
    public void setId(int id) { this.id = id; }
    public int getEmailId() { return emailId; }
    public void setEmailId(int emailId) { this.emailId = emailId; }
    public String getFileName() { return fileName; }
    public void setFileName(String fileName) { this.fileName = fileName; }
    public String getStoredName() { return storedName; }
    public void setStoredName(String storedName) { this.storedName = storedName; }
    public String getContentType() { return contentType; }
    public void setContentType(String contentType) { this.contentType = contentType; }
    public long getFileSize() { return fileSize; }
    public void setFileSize(long fileSize) { this.fileSize = fileSize; }
    public boolean isImage() { return isImage; }
    public void setImage(boolean image) { isImage = image; }
    public Timestamp getCreatedAt() { return createdAt; }
    public void setCreatedAt(Timestamp createdAt) { this.createdAt = createdAt; }
}

```

#### `src/main/java/com/webmail/model/EmailNotificationDTO.java`
```java
package com.webmail.model;

public class EmailNotificationDTO {
    private String type = "NEW_EMAIL";
    private int emailId;
    private String senderName;
    private String senderEmail;
    private String subject;
    private String preview;
    private String timestamp;

    public EmailNotificationDTO() {}

    public EmailNotificationDTO(int emailId, String senderName, String senderEmail, String subject, String preview, String timestamp) {
        this.emailId = emailId;
        this.senderName = senderName;
        this.senderEmail = senderEmail;
        this.subject = subject;
        this.preview = preview;
        this.timestamp = timestamp;
    }

    public String getType() { return type; }
    public void setType(String type) { this.type = type; }
    public int getEmailId() { return emailId; }
    public void setEmailId(int emailId) { this.emailId = emailId; }
    public String getSenderName() { return senderName; }
    public void setSenderName(String senderName) { this.senderName = senderName; }
    public String getSenderEmail() { return senderEmail; }
    public void setSenderEmail(String senderEmail) { this.senderEmail = senderEmail; }
    public String getSubject() { return subject; }
    public void setSubject(String subject) { this.subject = subject; }
    public String getPreview() { return preview; }
    public void setPreview(String preview) { this.preview = preview; }
    public String getTimestamp() { return timestamp; }
    public void setTimestamp(String timestamp) { this.timestamp = timestamp; }
}

```

#### `src/main/java/com/webmail/model/NotificationGroup.java`
```java
package com.webmail.model;

import java.sql.Timestamp;

public class NotificationGroup {
    private int id;
    private String name;
    private String description;
    private int createdBy;
    private int memberCount;
    private Timestamp createdAt;

    public NotificationGroup() {}

    public int getId() { return id; }
    public void setId(int id) { this.id = id; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public int getCreatedBy() { return createdBy; }
    public void setCreatedBy(int createdBy) { this.createdBy = createdBy; }
    public int getMemberCount() { return memberCount; }
    public void setMemberCount(int memberCount) { this.memberCount = memberCount; }
    public Timestamp getCreatedAt() { return createdAt; }
    public void setCreatedAt(Timestamp createdAt) { this.createdAt = createdAt; }
}

```

#### `src/main/java/com/webmail/model/User.java`
```java
package com.webmail.model;

import java.sql.Timestamp;

public class User {
    private int id;
    private String email;
    private String passwordHash;
    private String fullName;
    private String role = "USER";
    private Timestamp createdAt;

    public User() {}

    public User(int id, String email, String passwordHash, String fullName, Timestamp createdAt) {
        this(id, email, passwordHash, fullName, "USER", createdAt);
    }

    public User(int id, String email, String passwordHash, String fullName, String role, Timestamp createdAt) {
        this.id = id;
        this.email = email;
        this.passwordHash = passwordHash;
        this.fullName = fullName;
        this.role = (role != null && !role.isBlank()) ? role : "USER";
        this.createdAt = createdAt;
    }

    public int getId() { return id; }
    public void setId(int id) { this.id = id; }
    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }
    public String getPasswordHash() { return passwordHash; }
    public void setPasswordHash(String passwordHash) { this.passwordHash = passwordHash; }
    public String getFullName() { return fullName; }
    public void setFullName(String fullName) { this.fullName = fullName; }
    public String getRole() { return role; }
    public void setRole(String role) { this.role = (role != null && !role.isBlank()) ? role : "USER"; }
    public Timestamp getCreatedAt() { return createdAt; }
    public void setCreatedAt(Timestamp createdAt) { this.createdAt = createdAt; }
}

```


### Util Layer (com.webmail.util)

#### `src/main/java/com/webmail/util/DBContext.java`
```java
package com.webmail.util;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;

public class DBContext {
    private static String envOrDefault(String primaryKey, String fallbackKey, String defaultValue) {
        String val = System.getenv(primaryKey);
        if (val != null && !val.isBlank()) {
            return val.trim();
        }
        if (fallbackKey != null) {
            val = System.getenv(fallbackKey);
            if (val != null && !val.isBlank()) {
                return val.trim();
            }
        }
        return defaultValue;
    }

    private static String buildJdbcUrl() {
        String host = envOrDefault("MYSQLHOST", "DB_HOST", "localhost");
        String port = envOrDefault("MYSQLPORT", "DB_PORT", "3306");
        String dbName = envOrDefault("MYSQLDATABASE", "DB_NAME", "webmail_db");
        return "jdbc:mysql://" + host + ":" + port + "/" + dbName
                + "?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=Asia/Ho_Chi_Minh&characterEncoding=UTF-8";
    }

    public static Connection getConnection() throws SQLException {
        try {
            Class.forName("com.mysql.cj.jdbc.Driver");
            String url = buildJdbcUrl();
            String user = envOrDefault("MYSQLUSER", "DB_USER", "root");
            String pass = System.getenv("MYSQLPASSWORD");
            if (pass == null) {
                pass = System.getenv("DB_PASS");
            }
            if (pass == null) {
                pass = "";
            }
            return DriverManager.getConnection(url, user, pass);
        } catch (ClassNotFoundException e) {
            throw new SQLException("Không tìm thấy MySQL JDBC Driver!", e);
        }
    }

    // Chạy thử trực tiếp file này trên NetBeans (Shift + F6) để kiểm tra kết nối
    public static void main(String[] args) {
        try (Connection conn = getConnection()) {
            if (conn != null && !conn.isClosed()) {
                System.out.println("KET NOI THANH CONG TOI DATABASE: " + conn.getCatalog());
            }
        } catch (SQLException e) {
            System.err.println("LOI KET NOI DATABASE: " + e.getMessage());
        }
    }
}

```

#### `src/main/java/com/webmail/util/JsonUtil.java`
```java
package com.webmail.util;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.PrintWriter;
import java.util.LinkedHashMap;
import java.util.Map;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

public final class JsonUtil {
    private static final Gson GSON = new GsonBuilder()
            .setDateFormat("yyyy-MM-dd HH:mm:ss")
            .create();

    private JsonUtil() {}

    public static Gson getGson() {
        return GSON;
    }

    public static String toJson(Object data) {
        return GSON.toJson(data);
    }

    public static JsonObject readJsonObject(HttpServletRequest req) throws IOException {
        req.setCharacterEncoding("UTF-8");
        StringBuilder sb = new StringBuilder();
        try (BufferedReader reader = req.getReader()) {
            String line;
            while ((line = reader.readLine()) != null) {
                sb.append(line);
            }
        }
        String raw = sb.toString().trim();
        if (raw.isEmpty()) {
            return new JsonObject();
        }
        return JsonParser.parseString(raw).getAsJsonObject();
    }

    public static String getString(JsonObject obj, String key) {
        if (obj == null || !obj.has(key) || obj.get(key).isJsonNull()) {
            return null;
        }
        return obj.get(key).getAsString();
    }

    public static Integer getInt(JsonObject obj, String key) {
        if (obj == null || !obj.has(key) || obj.get(key).isJsonNull()) {
            return null;
        }
        try {
            return obj.get(key).getAsInt();
        } catch (NumberFormatException | UnsupportedOperationException e) {
            return null;
        }
    }

    public static void sendJson(HttpServletResponse resp, int statusCode, Object payload) throws IOException {
        resp.setStatus(statusCode);
        resp.setContentType("application/json");
        resp.setCharacterEncoding("UTF-8");
        try (PrintWriter out = resp.getWriter()) {
            out.print(GSON.toJson(payload));
            out.flush();
        }
    }

    public static void sendError(HttpServletResponse resp, int statusCode, String message) throws IOException {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("status", "error");
        body.put("message", message);
        sendJson(resp, statusCode, body);
    }
}

```

#### `src/main/java/com/webmail/util/PasswordUtil.java`
```java
package com.webmail.util;

import org.mindrot.jbcrypt.BCrypt;

public final class PasswordUtil {
    private PasswordUtil() {}

    public static String hashPassword(String plainPassword) {
        return BCrypt.hashpw(plainPassword, BCrypt.gensalt(10));
    }

    public static boolean verifyPassword(String plainPassword, String hashedPassword) {
        if (plainPassword == null || hashedPassword == null || hashedPassword.isEmpty()) {
            return false;
        }
        try {
            return BCrypt.checkpw(plainPassword, hashedPassword);
        } catch (IllegalArgumentException e) {
            return false;
        }
    }
}

```

#### `src/main/java/com/webmail/util/UploadUtil.java`
```java
package com.webmail.util;

import com.webmail.model.EmailAttachment;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import javax.servlet.http.Part;

public final class UploadUtil {
    public static final long MAX_FILE_SIZE = 25L * 1024L * 1024L;     // 25 MB / tệp
    public static final long MAX_TOTAL_SIZE = 60L * 1024L * 1024L;    // 60 MB / thư
    public static final int MAX_FILE_COUNT = 5;                       // Tối đa 5 tệp/ảnh

    private static final Set<String> IMAGE_MIME_TYPES = new HashSet<>(Arrays.asList(
            "image/jpeg", "image/jpg", "image/png", "image/gif", "image/webp"
    ));

    private static final Set<String> IMAGE_EXTENSIONS = new HashSet<>(Arrays.asList(
            ".jpg", ".jpeg", ".png", ".gif", ".webp"
    ));

    private UploadUtil() {}

    public static Path getUploadDirectory() throws IOException {
        String envDir = System.getenv("UPLOAD_DIR");
        Path dir = (envDir != null && !envDir.isBlank())
                ? Paths.get(envDir.trim())
                : Paths.get(System.getProperty("user.home"), "webmail_uploads");
        if (!Files.exists(dir)) {
            Files.createDirectories(dir);
        }
        return dir;
    }

    public static String extractFileName(Part part) {
        String submitted = part.getSubmittedFileName();
        if (submitted == null || submitted.isBlank()) {
            return null;
        }
        // Loại bỏ đường dẫn cục bộ nếu trình duyệt gửi kèm
        String normalized = submitted.replace("\\", "/");
        int slash = normalized.lastIndexOf('/');
        String base = (slash >= 0) ? normalized.substring(slash + 1) : normalized;
        return base.trim();
    }

    public static boolean isImageFile(String contentType, String fileName) {
        if (contentType != null && IMAGE_MIME_TYPES.contains(contentType.toLowerCase())) {
            return true;
        }
        if (fileName != null) {
            int dot = fileName.lastIndexOf('.');
            if (dot >= 0) {
                String ext = fileName.substring(dot).toLowerCase();
                return IMAGE_EXTENSIONS.contains(ext);
            }
        }
        return false;
    }

    public static EmailAttachment savePartToDisk(Part part, boolean requireImage) throws IOException {
        String originalName = extractFileName(part);
        if (originalName == null || originalName.isBlank()) {
            return null;
        }

        long size = part.getSize();
        if (size <= 0) {
            throw new IllegalArgumentException("Tệp '" + originalName + "' rỗng.");
        }
        if (size > MAX_FILE_SIZE) {
            throw new IllegalArgumentException("Tệp '" + originalName + "' vượt quá giới hạn 25 MB.");
        }

        String contentType = part.getContentType();
        if (contentType == null || contentType.isBlank()) {
            contentType = "application/octet-stream";
        }

        boolean isImage = isImageFile(contentType, originalName);
        if (requireImage && !isImage) {
            throw new IllegalArgumentException("Tệp '" + originalName + "' không phải định dạng ảnh hợp lệ (JPG, PNG, GIF, WEBP).");
        }

        String ext = "";
        int dot = originalName.lastIndexOf('.');
        if (dot >= 0 && dot < originalName.length() - 1) {
            String rawExt = originalName.substring(dot).replaceAll("[^a-zA-Z0-9.]", "");
            if (rawExt.length() <= 12) {
                ext = rawExt.toLowerCase();
            }
        }

        String storedName = UUID.randomUUID().toString().replace("-", "") + ext;
        Path target = getUploadDirectory().resolve(storedName);
        try (InputStream in = part.getInputStream()) {
            Files.copy(in, target, StandardCopyOption.REPLACE_EXISTING);
        }

        EmailAttachment att = new EmailAttachment();
        att.setFileName(originalName);
        att.setStoredName(storedName);
        att.setContentType(contentType);
        att.setFileSize(size);
        att.setImage(isImage);
        return att;
    }

    public static void deleteStoredFilesQuietly(Iterable<EmailAttachment> attachments) {
        if (attachments == null) return;
        try {
            Path dir = getUploadDirectory();
            for (EmailAttachment att : attachments) {
                if (att != null && att.getStoredName() != null) {
                    Files.deleteIfExists(dir.resolve(att.getStoredName()));
                }
            }
        } catch (IOException ignored) {
        }
    }
}

```


### DAO Layer (com.webmail.dao)

#### `src/main/java/com/webmail/dao/AttachmentDAOImpl.java`
```java
package com.webmail.dao;

import com.webmail.model.EmailAttachment;
import com.webmail.util.DBContext;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class AttachmentDAOImpl {

    private EmailAttachment mapRow(ResultSet rs) throws SQLException {
        EmailAttachment att = new EmailAttachment();
        att.setId(rs.getInt("id"));
        att.setEmailId(rs.getInt("email_id"));
        att.setFileName(rs.getString("file_name"));
        att.setStoredName(rs.getString("stored_name"));
        att.setContentType(rs.getString("content_type"));
        att.setFileSize(rs.getLong("file_size"));
        att.setImage(rs.getBoolean("is_image"));
        att.setCreatedAt(rs.getTimestamp("created_at"));
        return att;
    }

    public void saveAttachments(int emailId, List<EmailAttachment> attachments) {
        if (attachments == null || attachments.isEmpty()) {
            return;
        }
        String sql = "INSERT INTO email_attachments (email_id, file_name, stored_name, content_type, file_size, is_image) "
                + "VALUES (?, ?, ?, ?, ?, ?)";
        try (Connection conn = DBContext.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            for (EmailAttachment att : attachments) {
                ps.setInt(1, emailId);
                ps.setString(2, att.getFileName());
                ps.setString(3, att.getStoredName());
                ps.setString(4, att.getContentType());
                ps.setLong(5, att.getFileSize());
                ps.setBoolean(6, att.isImage());
                ps.executeUpdate();
                try (ResultSet keys = ps.getGeneratedKeys()) {
                    if (keys.next()) {
                        att.setId(keys.getInt(1));
                        att.setEmailId(emailId);
                    }
                }
            }
        } catch (SQLException e) {
            System.err.println("[AttachmentDAOImpl] saveAttachments error: " + e.getMessage());
            throw new IllegalStateException("Không thể lưu thông tin tệp đính kèm: " + e.getMessage());
        }
    }

    public Map<Integer, List<EmailAttachment>> findByEmailIds(List<Integer> emailIds) {
        Map<Integer, List<EmailAttachment>> map = new HashMap<>();
        if (emailIds == null || emailIds.isEmpty()) {
            return map;
        }

        String placeholders = String.join(",", Collections.nCopies(emailIds.size(), "?"));
        String sql = "SELECT id, email_id, file_name, stored_name, content_type, file_size, is_image, created_at "
                + "FROM email_attachments WHERE email_id IN (" + placeholders + ") ORDER BY id ASC";

        try (Connection conn = DBContext.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            for (int i = 0; i < emailIds.size(); i++) {
                ps.setInt(i + 1, emailIds.get(i));
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    EmailAttachment att = mapRow(rs);
                    map.computeIfAbsent(att.getEmailId(), k -> new ArrayList<>()).add(att);
                }
            }
        } catch (SQLException e) {
            System.err.println("[AttachmentDAOImpl] findByEmailIds error: " + e.getMessage());
        }
        return map;
    }

    public EmailAttachment findByIdForUser(int attachmentId, int userId) {
        String sql = "SELECT a.id, a.email_id, a.file_name, a.stored_name, a.content_type, a.file_size, a.is_image, a.created_at "
                + "FROM email_attachments a "
                + "INNER JOIN emails e ON a.email_id = e.id "
                + "LEFT JOIN email_recipients er ON e.id = er.email_id AND er.recipient_id = ? "
                + "WHERE a.id = ? AND (e.sender_id = ? OR er.recipient_id = ?) "
                + "LIMIT 1";
        try (Connection conn = DBContext.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, userId);
            ps.setInt(2, attachmentId);
            ps.setInt(3, userId);
            ps.setInt(4, userId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return mapRow(rs);
                }
            }
        } catch (SQLException e) {
            System.err.println("[AttachmentDAOImpl] findByIdForUser error: " + e.getMessage());
        }
        return null;
    }
}

```

#### `src/main/java/com/webmail/dao/EmailDAOImpl.java`
```java
package com.webmail.dao;

import com.webmail.model.Email;
import com.webmail.model.EmailAttachment;
import com.webmail.util.DBContext;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

public class EmailDAOImpl implements IEmailDAO {
    private final AttachmentDAOImpl attachmentDAO = new AttachmentDAOImpl();

    @Override
    public int saveEmail(int senderId, int recipientId, String subject, String body) {
        return saveGroupEmail(senderId, Collections.singletonList(recipientId), subject, body);
    }

    public int saveGroupEmail(int senderId, List<Integer> recipientIds, String subject, String body) {
        if (recipientIds == null || recipientIds.isEmpty()) {
            return -1;
        }
        String insertEmailSql = "INSERT INTO emails (sender_id, subject, body) VALUES (?, ?, ?)";
        String insertRecipientSql = "INSERT INTO email_recipients (email_id, recipient_id) VALUES (?, ?)";

        try (Connection conn = DBContext.getConnection()) {
            conn.setAutoCommit(false);
            try {
                int emailId = -1;
                try (PreparedStatement psEmail = conn.prepareStatement(insertEmailSql, Statement.RETURN_GENERATED_KEYS)) {
                    psEmail.setInt(1, senderId);
                    psEmail.setString(2, subject);
                    psEmail.setString(3, body);
                    psEmail.executeUpdate();
                    try (ResultSet keys = psEmail.getGeneratedKeys()) {
                        if (keys.next()) {
                            emailId = keys.getInt(1);
                        }
                    }
                }

                if (emailId <= 0) {
                    conn.rollback();
                    return -1;
                }

                try (PreparedStatement psRec = conn.prepareStatement(insertRecipientSql)) {
                    for (Integer recipientId : recipientIds) {
                        if (recipientId != null) {
                            psRec.setInt(1, emailId);
                            psRec.setInt(2, recipientId);
                            psRec.addBatch();
                        }
                    }
                    psRec.executeBatch();
                }

                conn.commit();
                return emailId;
            } catch (SQLException ex) {
                conn.rollback();
                throw ex;
            } finally {
                conn.setAutoCommit(true);
            }
        } catch (SQLException e) {
            System.err.println("[EmailDAOImpl] saveGroupEmail error: " + e.getMessage());
            return -1;
        }
    }

    @Override
    public List<Email> getEmailsByType(int userId, String type) {
        String folder = (type == null || type.isBlank()) ? "inbox" : type.toLowerCase();
        List<Email> result = new ArrayList<>();

        String sql;
        if ("sent".equals(folder)) {
            sql = "SELECT e.id, e.sender_id, "
                    + "GROUP_CONCAT(DISTINCT u_rec.full_name SEPARATOR ', ') AS display_name, "
                    + "GROUP_CONCAT(DISTINCT u_rec.email SEPARATOR ', ') AS display_email, "
                    + "e.subject, e.body, TRUE AS is_read, FALSE AS is_starred, FALSE AS is_deleted, e.sent_at "
                    + "FROM emails e "
                    + "LEFT JOIN email_recipients er ON e.id = er.email_id "
                    + "LEFT JOIN users u_rec ON er.recipient_id = u_rec.id "
                    + "WHERE e.sender_id = ? "
                    + "GROUP BY e.id, e.sender_id, e.subject, e.body, e.sent_at "
                    + "ORDER BY e.sent_at DESC, e.id DESC";
        } else if ("trash".equals(folder)) {
            sql = "SELECT e.id, e.sender_id, u_sender.full_name AS display_name, u_sender.email AS display_email, "
                    + "e.subject, e.body, er.is_read, er.is_starred, er.is_deleted, e.sent_at "
                    + "FROM email_recipients er "
                    + "INNER JOIN emails e ON er.email_id = e.id "
                    + "INNER JOIN users u_sender ON e.sender_id = u_sender.id "
                    + "WHERE er.recipient_id = ? AND er.is_deleted = TRUE "
                    + "ORDER BY e.sent_at DESC, e.id DESC";
        } else {
            sql = "SELECT e.id, e.sender_id, u_sender.full_name AS display_name, u_sender.email AS display_email, "
                    + "e.subject, e.body, er.is_read, er.is_starred, er.is_deleted, e.sent_at "
                    + "FROM email_recipients er "
                    + "INNER JOIN emails e ON er.email_id = e.id "
                    + "INNER JOIN users u_sender ON e.sender_id = u_sender.id "
                    + "WHERE er.recipient_id = ? AND er.is_deleted = FALSE "
                    + "ORDER BY e.sent_at DESC, e.id DESC";
        }

        try (Connection conn = DBContext.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Email email = new Email();
                    email.setId(rs.getInt("id"));
                    email.setSenderId(rs.getInt("sender_id"));
                    String displayName = rs.getString("display_name");
                    String displayEmail = rs.getString("display_email");
                    if ("sent".equals(folder)) {
                        email.setSenderName("Đến: " + (displayName != null ? displayName : "(Không rõ)"));
                        email.setSenderEmail(displayEmail != null ? displayEmail : "");
                    } else {
                        email.setSenderName(displayName);
                        email.setSenderEmail(displayEmail);
                    }
                    email.setSubject(rs.getString("subject"));
                    email.setBody(rs.getString("body"));
                    email.setRead(rs.getBoolean("is_read"));
                    email.setStarred(rs.getBoolean("is_starred"));
                    email.setDeleted(rs.getBoolean("is_deleted"));
                    email.setSentAt(rs.getTimestamp("sent_at"));
                    result.add(email);
                }
            }
        } catch (SQLException e) {
            System.err.println("[EmailDAOImpl] getEmailsByType error: " + e.getMessage());
        }

        if (!result.isEmpty()) {
            List<Integer> emailIds = new ArrayList<>();
            for (Email em : result) {
                emailIds.add(em.getId());
            }
            Map<Integer, List<EmailAttachment>> attMap = attachmentDAO.findByEmailIds(emailIds);
            for (Email em : result) {
                List<EmailAttachment> atts = attMap.get(em.getId());
                if (atts != null) {
                    em.setAttachments(atts);
                }
            }
        }

        return result;
    }

    @Override
    public boolean updateEmailStatus(int emailId, int userId, String action) {
        if (action == null) {
            return false;
        }
        String normalized = action.trim().toLowerCase();

        try (Connection conn = DBContext.getConnection()) {
            if ("read".equals(normalized)) {
                String sql = "UPDATE email_recipients SET is_read = TRUE WHERE email_id = ? AND recipient_id = ?";
                try (PreparedStatement ps = conn.prepareStatement(sql)) {
                    ps.setInt(1, emailId);
                    ps.setInt(2, userId);
                    return ps.executeUpdate() > 0;
                }
            } else if ("star".equals(normalized)) {
                String sql = "UPDATE email_recipients SET is_starred = NOT is_starred WHERE email_id = ? AND recipient_id = ?";
                try (PreparedStatement ps = conn.prepareStatement(sql)) {
                    ps.setInt(1, emailId);
                    ps.setInt(2, userId);
                    return ps.executeUpdate() > 0;
                }
            } else if ("delete".equals(normalized)) {
                // Nếu đã ở thùng rác thì xóa vĩnh viễn bản ghi người nhận, ngược lại chuyển vào thùng rác
                String checkSql = "SELECT is_deleted FROM email_recipients WHERE email_id = ? AND recipient_id = ?";
                try (PreparedStatement checkPs = conn.prepareStatement(checkSql)) {
                    checkPs.setInt(1, emailId);
                    checkPs.setInt(2, userId);
                    try (ResultSet rs = checkPs.executeQuery()) {
                        if (rs.next()) {
                            boolean alreadyDeleted = rs.getBoolean("is_deleted");
                            String updateSql = alreadyDeleted
                                    ? "DELETE FROM email_recipients WHERE email_id = ? AND recipient_id = ?"
                                    : "UPDATE email_recipients SET is_deleted = TRUE WHERE email_id = ? AND recipient_id = ?";
                            try (PreparedStatement updPs = conn.prepareStatement(updateSql)) {
                                updPs.setInt(1, emailId);
                                updPs.setInt(2, userId);
                                return updPs.executeUpdate() > 0;
                            }
                        }
                    }
                }
                // Trường hợp người gửi xóa thư trong mục Đã gửi
                String deleteSentSql = "DELETE FROM emails WHERE id = ? AND sender_id = ?";
                try (PreparedStatement delPs = conn.prepareStatement(deleteSentSql)) {
                    delPs.setInt(1, emailId);
                    delPs.setInt(2, userId);
                    return delPs.executeUpdate() > 0;
                }
            }
        } catch (SQLException e) {
            System.err.println("[EmailDAOImpl] updateEmailStatus error: " + e.getMessage());
        }

        return false;
    }
}

```

#### `src/main/java/com/webmail/dao/GroupDAOImpl.java`
```java
package com.webmail.dao;

import com.webmail.model.NotificationGroup;
import com.webmail.util.DBContext;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

public class GroupDAOImpl {

    public List<NotificationGroup> getAllGroups() {
        List<NotificationGroup> groups = new ArrayList<>();
        String sql = "SELECT g.id, g.name, g.description, g.created_by, g.created_at, "
                + "COUNT(gm.user_id) AS member_count "
                + "FROM notification_groups g "
                + "LEFT JOIN group_members gm ON g.id = gm.group_id "
                + "GROUP BY g.id, g.name, g.description, g.created_by, g.created_at "
                + "ORDER BY g.id ASC";
        try (Connection conn = DBContext.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                NotificationGroup g = new NotificationGroup();
                g.setId(rs.getInt("id"));
                g.setName(rs.getString("name"));
                g.setDescription(rs.getString("description"));
                g.setCreatedBy(rs.getInt("created_by"));
                g.setMemberCount(rs.getInt("member_count"));
                g.setCreatedAt(rs.getTimestamp("created_at"));
                groups.add(g);
            }
        } catch (SQLException e) {
            System.err.println("[GroupDAOImpl] getAllGroups error: " + e.getMessage());
        }
        return groups;
    }

    public List<Integer> getGroupMemberIds(int groupId) {
        List<Integer> memberIds = new ArrayList<>();
        String sql = "SELECT user_id FROM group_members WHERE group_id = ?";
        try (Connection conn = DBContext.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, groupId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    memberIds.add(rs.getInt("user_id"));
                }
            }
        } catch (SQLException e) {
            System.err.println("[GroupDAOImpl] getGroupMemberIds error: " + e.getMessage());
        }
        return memberIds;
    }

    public int createGroup(String name, String description, int createdBy, List<Integer> memberIds) {
        String insertGroupSql = "INSERT INTO notification_groups (name, description, created_by) VALUES (?, ?, ?)";
        String insertMemberSql = "INSERT IGNORE INTO group_members (group_id, user_id) VALUES (?, ?)";

        try (Connection conn = DBContext.getConnection()) {
            conn.setAutoCommit(false);
            try {
                int groupId = -1;
                try (PreparedStatement psGroup = conn.prepareStatement(insertGroupSql, Statement.RETURN_GENERATED_KEYS)) {
                    psGroup.setString(1, name);
                    psGroup.setString(2, description);
                    psGroup.setInt(3, createdBy);
                    psGroup.executeUpdate();
                    try (ResultSet keys = psGroup.getGeneratedKeys()) {
                        if (keys.next()) {
                            groupId = keys.getInt(1);
                        }
                    }
                }

                if (groupId <= 0) {
                    conn.rollback();
                    return -1;
                }

                Set<Integer> uniqueMembers = new LinkedHashSet<>();
                if (memberIds != null) {
                    for (Integer id : memberIds) {
                        if (id != null && id > 0) {
                            uniqueMembers.add(id);
                        }
                    }
                }

                if (!uniqueMembers.isEmpty()) {
                    try (PreparedStatement psMember = conn.prepareStatement(insertMemberSql)) {
                        for (Integer uid : uniqueMembers) {
                            psMember.setInt(1, groupId);
                            psMember.setInt(2, uid);
                            psMember.addBatch();
                        }
                        psMember.executeBatch();
                    }
                }

                conn.commit();
                return groupId;
            } catch (SQLException ex) {
                conn.rollback();
                if (ex.getErrorCode() == 1062) {
                    throw new IllegalArgumentException("Tên nhóm '" + name + "' đã tồn tại.");
                }
                throw ex;
            } finally {
                conn.setAutoCommit(true);
            }
        } catch (IllegalArgumentException e) {
            throw e;
        } catch (SQLException e) {
            System.err.println("[GroupDAOImpl] createGroup error: " + e.getMessage());
            throw new IllegalStateException("Lỗi cơ sở dữ liệu khi tạo nhóm: " + e.getMessage());
        }
    }
}

```

#### `src/main/java/com/webmail/dao/IEmailDAO.java`
```java
package com.webmail.dao;

import com.webmail.model.Email;
import java.util.List;

public interface IEmailDAO {
    int saveEmail(int senderId, int recipientId, String subject, String body);
    List<Email> getEmailsByType(int userId, String type);
    boolean updateEmailStatus(int emailId, int userId, String action);
}

```

#### `src/main/java/com/webmail/dao/IUserDAO.java`
```java
package com.webmail.dao;

import com.webmail.model.User;

public interface IUserDAO {
    User findByEmail(String email);
    User findById(int id);
    boolean createUser(User user);
}

```

#### `src/main/java/com/webmail/dao/UserDAOImpl.java`
```java
package com.webmail.dao;

import com.webmail.model.User;
import com.webmail.util.DBContext;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

public class UserDAOImpl implements IUserDAO {

    private User mapRow(ResultSet rs) throws SQLException {
        User user = new User();
        user.setId(rs.getInt("id"));
        user.setEmail(rs.getString("email"));
        user.setPasswordHash(rs.getString("password_hash"));
        user.setFullName(rs.getString("full_name"));
        user.setRole(rs.getString("role"));
        user.setCreatedAt(rs.getTimestamp("created_at"));
        return user;
    }

    @Override
    public User findByEmail(String email) {
        String sql = "SELECT id, email, password_hash, full_name, role, created_at FROM users WHERE LOWER(email) = LOWER(?)";
        try (Connection conn = DBContext.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, email);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return mapRow(rs);
                }
            }
        } catch (SQLException e) {
            System.err.println("[UserDAOImpl] findByEmail error: " + e.getMessage());
        }
        return null;
    }

    @Override
    public User findById(int id) {
        String sql = "SELECT id, email, password_hash, full_name, role, created_at FROM users WHERE id = ?";
        try (Connection conn = DBContext.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return mapRow(rs);
                }
            }
        } catch (SQLException e) {
            System.err.println("[UserDAOImpl] findById error: " + e.getMessage());
        }
        return null;
    }

    @Override
    public boolean createUser(User user) {
        String insertUserSql = "INSERT INTO users (email, password_hash, full_name, role) VALUES (?, ?, ?, ?)";
        String addToGeneralSql = "INSERT IGNORE INTO group_members (group_id, user_id) "
                + "SELECT id, ? FROM notification_groups WHERE name = 'General' LIMIT 1";
        try (Connection conn = DBContext.getConnection();
             PreparedStatement ps = conn.prepareStatement(insertUserSql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, user.getEmail());
            ps.setString(2, user.getPasswordHash());
            ps.setString(3, user.getFullName());
            ps.setString(4, user.getRole() != null ? user.getRole() : "USER");

            int affected = ps.executeUpdate();
            if (affected > 0) {
                try (ResultSet keys = ps.getGeneratedKeys()) {
                    if (keys.next()) {
                        int newUserId = keys.getInt(1);
                        user.setId(newUserId);
                        try (PreparedStatement groupPs = conn.prepareStatement(addToGeneralSql)) {
                            groupPs.setInt(1, newUserId);
                            groupPs.executeUpdate();
                        } catch (SQLException ignored) {
                            // Bảng nhóm có thể chưa tồn tại nếu DB chưa chạy nâng cấp
                        }
                    }
                }
                return true;
            }
        } catch (SQLException e) {
            System.err.println("[UserDAOImpl] createUser error: " + e.getMessage());
        }
        return false;
    }

    public List<Integer> findAllUserIds() {
        List<Integer> ids = new ArrayList<>();
        String sql = "SELECT id FROM users";
        try (Connection conn = DBContext.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                ids.add(rs.getInt("id"));
            }
        } catch (SQLException e) {
            System.err.println("[UserDAOImpl] findAllUserIds error: " + e.getMessage());
        }
        return ids;
    }

    public List<User> findAllUsers() {
        List<User> users = new ArrayList<>();
        String sql = "SELECT id, email, full_name, role, created_at FROM users ORDER BY id ASC";
        try (Connection conn = DBContext.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                User user = new User();
                user.setId(rs.getInt("id"));
                user.setEmail(rs.getString("email"));
                user.setFullName(rs.getString("full_name"));
                user.setRole(rs.getString("role"));
                user.setCreatedAt(rs.getTimestamp("created_at"));
                users.add(user);
            }
        } catch (SQLException e) {
            System.err.println("[UserDAOImpl] findAllUsers error: " + e.getMessage());
        }
        return users;
    }
}

```


### Notification Layer (com.webmail.notification)

#### `src/main/java/com/webmail/notification/NotificationSender.java`
```java
package com.webmail.notification;

import com.webmail.model.EmailNotificationDTO;
import java.util.List;

public interface NotificationSender {
    // 1. Gửi thông báo cá nhân (1-1)
    void sendNewEmailNotification(int recipientUserId, EmailNotificationDTO notification);

    // 2. Gửi thông báo theo kênh / nhóm (Đề tài 9)
    void sendToGroup(List<Integer> recipientUserIds, EmailNotificationDTO notification);

    // 3. Gửi thông báo toàn hệ thống (ADMIN broadcast)
    void broadcast(EmailNotificationDTO notification);
}

```

#### `src/main/java/com/webmail/notification/WebSocketNotificationSender.java`
```java
package com.webmail.notification;

import com.webmail.model.EmailNotificationDTO;
import com.webmail.util.JsonUtil;
import java.util.List;

public class WebSocketNotificationSender implements NotificationSender {
    private final WebSocketSessionManager sessionManager = WebSocketSessionManager.getInstance();

    @Override
    public void sendNewEmailNotification(int recipientUserId, EmailNotificationDTO notification) {
        if (notification == null) {
            return;
        }
        String json = JsonUtil.toJson(notification);
        sessionManager.sendToUser(recipientUserId, json);
    }

    @Override
    public void sendToGroup(List<Integer> recipientUserIds, EmailNotificationDTO notification) {
        if (notification == null || recipientUserIds == null || recipientUserIds.isEmpty()) {
            return;
        }
        String json = JsonUtil.toJson(notification);
        sessionManager.sendToUsers(recipientUserIds, json);
    }

    @Override
    public void broadcast(EmailNotificationDTO notification) {
        if (notification == null) {
            return;
        }
        String json = JsonUtil.toJson(notification);
        sessionManager.broadcast(json);
    }
}

```

#### `src/main/java/com/webmail/notification/WebSocketSessionManager.java`
```java
package com.webmail.notification;

import java.io.IOException;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import javax.websocket.Session;

public final class WebSocketSessionManager {
    private static final WebSocketSessionManager INSTANCE = new WebSocketSessionManager();

    private final ConcurrentHashMap<Integer, Set<Session>> userSessions = new ConcurrentHashMap<>();

    private WebSocketSessionManager() {}

    public static WebSocketSessionManager getInstance() {
        return INSTANCE;
    }

    public void addSession(int userId, Session session) {
        if (session == null) {
            return;
        }
        userSessions.computeIfAbsent(userId, k -> ConcurrentHashMap.newKeySet()).add(session);
    }

    public void removeSession(int userId, Session session) {
        if (session == null) {
            return;
        }
        Set<Session> sessions = userSessions.get(userId);
        if (sessions != null) {
            sessions.remove(session);
            if (sessions.isEmpty()) {
                userSessions.remove(userId, sessions);
            }
        }
    }

    public boolean isUserOnline(int userId) {
        Set<Session> sessions = userSessions.get(userId);
        return sessions != null && !sessions.isEmpty();
    }

    public void sendToUser(int userId, String jsonMessage) {
        Set<Session> sessions = userSessions.get(userId);
        if (sessions == null || sessions.isEmpty()) {
            return;
        }
        for (Session session : new HashSet<>(sessions)) {
            sendTextSafe(userId, session, jsonMessage);
        }
    }

    public void sendToUsers(List<Integer> userIds, String jsonMessage) {
        if (userIds == null || userIds.isEmpty()) {
            return;
        }
        Set<Integer> uniqueIds = new HashSet<>(userIds);
        for (Integer userId : uniqueIds) {
            if (userId != null) {
                sendToUser(userId, jsonMessage);
            }
        }
    }

    public void broadcast(String jsonMessage) {
        for (Integer userId : new HashSet<>(userSessions.keySet())) {
            sendToUser(userId, jsonMessage);
        }
    }

    private void sendTextSafe(int userId, Session session, String jsonMessage) {
        if (session == null || !session.isOpen()) {
            removeSession(userId, session);
            return;
        }
        synchronized (session) {
            try {
                if (session.isOpen()) {
                    session.getBasicRemote().sendText(jsonMessage);
                }
            } catch (IOException | IllegalStateException e) {
                System.err.println("[WebSocketSessionManager] Send failed for user " + userId + ": " + e.getMessage());
                removeSession(userId, session);
            }
        }
    }
}

```


### Service Layer (com.webmail.service)

#### `src/main/java/com/webmail/service/AuthService.java`
```java
package com.webmail.service;

import com.webmail.dao.IUserDAO;
import com.webmail.dao.UserDAOImpl;
import com.webmail.model.User;
import com.webmail.util.PasswordUtil;

public class AuthService {
    private final IUserDAO userDAO;

    public AuthService() {
        this(new UserDAOImpl());
    }

    public AuthService(IUserDAO userDAO) {
        this.userDAO = userDAO;
    }

    public User login(String email, String password) {
        if (email == null || email.isBlank() || password == null || password.isEmpty()) {
            return null;
        }
        User user = userDAO.findByEmail(email.trim());
        if (user == null) {
            return null;
        }
        if (!PasswordUtil.verifyPassword(password, user.getPasswordHash())) {
            return null;
        }
        return user;
    }

    public String register(String fullName, String email, String password) {
        if (fullName == null || fullName.isBlank() || email == null || email.isBlank() || password == null || password.length() < 6) {
            return "Vui lòng nhập đầy đủ họ tên, email và mật khẩu (tối thiểu 6 ký tự).";
        }
        String cleanEmail = email.trim().toLowerCase();
        if (userDAO.findByEmail(cleanEmail) != null) {
            return "Email này đã tồn tại trong hệ thống.";
        }

        User newUser = new User();
        newUser.setFullName(fullName.trim());
        newUser.setEmail(cleanEmail);
        newUser.setPasswordHash(PasswordUtil.hashPassword(password));
        newUser.setRole("USER");

        boolean created = userDAO.createUser(newUser);
        return created ? null : "Không thể tạo tài khoản. Vui lòng thử lại.";
    }
}

```

#### `src/main/java/com/webmail/service/EmailService.java`
```java
package com.webmail.service;

import com.webmail.dao.AttachmentDAOImpl;
import com.webmail.dao.EmailDAOImpl;
import com.webmail.dao.GroupDAOImpl;
import com.webmail.dao.UserDAOImpl;
import com.webmail.model.Email;
import com.webmail.model.EmailAttachment;
import com.webmail.model.EmailNotificationDTO;
import com.webmail.model.NotificationGroup;
import com.webmail.model.User;
import com.webmail.notification.NotificationSender;
import com.webmail.notification.WebSocketNotificationSender;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

public class EmailService {
    private static final DateTimeFormatter TS_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final UserDAOImpl userDAO;
    private final EmailDAOImpl emailDAO;
    private final GroupDAOImpl groupDAO;
    private final AttachmentDAOImpl attachmentDAO;
    private final NotificationSender notificationSender;

    public EmailService() {
        this(new UserDAOImpl(), new EmailDAOImpl(), new GroupDAOImpl(), new AttachmentDAOImpl(), new WebSocketNotificationSender());
    }

    public EmailService(UserDAOImpl userDAO, EmailDAOImpl emailDAO, GroupDAOImpl groupDAO, AttachmentDAOImpl attachmentDAO, NotificationSender notificationSender) {
        this.userDAO = userDAO;
        this.emailDAO = emailDAO;
        this.groupDAO = groupDAO;
        this.attachmentDAO = attachmentDAO;
        this.notificationSender = notificationSender;
    }

    public List<Email> getEmails(int userId, String type) {
        return emailDAO.getEmailsByType(userId, type);
    }

    public boolean updateEmailStatus(int emailId, int userId, String action) {
        return emailDAO.updateEmailStatus(emailId, userId, action);
    }

    public int sendEmail(User sender, String recipientEmail, String subject, String body) {
        return sendEmail(sender, recipientEmail, subject, body, null);
    }

    public int sendEmail(User sender, String recipientEmail, String subject, String body, List<EmailAttachment> attachments) {
        if (sender == null || recipientEmail == null || recipientEmail.isBlank()) {
            throw new IllegalArgumentException("Thiếu thông tin người nhận.");
        }
        User recipient = userDAO.findByEmail(recipientEmail.trim());
        if (recipient == null) {
            throw new IllegalArgumentException("Không tìm thấy người nhận với email: " + recipientEmail);
        }

        int emailId = emailDAO.saveEmail(sender.getId(), recipient.getId(), subject.trim(), body.trim());
        if (emailId <= 0) {
            throw new IllegalStateException("Không thể lưu thư vào cơ sở dữ liệu.");
        }

        if (attachments != null && !attachments.isEmpty()) {
            attachmentDAO.saveAttachments(emailId, attachments);
        }

        String previewBody = body.trim();
        if (attachments != null && !attachments.isEmpty()) {
            previewBody = "[Đính kèm " + attachments.size() + " tệp] " + previewBody;
        }
        EmailNotificationDTO dto = buildNotification(emailId, sender, subject.trim(), previewBody);
        notificationSender.sendNewEmailNotification(recipient.getId(), dto);
        return emailId;
    }

    public EmailAttachment getAttachmentForUser(int attachmentId, int userId) {
        return attachmentDAO.findByIdForUser(attachmentId, userId);
    }

    public int sendGroupEmail(User sender, int groupId, String subject, String body) {
        if (sender == null || !"ADMIN".equalsIgnoreCase(sender.getRole())) {
            throw new SecurityException("Chỉ tài khoản ADMIN mới có quyền gửi thông báo theo nhóm.");
        }

        List<Integer> memberIds = groupDAO.getGroupMemberIds(groupId);
        if (memberIds.isEmpty()) {
            throw new IllegalArgumentException("Nhóm không tồn tại hoặc chưa có thành viên.");
        }

        List<Integer> targetIds = new ArrayList<>();
        for (Integer id : memberIds) {
            if (id != null && id != sender.getId()) {
                targetIds.add(id);
            }
        }
        if (targetIds.isEmpty()) {
            targetIds = memberIds;
        }

        int emailId = emailDAO.saveGroupEmail(sender.getId(), targetIds, subject.trim(), body.trim());
        if (emailId <= 0) {
            throw new IllegalStateException("Không thể lưu thông báo nhóm vào cơ sở dữ liệu.");
        }

        EmailNotificationDTO dto = buildNotification(emailId, sender, subject.trim(), body.trim());
        notificationSender.sendToGroup(targetIds, dto);
        return emailId;
    }

    public List<NotificationGroup> getAllGroups() {
        return groupDAO.getAllGroups();
    }

    public List<User> getAllUsers() {
        return userDAO.findAllUsers();
    }

    public int createGroup(User creator, String name, String description, List<Integer> memberIds) {
        if (creator == null || !"ADMIN".equalsIgnoreCase(creator.getRole())) {
            throw new SecurityException("Chỉ tài khoản ADMIN mới có quyền tạo nhóm.");
        }
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Vui lòng nhập tên nhóm.");
        }
        if (memberIds == null || memberIds.isEmpty()) {
            throw new IllegalArgumentException("Vui lòng chọn ít nhất 1 thành viên cho nhóm.");
        }
        String cleanDesc = (description != null) ? description.trim() : "";
        return groupDAO.createGroup(name.trim(), cleanDesc, creator.getId(), memberIds);
    }

    private EmailNotificationDTO buildNotification(int emailId, User sender, String subject, String body) {
        String compact = body.replaceAll("\\s+", " ").trim();
        String preview = compact.length() > 120 ? compact.substring(0, 120) + "..." : compact;
        String now = LocalDateTime.now().format(TS_FMT);
        return new EmailNotificationDTO(
                emailId,
                sender.getFullName(),
                sender.getEmail(),
                subject,
                preview,
                now
        );
    }
}

```


### Controller & WebSocket Layer (com.webmail.controller)

#### `src/main/java/com/webmail/controller/AttachmentServlet.java`
```java
package com.webmail.controller;

import com.webmail.model.EmailAttachment;
import com.webmail.model.User;
import com.webmail.service.EmailService;
import com.webmail.util.JsonUtil;
import com.webmail.util.UploadUtil;
import java.io.IOException;
import java.io.OutputStream;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;

@WebServlet(name = "AttachmentServlet", urlPatterns = {"/api/attachment"})
public class AttachmentServlet extends HttpServlet {
    private final EmailService emailService = new EmailService();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        HttpSession session = req.getSession(false);
        User currentUser = (session != null) ? (User) session.getAttribute("user") : null;
        if (currentUser == null) {
            JsonUtil.sendError(resp, HttpServletResponse.SC_UNAUTHORIZED, "Vui lòng đăng nhập để tải tệp đính kèm.");
            return;
        }

        String idParam = req.getParameter("id");
        int attachmentId;
        try {
            attachmentId = Integer.parseInt(idParam);
        } catch (NumberFormatException e) {
            JsonUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST, "Mã tệp không hợp lệ.");
            return;
        }

        EmailAttachment att = emailService.getAttachmentForUser(attachmentId, currentUser.getId());
        if (att == null) {
            JsonUtil.sendError(resp, HttpServletResponse.SC_NOT_FOUND, "Không tìm thấy tệp hoặc bạn không có quyền truy cập.");
            return;
        }

        Path filePath = UploadUtil.getUploadDirectory().resolve(att.getStoredName());
        if (!Files.exists(filePath)) {
            JsonUtil.sendError(resp, HttpServletResponse.SC_NOT_FOUND, "Tệp không còn tồn tại trên máy chủ.");
            return;
        }

        boolean forceDownload = "1".equals(req.getParameter("download")) || "true".equalsIgnoreCase(req.getParameter("download"));
        String dispositionType = (att.isImage() && !forceDownload) ? "inline" : "attachment";
        String encodedName = URLEncoder.encode(att.getFileName(), StandardCharsets.UTF_8).replace("+", "%20");

        resp.setContentType(att.getContentType());
        resp.setContentLengthLong(Files.size(filePath));
        resp.setHeader("Content-Disposition", dispositionType + "; filename*=UTF-8''" + encodedName);

        try (OutputStream out = resp.getOutputStream()) {
            Files.copy(filePath, out);
            out.flush();
        }
    }
}

```

#### `src/main/java/com/webmail/controller/DatabaseInitializer.java`
```java
package com.webmail.controller;

import com.webmail.util.DBContext;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import javax.servlet.ServletContextEvent;
import javax.servlet.ServletContextListener;
import javax.servlet.annotation.WebListener;

/**
 * Tự động tạo đầy đủ 6 bảng chuẩn 3NF và dữ liệu mẫu khi khởi động ứng dụng
 * nếu CSDL còn trống (rất tiện khi deploy lần đầu lên Railway MySQL).
 */
@WebListener
public class DatabaseInitializer implements ServletContextListener {

    private static final String DEFAULT_HASH_123456 =
            "$2a$10$pxSew7WYctE/SEjjKZuUpO1kWZC88uYeRjfWpQbH2epk3u3gKuqES";

    @Override
    public void contextInitialized(ServletContextEvent sce) {
        initializeIfNeeded();
    }

    public static void initializeIfNeeded() {
        try (Connection conn = DBContext.getConnection();
             Statement st = conn.createStatement()) {

            st.executeUpdate(
                    "CREATE TABLE IF NOT EXISTS users ("
                    + "id INT AUTO_INCREMENT PRIMARY KEY, "
                    + "email VARCHAR(100) NOT NULL UNIQUE, "
                    + "password_hash VARCHAR(255) NOT NULL, "
                    + "full_name VARCHAR(100) NOT NULL, "
                    + "role ENUM('USER', 'ADMIN') NOT NULL DEFAULT 'USER', "
                    + "created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP"
                    + ") ENGINE=InnoDB");

            st.executeUpdate(
                    "CREATE TABLE IF NOT EXISTS emails ("
                    + "id INT AUTO_INCREMENT PRIMARY KEY, "
                    + "sender_id INT NOT NULL, "
                    + "subject VARCHAR(255) NOT NULL, "
                    + "body TEXT NOT NULL, "
                    + "sent_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP, "
                    + "FOREIGN KEY (sender_id) REFERENCES users(id) ON DELETE CASCADE"
                    + ") ENGINE=InnoDB");

            st.executeUpdate(
                    "CREATE TABLE IF NOT EXISTS email_recipients ("
                    + "id INT AUTO_INCREMENT PRIMARY KEY, "
                    + "email_id INT NOT NULL, "
                    + "recipient_id INT NOT NULL, "
                    + "is_read BOOLEAN DEFAULT FALSE, "
                    + "is_starred BOOLEAN DEFAULT FALSE, "
                    + "is_deleted BOOLEAN DEFAULT FALSE, "
                    + "FOREIGN KEY (email_id) REFERENCES emails(id) ON DELETE CASCADE, "
                    + "FOREIGN KEY (recipient_id) REFERENCES users(id) ON DELETE CASCADE"
                    + ") ENGINE=InnoDB");

            st.executeUpdate(
                    "CREATE TABLE IF NOT EXISTS notification_groups ("
                    + "id INT AUTO_INCREMENT PRIMARY KEY, "
                    + "name VARCHAR(100) NOT NULL UNIQUE, "
                    + "description VARCHAR(255), "
                    + "created_by INT NOT NULL, "
                    + "created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP, "
                    + "FOREIGN KEY (created_by) REFERENCES users(id) ON DELETE CASCADE"
                    + ") ENGINE=InnoDB");

            st.executeUpdate(
                    "CREATE TABLE IF NOT EXISTS group_members ("
                    + "group_id INT NOT NULL, "
                    + "user_id INT NOT NULL, "
                    + "joined_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP, "
                    + "PRIMARY KEY (group_id, user_id), "
                    + "FOREIGN KEY (group_id) REFERENCES notification_groups(id) ON DELETE CASCADE, "
                    + "FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE"
                    + ") ENGINE=InnoDB");

            st.executeUpdate(
                    "CREATE TABLE IF NOT EXISTS email_attachments ("
                    + "id INT AUTO_INCREMENT PRIMARY KEY, "
                    + "email_id INT NOT NULL, "
                    + "file_name VARCHAR(255) NOT NULL, "
                    + "stored_name VARCHAR(255) NOT NULL, "
                    + "content_type VARCHAR(120) NOT NULL, "
                    + "file_size BIGINT NOT NULL, "
                    + "is_image BOOLEAN NOT NULL DEFAULT FALSE, "
                    + "created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP, "
                    + "FOREIGN KEY (email_id) REFERENCES emails(id) ON DELETE CASCADE"
                    + ") ENGINE=InnoDB");

            // Nạp dữ liệu mẫu nếu bảng users đang rỗng
            int userCount = 0;
            try (ResultSet rs = st.executeQuery("SELECT COUNT(*) FROM users")) {
                if (rs.next()) {
                    userCount = rs.getInt(1);
                }
            }

            if (userCount == 0) {
                st.executeUpdate(
                        "INSERT INTO users (email, password_hash, full_name, role) VALUES "
                        + "('user1@webmail.com', '" + DEFAULT_HASH_123456 + "', 'Nguyễn Văn A', 'ADMIN'), "
                        + "('user2@webmail.com', '" + DEFAULT_HASH_123456 + "', 'Trần Thị B', 'USER')");

                st.executeUpdate(
                        "INSERT IGNORE INTO notification_groups (name, description, created_by) VALUES "
                        + "('General', 'Kênh thông báo chung toàn hệ thống', 1)");

                st.executeUpdate(
                        "INSERT IGNORE INTO group_members (group_id, user_id) VALUES (1, 1), (1, 2)");

                st.executeUpdate(
                        "INSERT INTO emails (sender_id, subject, body) VALUES "
                        + "(1, 'Chào mừng đến với PurrChat', 'Xin chào Trần Thị B,\\n\\nHệ thống PurrChat đã sẵn sàng hoạt động thời gian thực qua WebSocket!'), "
                        + "(2, 'Xác nhận nhận thông báo Real-time', 'Chào Nguyễn Văn A,\\n\\nMình đã nhận được thư chào mừng và sẵn sàng kiểm thử tính năng gửi thông báo theo kênh nhóm General.')");

                st.executeUpdate(
                        "INSERT INTO email_recipients (email_id, recipient_id, is_read, is_starred, is_deleted) VALUES "
                        + "(1, 2, FALSE, TRUE, FALSE), "
                        + "(2, 1, FALSE, FALSE, FALSE)");

                System.out.println("[DatabaseInitializer] Đã khởi tạo 6 bảng và dữ liệu mẫu thành công.");
            }
        } catch (SQLException e) {
            System.err.println("[DatabaseInitializer] Lỗi khởi tạo CSDL: " + e.getMessage());
        }
    }
}

```

#### `src/main/java/com/webmail/controller/EmailListServlet.java`
```java
package com.webmail.controller;

import com.webmail.model.Email;
import com.webmail.model.User;
import com.webmail.service.EmailService;
import com.webmail.util.JsonUtil;
import java.io.IOException;
import java.util.List;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;

@WebServlet(name = "EmailListServlet", urlPatterns = {"/api/emails"})
public class EmailListServlet extends HttpServlet {
    private final EmailService emailService = new EmailService();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        HttpSession session = req.getSession(false);
        User currentUser = (session != null) ? (User) session.getAttribute("user") : null;
        if (currentUser == null) {
            JsonUtil.sendError(resp, HttpServletResponse.SC_UNAUTHORIZED, "Phiên đăng nhập đã hết hạn. Vui lòng đăng nhập lại.");
            return;
        }

        String type = req.getParameter("type");
        List<Email> emails = emailService.getEmails(currentUser.getId(), type);
        JsonUtil.sendJson(resp, HttpServletResponse.SC_OK, emails);
    }
}

```

#### `src/main/java/com/webmail/controller/GroupServlet.java`
```java
package com.webmail.controller;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.webmail.model.NotificationGroup;
import com.webmail.model.User;
import com.webmail.service.EmailService;
import com.webmail.util.JsonUtil;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;

@WebServlet(name = "GroupServlet", urlPatterns = {"/api/groups", "/api/send-group", "/api/users"})
public class GroupServlet extends HttpServlet {
    private final EmailService emailService = new EmailService();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        HttpSession session = req.getSession(false);
        User currentUser = (session != null) ? (User) session.getAttribute("user") : null;
        if (currentUser == null) {
            JsonUtil.sendError(resp, HttpServletResponse.SC_UNAUTHORIZED, "Vui lòng đăng nhập.");
            return;
        }

        String path = req.getServletPath();
        if ("/api/users".equals(path)) {
            if (!"ADMIN".equalsIgnoreCase(currentUser.getRole())) {
                JsonUtil.sendError(resp, HttpServletResponse.SC_FORBIDDEN, "403 Forbidden: Chỉ tài khoản ADMIN mới được xem danh sách thành viên.");
                return;
            }
            List<User> users = emailService.getAllUsers();
            List<Map<String, Object>> safeUsers = new ArrayList<>();
            for (User u : users) {
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("id", u.getId());
                item.put("fullName", u.getFullName());
                item.put("email", u.getEmail());
                item.put("role", u.getRole());
                safeUsers.add(item);
            }
            JsonUtil.sendJson(resp, HttpServletResponse.SC_OK, safeUsers);
            return;
        }

        List<NotificationGroup> groups = emailService.getAllGroups();
        JsonUtil.sendJson(resp, HttpServletResponse.SC_OK, groups);
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        HttpSession session = req.getSession(false);
        User currentUser = (session != null) ? (User) session.getAttribute("user") : null;
        if (currentUser == null) {
            JsonUtil.sendError(resp, HttpServletResponse.SC_UNAUTHORIZED, "Vui lòng đăng nhập.");
            return;
        }

        // Kiểm tra phân quyền ADMIN theo Đề tài 9
        if (!"ADMIN".equalsIgnoreCase(currentUser.getRole())) {
            JsonUtil.sendError(resp, HttpServletResponse.SC_FORBIDDEN, "403 Forbidden: Chỉ tài khoản ADMIN mới được thực hiện thao tác nhóm.");
            return;
        }

        String path = req.getServletPath();
        if ("/api/groups".equals(path)) {
            handleCreateGroup(req, resp, currentUser);
            return;
        }

        handleSendGroup(req, resp, currentUser);
    }

    private void handleCreateGroup(HttpServletRequest req, HttpServletResponse resp, User currentUser) throws IOException {
        try {
            JsonObject payload = JsonUtil.readJsonObject(req);
            String name = JsonUtil.getString(payload, "name");
            String description = JsonUtil.getString(payload, "description");
            List<Integer> memberIds = new ArrayList<>();

            if (payload.has("memberIds") && payload.get("memberIds").isJsonArray()) {
                JsonArray arr = payload.getAsJsonArray("memberIds");
                for (JsonElement el : arr) {
                    if (el != null && !el.isJsonNull()) {
                        memberIds.add(el.getAsInt());
                    }
                }
            }

            int groupId = emailService.createGroup(currentUser, name, description, memberIds);
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("status", "success");
            result.put("message", "Đã tạo nhóm '" + name.trim() + "' thành công!");
            result.put("groupId", groupId);
            JsonUtil.sendJson(resp, HttpServletResponse.SC_CREATED, result);
        } catch (SecurityException e) {
            JsonUtil.sendError(resp, HttpServletResponse.SC_FORBIDDEN, e.getMessage());
        } catch (IllegalArgumentException e) {
            JsonUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST, e.getMessage());
        } catch (Exception e) {
            JsonUtil.sendError(resp, HttpServletResponse.SC_INTERNAL_SERVER_ERROR, "Lỗi tạo nhóm: " + e.getMessage());
        }
    }

    private void handleSendGroup(HttpServletRequest req, HttpServletResponse resp, User currentUser) throws IOException {
        try {
            JsonObject payload = JsonUtil.readJsonObject(req);
            Integer groupId = JsonUtil.getInt(payload, "groupId");
            String subject = JsonUtil.getString(payload, "subject");
            String body = JsonUtil.getString(payload, "body");

            if (groupId == null || subject == null || subject.isBlank() || body == null || body.isBlank()) {
                JsonUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST, "Vui lòng chọn nhóm, nhập tiêu đề và nội dung.");
                return;
            }

            int emailId = emailService.sendGroupEmail(currentUser, groupId, subject, body);
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("status", "success");
            result.put("message", "Đã gửi thông báo đến toàn bộ thành viên nhóm.");
            result.put("emailId", emailId);
            JsonUtil.sendJson(resp, HttpServletResponse.SC_OK, result);
        } catch (SecurityException e) {
            JsonUtil.sendError(resp, HttpServletResponse.SC_FORBIDDEN, e.getMessage());
        } catch (IllegalArgumentException e) {
            JsonUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST, e.getMessage());
        } catch (Exception e) {
            JsonUtil.sendError(resp, HttpServletResponse.SC_INTERNAL_SERVER_ERROR, "Lỗi gửi thông báo nhóm: " + e.getMessage());
        }
    }
}

```

#### `src/main/java/com/webmail/controller/LoginServlet.java`
```java
package com.webmail.controller;

import com.google.gson.JsonObject;
import com.webmail.model.User;
import com.webmail.service.AuthService;
import com.webmail.util.JsonUtil;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;

@WebServlet(name = "LoginServlet", urlPatterns = {"/api/login"})
public class LoginServlet extends HttpServlet {
    private final AuthService authService = new AuthService();

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        try {
            JsonObject payload = JsonUtil.readJsonObject(req);
            String email = JsonUtil.getString(payload, "email");
            String password = JsonUtil.getString(payload, "password");

            if (email == null || email.isBlank() || password == null || password.isEmpty()) {
                JsonUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST, "Vui lòng nhập đầy đủ email và mật khẩu.");
                return;
            }

            User user = authService.login(email, password);
            if (user == null) {
                JsonUtil.sendError(resp, HttpServletResponse.SC_UNAUTHORIZED, "Email hoặc mật khẩu không chính xác.");
                return;
            }

            HttpSession session = req.getSession(true);
            session.setAttribute("user", user);
            session.setAttribute(WebSocketConfigurator.USER_ID_KEY, user.getId());

            Map<String, Object> safeUser = new LinkedHashMap<>();
            safeUser.put("id", user.getId());
            safeUser.put("fullName", user.getFullName());
            safeUser.put("email", user.getEmail());
            safeUser.put("role", user.getRole());

            Map<String, Object> result = new LinkedHashMap<>();
            result.put("status", "success");
            result.put("user", safeUser);
            JsonUtil.sendJson(resp, HttpServletResponse.SC_OK, result);
        } catch (Exception e) {
            JsonUtil.sendError(resp, HttpServletResponse.SC_INTERNAL_SERVER_ERROR, "Lỗi đăng nhập: " + e.getMessage());
        }
    }
}

```

#### `src/main/java/com/webmail/controller/LogoutServlet.java`
```java
package com.webmail.controller;

import com.webmail.util.JsonUtil;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;

@WebServlet(name = "LogoutServlet", urlPatterns = {"/api/logout"})
public class LogoutServlet extends HttpServlet {

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        HttpSession session = req.getSession(false);
        if (session != null) {
            session.invalidate();
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("status", "success");
        result.put("message", "Đã đăng xuất.");
        JsonUtil.sendJson(resp, HttpServletResponse.SC_OK, result);
    }
}

```

#### `src/main/java/com/webmail/controller/ReadEmailServlet.java`
```java
package com.webmail.controller;

import com.google.gson.JsonObject;
import com.webmail.model.User;
import com.webmail.service.EmailService;
import com.webmail.util.JsonUtil;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;

@WebServlet(name = "ReadEmailServlet", urlPatterns = {"/api/read"})
public class ReadEmailServlet extends HttpServlet {
    private final EmailService emailService = new EmailService();

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        HttpSession session = req.getSession(false);
        User currentUser = (session != null) ? (User) session.getAttribute("user") : null;
        if (currentUser == null) {
            JsonUtil.sendError(resp, HttpServletResponse.SC_UNAUTHORIZED, "Vui lòng đăng nhập lại.");
            return;
        }

        try {
            JsonObject payload = JsonUtil.readJsonObject(req);
            Integer emailId = JsonUtil.getInt(payload, "emailId");
            String action = JsonUtil.getString(payload, "action");

            if (emailId == null || action == null || action.isBlank()) {
                JsonUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST, "Thiếu emailId hoặc action.");
                return;
            }

            boolean updated = emailService.updateEmailStatus(emailId, currentUser.getId(), action);
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("status", updated ? "success" : "error");
            if (!updated) {
                result.put("message", "Không thể cập nhật trạng thái thư.");
            }
            JsonUtil.sendJson(resp, updated ? HttpServletResponse.SC_OK : HttpServletResponse.SC_BAD_REQUEST, result);
        } catch (Exception e) {
            JsonUtil.sendError(resp, HttpServletResponse.SC_INTERNAL_SERVER_ERROR, "Lỗi cập nhật thư: " + e.getMessage());
        }
    }
}

```

#### `src/main/java/com/webmail/controller/RegisterServlet.java`
```java
package com.webmail.controller;

import com.google.gson.JsonObject;
import com.webmail.service.AuthService;
import com.webmail.util.JsonUtil;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

@WebServlet(name = "RegisterServlet", urlPatterns = {"/api/register"})
public class RegisterServlet extends HttpServlet {
    private final AuthService authService = new AuthService();

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        try {
            JsonObject payload = JsonUtil.readJsonObject(req);
            String fullName = JsonUtil.getString(payload, "fullName");
            String email = JsonUtil.getString(payload, "email");
            String password = JsonUtil.getString(payload, "password");

            String error = authService.register(fullName, email, password);
            if (error != null) {
                JsonUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST, error);
                return;
            }

            Map<String, Object> result = new LinkedHashMap<>();
            result.put("status", "success");
            result.put("message", "Đăng ký tài khoản thành công! Vui lòng đăng nhập.");
            JsonUtil.sendJson(resp, HttpServletResponse.SC_CREATED, result);
        } catch (Exception e) {
            JsonUtil.sendError(resp, HttpServletResponse.SC_INTERNAL_SERVER_ERROR, "Lỗi đăng ký: " + e.getMessage());
        }
    }
}

```

#### `src/main/java/com/webmail/controller/SendEmailServlet.java`
```java
package com.webmail.controller;

import com.google.gson.JsonObject;
import com.webmail.model.EmailAttachment;
import com.webmail.model.User;
import com.webmail.service.EmailService;
import com.webmail.util.JsonUtil;
import com.webmail.util.UploadUtil;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.servlet.annotation.MultipartConfig;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;
import javax.servlet.http.Part;

@WebServlet(name = "SendEmailServlet", urlPatterns = {"/api/send"})
@MultipartConfig(
        fileSizeThreshold = 1024 * 1024,          // 1 MB
        maxFileSize = 25L * 1024L * 1024L,        // 25 MB / tệp
        maxRequestSize = 62L * 1024L * 1024L      // 62 MB / request (tổng đính kèm 60 MB + form text)
)
public class SendEmailServlet extends HttpServlet {
    private final EmailService emailService = new EmailService();

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        req.setCharacterEncoding("UTF-8");
        HttpSession session = req.getSession(false);
        User currentUser = (session != null) ? (User) session.getAttribute("user") : null;
        if (currentUser == null) {
            JsonUtil.sendError(resp, HttpServletResponse.SC_UNAUTHORIZED, "Vui lòng đăng nhập trước khi gửi thư.");
            return;
        }

        String contentType = req.getContentType();
        if (contentType != null && contentType.toLowerCase().startsWith("multipart/form-data")) {
            handleMultipartSend(req, resp, currentUser);
        } else {
            handleJsonSend(req, resp, currentUser);
        }
    }

    private void handleJsonSend(HttpServletRequest req, HttpServletResponse resp, User currentUser) throws IOException {
        try {
            JsonObject payload = JsonUtil.readJsonObject(req);
            String recipientEmail = JsonUtil.getString(payload, "recipientEmail");
            String subject = JsonUtil.getString(payload, "subject");
            String body = JsonUtil.getString(payload, "body");

            if (recipientEmail == null || recipientEmail.isBlank()
                    || subject == null || subject.isBlank()
                    || body == null || body.isBlank()) {
                JsonUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST, "Vui lòng nhập đầy đủ người nhận, tiêu đề và nội dung.");
                return;
            }

            int emailId = emailService.sendEmail(currentUser, recipientEmail, subject, body, null);
            sendSuccessResponse(resp, emailId, 0);
        } catch (IllegalArgumentException e) {
            JsonUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST, e.getMessage());
        } catch (Exception e) {
            JsonUtil.sendError(resp, HttpServletResponse.SC_INTERNAL_SERVER_ERROR, "Lỗi khi gửi thư: " + e.getMessage());
        }
    }

    private void handleMultipartSend(HttpServletRequest req, HttpServletResponse resp, User currentUser) throws IOException {
        List<EmailAttachment> savedAttachments = new ArrayList<>();
        try {
            String recipientEmail = readPartText(req, "recipientEmail");
            String subject = readPartText(req, "subject");
            String body = readPartText(req, "body");

            if (recipientEmail == null || recipientEmail.isBlank()
                    || subject == null || subject.isBlank()
                    || body == null || body.isBlank()) {
                JsonUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST, "Vui lòng nhập đầy đủ người nhận, tiêu đề và nội dung.");
                return;
            }

            long totalSize = 0L;
            Collection<Part> parts = req.getParts();
            for (Part part : parts) {
                String fieldName = part.getName();
                if (!"files".equals(fieldName) && !"images".equals(fieldName)) {
                    continue;
                }
                String fileName = UploadUtil.extractFileName(part);
                if (fileName == null || fileName.isBlank()) {
                    continue;
                }

                if (savedAttachments.size() >= UploadUtil.MAX_FILE_COUNT) {
                    throw new IllegalArgumentException("Chỉ được đính kèm tối đa " + UploadUtil.MAX_FILE_COUNT + " tệp/ảnh mỗi thư.");
                }

                totalSize += part.getSize();
                if (totalSize > UploadUtil.MAX_TOTAL_SIZE) {
                    throw new IllegalArgumentException("Tổng dung lượng tệp đính kèm vượt quá giới hạn 60 MB.");
                }

                boolean requireImage = "images".equals(fieldName);
                EmailAttachment att = UploadUtil.savePartToDisk(part, requireImage);
                if (att != null) {
                    savedAttachments.add(att);
                }
            }

            int emailId = emailService.sendEmail(currentUser, recipientEmail, subject, body, savedAttachments);
            sendSuccessResponse(resp, emailId, savedAttachments.size());
        } catch (IllegalStateException e) {
            // Tomcat ném IllegalStateException khi vượt @MultipartConfig maxFileSize / maxRequestSize
            UploadUtil.deleteStoredFilesQuietly(savedAttachments);
            JsonUtil.sendError(resp, HttpServletResponse.SC_REQUEST_ENTITY_TOO_LARGE,
                    "Tệp đính kèm vượt quá dung lượng cho phép (tối đa 25 MB/tệp, tổng 60 MB).");
        } catch (IllegalArgumentException e) {
            UploadUtil.deleteStoredFilesQuietly(savedAttachments);
            JsonUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST, e.getMessage());
        } catch (Exception e) {
            UploadUtil.deleteStoredFilesQuietly(savedAttachments);
            JsonUtil.sendError(resp, HttpServletResponse.SC_INTERNAL_SERVER_ERROR, "Lỗi khi gửi thư: " + e.getMessage());
        }
    }

    private String readPartText(HttpServletRequest req, String name) throws Exception {
        Part part = req.getPart(name);
        if (part == null) {
            return req.getParameter(name);
        }
        return new String(part.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
    }

    private void sendSuccessResponse(HttpServletResponse resp, int emailId, int attachmentCount) throws IOException {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("status", "success");
        result.put("message", attachmentCount > 0 ? "Đã gửi thư kèm " + attachmentCount + " tệp đính kèm" : "Đã gửi thư");
        result.put("emailId", emailId);
        JsonUtil.sendJson(resp, HttpServletResponse.SC_OK, result);
    }
}

```

#### `src/main/java/com/webmail/controller/WebSocketConfigurator.java`
```java
package com.webmail.controller;

import javax.servlet.http.HttpSession;
import javax.websocket.HandshakeResponse;
import javax.websocket.server.HandshakeRequest;
import javax.websocket.server.ServerEndpointConfig;

public class WebSocketConfigurator extends ServerEndpointConfig.Configurator {
    public static final String USER_ID_KEY = "userId";

    @Override
    public void modifyHandshake(ServerEndpointConfig sec, HandshakeRequest request, HandshakeResponse response) {
        HttpSession httpSession = (HttpSession) request.getHttpSession();
        if (httpSession != null) {
            Object userIdObj = httpSession.getAttribute(USER_ID_KEY);
            if (userIdObj instanceof Integer) {
                sec.getUserProperties().put(USER_ID_KEY, userIdObj);
            }
        }
    }
}

```

#### `src/main/java/com/webmail/controller/WebSocketEndpoint.java`
```java
package com.webmail.controller;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.webmail.notification.WebSocketSessionManager;
import java.io.IOException;
import javax.websocket.CloseReason;
import javax.websocket.EndpointConfig;
import javax.websocket.OnClose;
import javax.websocket.OnError;
import javax.websocket.OnMessage;
import javax.websocket.OnOpen;
import javax.websocket.Session;
import javax.websocket.server.ServerEndpoint;

@ServerEndpoint(value = "/ws", configurator = WebSocketConfigurator.class)
public class WebSocketEndpoint {

    private final WebSocketSessionManager sessionManager = WebSocketSessionManager.getInstance();

    @OnOpen
    public void onOpen(Session session, EndpointConfig config) {
        Object userIdObj = config.getUserProperties().get(WebSocketConfigurator.USER_ID_KEY);
        if (!(userIdObj instanceof Integer)) {
            try {
                session.close(new CloseReason(CloseReason.CloseCodes.VIOLATED_POLICY, "Unauthenticated"));
            } catch (IOException ignored) {
            }
            return;
        }
        int userId = (Integer) userIdObj;
        session.getUserProperties().put(WebSocketConfigurator.USER_ID_KEY, userId);
        sessionManager.addSession(userId, session);
    }

    @OnMessage
    public void onMessage(String message, Session session) {
        if (message == null || message.isBlank()) {
            return;
        }
        String trimmed = message.trim();
        if ("PING".equalsIgnoreCase(trimmed)) {
            sendPong(session);
            return;
        }
        try {
            JsonObject obj = JsonParser.parseString(trimmed).getAsJsonObject();
            if (obj.has("type") && "PING".equalsIgnoreCase(obj.get("type").getAsString())) {
                sendPong(session);
            }
        } catch (Exception ignored) {
            // Bỏ qua các thông điệp không đúng định dạng
        }
    }

    @OnClose
    public void onClose(Session session) {
        Object userIdObj = session.getUserProperties().get(WebSocketConfigurator.USER_ID_KEY);
        if (userIdObj instanceof Integer) {
            sessionManager.removeSession((Integer) userIdObj, session);
        }
    }

    @OnError
    public void onError(Session session, Throwable throwable) {
        if (session != null) {
            Object userIdObj = session.getUserProperties().get(WebSocketConfigurator.USER_ID_KEY);
            if (userIdObj instanceof Integer) {
                sessionManager.removeSession((Integer) userIdObj, session);
            }
        }
    }

    private void sendPong(Session session) {
        if (session != null && session.isOpen()) {
            synchronized (session) {
                try {
                    session.getBasicRemote().sendText("{\"type\":\"PONG\"}");
                } catch (IOException ignored) {
                }
            }
        }
    }
}

```

