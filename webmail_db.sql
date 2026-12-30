CREATE DATABASE IF NOT EXISTS webmail_db CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
USE webmail_db;

-- Xóa bảng cũ theo thứ tự khóa ngoại (nếu chạy lại script từ đầu)
DROP TABLE IF EXISTS user_notifications;
DROP TABLE IF EXISTS group_messages;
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

-- 2. Bảng nội dung thư (hỗ trợ chuỗi hội thoại Thread qua parent_id & thread_id)
CREATE TABLE emails (
    id INT AUTO_INCREMENT PRIMARY KEY,
    sender_id INT NOT NULL,
    parent_id INT NULL,
    thread_id INT NULL,
    subject VARCHAR(255) NOT NULL,
    body TEXT NOT NULL,
    sent_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    FOREIGN KEY (sender_id) REFERENCES users(id) ON DELETE CASCADE,
    FOREIGN KEY (parent_id) REFERENCES emails(id) ON DELETE SET NULL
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
    last_read_message_id INT NOT NULL DEFAULT 0,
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

-- 7. Bảng tin nhắn phòng Chat nhóm 2 chiều (PurrChat v2)
CREATE TABLE group_messages (
    id INT AUTO_INCREMENT PRIMARY KEY,
    group_id INT NOT NULL,
    sender_id INT NOT NULL,
    content TEXT NOT NULL,
    attachment_name VARCHAR(255) NULL,
    stored_name VARCHAR(255) NULL,
    content_type VARCHAR(120) NULL,
    file_size BIGINT DEFAULT 0,
    is_image BOOLEAN NOT NULL DEFAULT FALSE,
    sent_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    FOREIGN KEY (group_id) REFERENCES notification_groups(id) ON DELETE CASCADE,
    FOREIGN KEY (sender_id) REFERENCES users(id) ON DELETE CASCADE
) ENGINE=InnoDB;

-- 8. Bảng lưu lịch sử thông báo người dùng (Trung tâm Thông báo)
CREATE TABLE user_notifications (
    id INT AUTO_INCREMENT PRIMARY KEY,
    user_id INT NOT NULL,
    type VARCHAR(40) NOT NULL,
    title VARCHAR(255) NOT NULL,
    message VARCHAR(500) NOT NULL,
    ref_id INT NULL,
    is_read BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
) ENGINE=InnoDB;

-- Dữ liệu mẫu tài khoản (mật khẩu mặc định đã xác thực jBCrypt: 123456)
INSERT INTO users (email, password_hash, full_name, role) VALUES
('user1@webmail.com', '$2a$10$pxSew7WYctE/SEjjKZuUpO1kWZC88uYeRjfWpQbH2epk3u3gKuqES', 'Nguyễn Văn A', 'ADMIN'),
('user2@webmail.com', '$2a$10$pxSew7WYctE/SEjjKZuUpO1kWZC88uYeRjfWpQbH2epk3u3gKuqES', 'Trần Thị B', 'USER'),
('user3@webmail.com', '$2a$10$pxSew7WYctE/SEjjKZuUpO1kWZC88uYeRjfWpQbH2epk3u3gKuqES', 'Lê Minh Cường', 'USER'),
('user4@webmail.com', '$2a$10$pxSew7WYctE/SEjjKZuUpO1kWZC88uYeRjfWpQbH2epk3u3gKuqES', 'Phạm Thu Hà', 'USER'),
('user5@webmail.com', '$2a$10$pxSew7WYctE/SEjjKZuUpO1kWZC88uYeRjfWpQbH2epk3u3gKuqES', 'Hoàng Quốc Bảo', 'USER');

-- Dữ liệu mẫu kênh nhóm thông báo
INSERT INTO notification_groups (name, description, created_by) VALUES
('General', 'Kênh thông báo chung toàn hệ thống', 1);

INSERT INTO group_members (group_id, user_id) VALUES
(1, 1),
(1, 2),
(1, 3),
(1, 4),
(1, 5);

-- Dữ liệu mẫu email ban đầu
INSERT INTO emails (sender_id, subject, body) VALUES
(1, 'Chào mừng đến với PurrChat', 'Xin chào Trần Thị B,\n\nChào mừng bạn tham gia hệ thống PurrChat. Thư mới sẽ được đẩy tức thì qua WebSocket mà không cần tải lại trang!'),
(2, 'Xác nhận nhận thông báo Real-time', 'Chào Nguyễn Văn A,\n\nMình đã nhận được thư chào mừng và sẵn sàng kiểm thử tính năng gửi thông báo theo kênh nhóm General.');

INSERT INTO email_recipients (email_id, recipient_id, is_read, is_starred, is_deleted) VALUES
(1, 2, FALSE, TRUE, FALSE),
(2, 1, FALSE, FALSE, FALSE);
