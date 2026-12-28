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
