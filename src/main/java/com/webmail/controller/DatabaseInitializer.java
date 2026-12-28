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
                        + "(1, 'Chào mừng đến với WebmailRealtime', 'Xin chào Trần Thị B,\\n\\nHệ thống WebmailRealtime đã sẵn sàng hoạt động thời gian thực qua WebSocket!'), "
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
