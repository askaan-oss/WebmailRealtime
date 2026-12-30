package com.webmail.dao;

import com.webmail.model.UserNotification;
import com.webmail.util.DBContext;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

public class NotificationDAOImpl {

    public void saveNotificationsForUsers(List<Integer> userIds, String type, String title, String message, Integer refId) {
        if (userIds == null || userIds.isEmpty()) {
            return;
        }
        String sql = "INSERT INTO user_notifications (user_id, type, title, message, ref_id) VALUES (?, ?, ?, ?, ?)";
        String safeTitle = truncate(title, 250);
        String safeMsg = truncate(message, 480);

        Set<Integer> uniqueIds = new LinkedHashSet<>(userIds);
        try (Connection conn = DBContext.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            for (Integer uid : uniqueIds) {
                if (uid == null || uid <= 0) continue;
                ps.setInt(1, uid);
                ps.setString(2, type);
                ps.setString(3, safeTitle);
                ps.setString(4, safeMsg);
                if (refId != null) {
                    ps.setInt(5, refId);
                } else {
                    ps.setNull(5, Types.INTEGER);
                }
                ps.addBatch();
            }
            ps.executeBatch();
        } catch (SQLException e) {
            System.err.println("[NotificationDAOImpl] saveNotificationsForUsers error: " + e.getMessage());
        }
    }

    public List<UserNotification> getRecentByUserId(int userId, int limit) {
        List<UserNotification> list = new ArrayList<>();
        String sql = "SELECT id, user_id, type, title, message, ref_id, is_read, created_at "
                + "FROM user_notifications WHERE user_id = ? "
                + "ORDER BY created_at DESC, id DESC LIMIT ?";
        try (Connection conn = DBContext.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, userId);
            ps.setInt(2, Math.max(1, Math.min(limit, 50)));
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    UserNotification n = new UserNotification();
                    n.setId(rs.getInt("id"));
                    n.setUserId(rs.getInt("user_id"));
                    n.setType(rs.getString("type"));
                    n.setTitle(rs.getString("title"));
                    n.setMessage(rs.getString("message"));
                    int rid = rs.getInt("ref_id");
                    n.setRefId(rs.wasNull() ? null : rid);
                    n.setRead(rs.getBoolean("is_read"));
                    n.setCreatedAt(rs.getTimestamp("created_at"));
                    list.add(n);
                }
            }
        } catch (SQLException e) {
            System.err.println("[NotificationDAOImpl] getRecentByUserId error: " + e.getMessage());
        }
        return list;
    }

    public int countUnread(int userId) {
        String sql = "SELECT COUNT(*) FROM user_notifications WHERE user_id = ? AND is_read = FALSE";
        try (Connection conn = DBContext.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return rs.getInt(1);
                }
            }
        } catch (SQLException e) {
            System.err.println("[NotificationDAOImpl] countUnread error: " + e.getMessage());
        }
        return 0;
    }

    public boolean markAsRead(int notificationId, int userId) {
        String sql = "UPDATE user_notifications SET is_read = TRUE WHERE id = ? AND user_id = ?";
        try (Connection conn = DBContext.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, notificationId);
            ps.setInt(2, userId);
            return ps.executeUpdate() > 0;
        } catch (SQLException e) {
            System.err.println("[NotificationDAOImpl] markAsRead error: " + e.getMessage());
            return false;
        }
    }

    public void markAllAsRead(int userId) {
        String sql = "UPDATE user_notifications SET is_read = TRUE WHERE user_id = ? AND is_read = FALSE";
        try (Connection conn = DBContext.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, userId);
            ps.executeUpdate();
        } catch (SQLException e) {
            System.err.println("[NotificationDAOImpl] markAllAsRead error: " + e.getMessage());
        }
    }

    private String truncate(String s, int maxLen) {
        if (s == null) return "";
        String clean = s.replaceAll("\\s+", " ").trim();
        return clean.length() > maxLen ? clean.substring(0, maxLen) + "..." : clean;
    }
}
