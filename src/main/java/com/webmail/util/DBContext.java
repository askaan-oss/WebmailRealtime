package com.webmail.util;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;

public class DBContext {
    private static final String DB_URL = "jdbc:mysql://localhost:3306/webmail_db?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=Asia/Ho_Chi_Minh&characterEncoding=UTF-8";
    private static final String DB_USER = "root";
    private static final String DB_PASS = ""; // Mặc định XAMPP để trống; nếu máy khác có đặt mật khẩu thì điền vào đây

    public static Connection getConnection() throws SQLException {
        try {
            Class.forName("com.mysql.cj.jdbc.Driver");
            return DriverManager.getConnection(DB_URL, DB_USER, DB_PASS);
        } catch (ClassNotFoundException e) {
            throw new SQLException("Không tìm thấy MySQL JDBC Driver!", e);
        }
    }

    // Chạy thử trực tiếp file này trên NetBeans (Shift + F6) để kiểm tra kết nối
    public static void main(String[] args) {
        try (Connection conn = getConnection()) {
            if (conn != null && !conn.isClosed()) {
                System.out.println("KET NOI THANH CONG TOI DATABASE webmail_db!");
            }
        } catch (SQLException e) {
            System.err.println("LOI KET NOI DATABASE: " + e.getMessage());
        }
    }
}
