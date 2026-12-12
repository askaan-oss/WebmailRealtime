# PROMPT THIẾT LẬP BASE PROJECT (SKELETON) — WEBMAIL REALTIME

> **Hướng dẫn sử dụng:** Sao chép toàn bộ nội dung dưới đây và dán vào cửa sổ chat của AI Agent (GitHub Copilot, Cursor, Windsurf hoặc Antigravity) đang mở tại thư mục gốc của dự án `WebmailRealtime`.

---

Hãy thực hiện thiết lập cấu trúc thư mục và tạo các file khung (Skeleton Code) cho dự án Java Maven Web Application `WebmailRealtime` (Java EE 8, target Java 17, Apache Tomcat 9.0.125) theo đúng các yêu cầu sau:

## 1. Dọn dẹp file mẫu mặc định của NetBeans

Xóa các file mẫu JAX-RS mặc định nếu còn tồn tại:

* `src/main/java/com/webmail/JAXRSConfiguration.java`
* `src/main/java/com/webmail/resources/JavaEE8Resource.java`

## 2. Tạo cấu trúc thư mục tài nguyên tĩnh (Frontend)

Tạo đầy đủ các thư mục và file rỗng dưới `src/main/webapp/`:

* `src/main/webapp/assets/css/style.css`
* `src/main/webapp/assets/js/api.js`
* `src/main/webapp/assets/js/websocket.js`
* `src/main/webapp/assets/js/app.js`

## 3. Tạo 6 file Java Model & Interface dùng chung (Hợp đồng giao tiếp)

Tạo các file dưới `src/main/java/com/webmail/` với nội dung chính xác như sau:

### File 1: `src/main/java/com/webmail/model/User.java`

```java
package com.webmail.model;

import java.sql.Timestamp;

public class User {
    private int id;
    private String email;
    private String passwordHash;
    private String fullName;
    private Timestamp createdAt;

    public User() {}

    public User(int id, String email, String passwordHash, String fullName, Timestamp createdAt) {
        this.id = id;
        this.email = email;
        this.passwordHash = passwordHash;
        this.fullName = fullName;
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
    public Timestamp getCreatedAt() { return createdAt; }
    public void setCreatedAt(Timestamp createdAt) { this.createdAt = createdAt; }
}
```

### File 2: `src/main/java/com/webmail/model/Email.java`

```java
package com.webmail.model;

import java.sql.Timestamp;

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
}
```

### File 3: `src/main/java/com/webmail/model/EmailNotificationDTO.java`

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

### File 4: `src/main/java/com/webmail/dao/IUserDAO.java`

```java
package com.webmail.dao;

import com.webmail.model.User;

public interface IUserDAO {
    User findByEmail(String email);
    User findById(int id);
    boolean createUser(User user);
}
```

### File 5: `src/main/java/com/webmail/dao/IEmailDAO.java`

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

### File 6: `src/main/java/com/webmail/notification/NotificationSender.java`

```java
package com.webmail.notification;

import com.webmail.model.EmailNotificationDTO;

public interface NotificationSender {
    void sendNewEmailNotification(int recipientUserId, EmailNotificationDTO notification);
}
```

## 4. Tạo các thư mục rỗng phân quyền nhóm (kèm `.gitkeep` để Git theo dõi)

Tạo các file `.gitkeep` rỗng trong các thư mục sau:

* `src/main/java/com/webmail/util/.gitkeep`
* `src/main/java/com/webmail/service/.gitkeep`
* `src/main/java/com/webmail/controller/.gitkeep`

## 5. Tạo file cấu hình Git và Kịch bản CSDL tại thư mục gốc (`WebmailRealtime/`)

### File `.gitignore`

```text
target/
nbproject/private/
.nb-gradle/
*.log
.DS_Store
.idea/
.vscode/
```

### File `webmail_db.sql`

```sql
CREATE DATABASE IF NOT EXISTS webmail_db CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
USE webmail_db;

CREATE TABLE users (
    id INT AUTO_INCREMENT PRIMARY KEY,
    email VARCHAR(100) NOT NULL UNIQUE,
    password_hash VARCHAR(255) NOT NULL,
    full_name VARCHAR(100) NOT NULL,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB;

CREATE TABLE emails (
    id INT AUTO_INCREMENT PRIMARY KEY,
    sender_id INT NOT NULL,
    subject VARCHAR(255) NOT NULL,
    body TEXT NOT NULL,
    sent_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    FOREIGN KEY (sender_id) REFERENCES users(id) ON DELETE CASCADE
) ENGINE=InnoDB;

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

INSERT INTO users (email, password_hash, full_name) VALUES
('user1@webmail.com', '$2a$10$N9qo8uLOickgx2ZMRZoMyeIjZAgcfl7p92ldGxad68LJZdL17lhWy', 'Nguyễn Văn A'),
('user2@webmail.com', '$2a$10$N9qo8uLOickgx2ZMRZoMyeIjZAgcfl7p92ldGxad68LJZdL17lhWy', 'Trần Thị B');
```

## 6. Kiểm tra biên dịch

Sau khi tạo xong toàn bộ các file trên, hãy chạy lệnh `mvn clean compile` để xác nhận dự án biên dịch thành công (`BUILD SUCCESS`) và không còn lỗi cú pháp.