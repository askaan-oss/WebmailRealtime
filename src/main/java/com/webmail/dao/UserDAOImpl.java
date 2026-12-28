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
