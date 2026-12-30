package com.webmail.controller;

import com.webmail.util.DBContext;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import javax.servlet.ServletContextEvent;
import javax.servlet.ServletContextListener;
import javax.servlet.annotation.WebListener;

/**
 * Tự động tạo đầy đủ 7 bảng chuẩn 3NF, tự migrate các cột mới (parent_id, thread_id)
 * không mất dữ liệu cũ và nạp dữ liệu mẫu khi CSDL còn trống (Local & Railway MySQL).
 */
@WebListener
public class DatabaseInitializer implements ServletContextListener {

    private static final String DEFAULT_HASH_123456 =
            "$2a$10$pxSew7WYctE/SEjjKZuUpO1kWZC88uYeRjfWpQbH2epk3u3gKuqES";

    @Override
    public void contextInitialized(ServletContextEvent sce) {
        initializeIfNeeded();
    }

    private static boolean columnExists(Connection conn, String tableName, String columnName) throws SQLException {
        String sql = "SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS "
                + "WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = ? AND COLUMN_NAME = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, tableName);
            ps.setString(2, columnName);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() && rs.getInt(1) > 0;
            }
        }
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
                    + "parent_id INT NULL, "
                    + "thread_id INT NULL, "
                    + "subject VARCHAR(255) NOT NULL, "
                    + "body TEXT NOT NULL, "
                    + "sent_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP, "
                    + "FOREIGN KEY (sender_id) REFERENCES users(id) ON DELETE CASCADE, "
                    + "FOREIGN KEY (parent_id) REFERENCES emails(id) ON DELETE SET NULL"
                    + ") ENGINE=InnoDB");

            // Tự động migrate cột parent_id & thread_id nếu bảng emails đã tồn tại từ bản cũ
            if (!columnExists(conn, "emails", "parent_id")) {
                st.executeUpdate("ALTER TABLE emails ADD COLUMN parent_id INT NULL AFTER sender_id");
            }
            if (!columnExists(conn, "emails", "thread_id")) {
                st.executeUpdate("ALTER TABLE emails ADD COLUMN thread_id INT NULL AFTER parent_id");
            }
            st.executeUpdate("UPDATE emails SET thread_id = id WHERE thread_id IS NULL");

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
                    + "last_read_message_id INT NOT NULL DEFAULT 0, "
                    + "joined_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP, "
                    + "PRIMARY KEY (group_id, user_id), "
                    + "FOREIGN KEY (group_id) REFERENCES notification_groups(id) ON DELETE CASCADE, "
                    + "FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE"
                    + ") ENGINE=InnoDB");

            if (!columnExists(conn, "group_members", "last_read_message_id")) {
                st.executeUpdate("ALTER TABLE group_members ADD COLUMN last_read_message_id INT NOT NULL DEFAULT 0 AFTER user_id");
            }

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

            st.executeUpdate(
                    "CREATE TABLE IF NOT EXISTS group_messages ("
                    + "id INT AUTO_INCREMENT PRIMARY KEY, "
                    + "group_id INT NOT NULL, "
                    + "sender_id INT NOT NULL, "
                    + "content TEXT NOT NULL, "
                    + "attachment_name VARCHAR(255) NULL, "
                    + "stored_name VARCHAR(255) NULL, "
                    + "content_type VARCHAR(120) NULL, "
                    + "file_size BIGINT DEFAULT 0, "
                    + "is_image BOOLEAN NOT NULL DEFAULT FALSE, "
                    + "sent_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP, "
                    + "FOREIGN KEY (group_id) REFERENCES notification_groups(id) ON DELETE CASCADE, "
                    + "FOREIGN KEY (sender_id) REFERENCES users(id) ON DELETE CASCADE"
                    + ") ENGINE=InnoDB");

            st.executeUpdate(
                    "CREATE TABLE IF NOT EXISTS user_notifications ("
                    + "id INT AUTO_INCREMENT PRIMARY KEY, "
                    + "user_id INT NOT NULL, "
                    + "type VARCHAR(40) NOT NULL, "
                    + "title VARCHAR(255) NOT NULL, "
                    + "message VARCHAR(500) NOT NULL, "
                    + "ref_id INT NULL, "
                    + "is_read BOOLEAN NOT NULL DEFAULT FALSE, "
                    + "created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP, "
                    + "FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE"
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
                        + "('user2@webmail.com', '" + DEFAULT_HASH_123456 + "', 'Trần Thị B', 'USER'), "
                        + "('user3@webmail.com', '" + DEFAULT_HASH_123456 + "', 'Lê Minh Cường', 'USER'), "
                        + "('user4@webmail.com', '" + DEFAULT_HASH_123456 + "', 'Phạm Thu Hà', 'USER'), "
                        + "('user5@webmail.com', '" + DEFAULT_HASH_123456 + "', 'Hoàng Quốc Bảo', 'USER')");

                st.executeUpdate(
                        "INSERT IGNORE INTO notification_groups (name, description, created_by) VALUES "
                        + "('General', 'Kênh thông báo chung toàn hệ thống', 1)");

                st.executeUpdate(
                        "INSERT IGNORE INTO group_members (group_id, user_id) VALUES (1, 1), (1, 2), (1, 3), (1, 4), (1, 5)");

                st.executeUpdate(
                        "INSERT INTO emails (sender_id, subject, body) VALUES "
                        + "(1, 'Chào mừng đến với PurrChat', 'Xin chào Trần Thị B,\\n\\nHệ thống PurrChat đã sẵn sàng hoạt động thời gian thực qua WebSocket!'), "
                        + "(2, 'Xác nhận nhận thông báo Real-time', 'Chào Nguyễn Văn A,\\n\\nMình đã nhận được thư chào mừng và sẵn sàng kiểm thử tính năng gửi thông báo theo kênh nhóm General.')");

                st.executeUpdate("UPDATE emails SET thread_id = id WHERE thread_id IS NULL");

                st.executeUpdate(
                        "INSERT INTO email_recipients (email_id, recipient_id, is_read, is_starred, is_deleted) VALUES "
                        + "(1, 2, FALSE, TRUE, FALSE), "
                        + "(2, 1, FALSE, FALSE, FALSE)");

                st.executeUpdate(
                        "INSERT INTO group_messages (group_id, sender_id, content) VALUES "
                        + "(1, 1, 'Chào mừng mọi người đến với phòng chat nhóm General của PurrChat!')");

                System.out.println("[DatabaseInitializer] Đã khởi tạo 7 bảng và dữ liệu mẫu thành công.");
            }
        } catch (SQLException e) {
            System.err.println("[DatabaseInitializer] Lỗi khởi tạo CSDL: " + e.getMessage());
        }
    }
}
