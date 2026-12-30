package com.webmail.dao;

import com.webmail.model.GroupMessage;
import com.webmail.model.NotificationGroup;
import com.webmail.util.DBContext;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.Collections;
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
                groups.add(mapGroup(rs));
            }
        } catch (SQLException e) {
            System.err.println("[GroupDAOImpl] getAllGroups error: " + e.getMessage());
        }
        return groups;
    }

    public List<NotificationGroup> getAllGroupsForUser(int userId) {
        List<NotificationGroup> groups = new ArrayList<>();
        String sql = "SELECT g.id, g.name, g.description, g.created_by, g.created_at, "
                + "(SELECT COUNT(*) FROM group_members gm2 WHERE gm2.group_id = g.id) AS member_count, "
                + "(SELECT COUNT(*) FROM group_messages msg "
                + " WHERE msg.group_id = g.id AND msg.sender_id <> ? "
                + " AND msg.id > COALESCE(gm_self.last_read_message_id, 0)) AS unread_count "
                + "FROM notification_groups g "
                + "LEFT JOIN group_members gm_self ON g.id = gm_self.group_id AND gm_self.user_id = ? "
                + "ORDER BY g.id ASC";
        try (Connection conn = DBContext.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, userId);
            ps.setInt(2, userId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    groups.add(mapGroupWithUnread(rs));
                }
            }
        } catch (SQLException e) {
            System.err.println("[GroupDAOImpl] getAllGroupsForUser error: " + e.getMessage());
        }
        return groups;
    }

    public List<NotificationGroup> getGroupsForUser(int userId) {
        List<NotificationGroup> groups = new ArrayList<>();
        String sql = "SELECT g.id, g.name, g.description, g.created_by, g.created_at, "
                + "(SELECT COUNT(*) FROM group_members gm2 WHERE gm2.group_id = g.id) AS member_count, "
                + "(SELECT COUNT(*) FROM group_messages msg "
                + " WHERE msg.group_id = g.id AND msg.sender_id <> ? "
                + " AND msg.id > COALESCE(gm.last_read_message_id, 0)) AS unread_count "
                + "FROM notification_groups g "
                + "INNER JOIN group_members gm ON g.id = gm.group_id "
                + "WHERE gm.user_id = ? "
                + "ORDER BY g.id ASC";
        try (Connection conn = DBContext.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, userId);
            ps.setInt(2, userId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    groups.add(mapGroupWithUnread(rs));
                }
            }
        } catch (SQLException e) {
            System.err.println("[GroupDAOImpl] getGroupsForUser error: " + e.getMessage());
        }
        return groups;
    }

    private NotificationGroup mapGroupWithUnread(ResultSet rs) throws SQLException {
        NotificationGroup g = mapGroup(rs);
        g.setUnreadCount(rs.getInt("unread_count"));
        return g;
    }

    public void markGroupRead(int groupId, int userId) {
        String sql = "UPDATE group_members SET last_read_message_id = "
                + "COALESCE((SELECT MAX(id) FROM group_messages WHERE group_id = ?), 0) "
                + "WHERE group_id = ? AND user_id = ?";
        try (Connection conn = DBContext.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, groupId);
            ps.setInt(2, groupId);
            ps.setInt(3, userId);
            ps.executeUpdate();
        } catch (SQLException e) {
            System.err.println("[GroupDAOImpl] markGroupRead error: " + e.getMessage());
        }
    }

    private NotificationGroup mapGroup(ResultSet rs) throws SQLException {
        NotificationGroup g = new NotificationGroup();
        g.setId(rs.getInt("id"));
        g.setName(rs.getString("name"));
        g.setDescription(rs.getString("description"));
        g.setCreatedBy(rs.getInt("created_by"));
        g.setMemberCount(rs.getInt("member_count"));
        g.setCreatedAt(rs.getTimestamp("created_at"));
        return g;
    }

    public boolean isMember(int groupId, int userId) {
        String sql = "SELECT 1 FROM group_members WHERE group_id = ? AND user_id = ? LIMIT 1";
        try (Connection conn = DBContext.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, groupId);
            ps.setInt(2, userId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        } catch (SQLException e) {
            System.err.println("[GroupDAOImpl] isMember error: " + e.getMessage());
            return false;
        }
    }

    public NotificationGroup findGroupById(int groupId) {
        String sql = "SELECT g.id, g.name, g.description, g.created_by, g.created_at, "
                + "(SELECT COUNT(*) FROM group_members gm WHERE gm.group_id = g.id) AS member_count "
                + "FROM notification_groups g WHERE g.id = ? LIMIT 1";
        try (Connection conn = DBContext.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, groupId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return mapGroup(rs);
                }
            }
        } catch (SQLException e) {
            System.err.println("[GroupDAOImpl] findGroupById error: " + e.getMessage());
        }
        return null;
    }

    public boolean deleteGroup(int groupId) {
        String sql = "DELETE FROM notification_groups WHERE id = ?";
        try (Connection conn = DBContext.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, groupId);
            return ps.executeUpdate() > 0;
        } catch (SQLException e) {
            System.err.println("[GroupDAOImpl] deleteGroup error: " + e.getMessage());
            return false;
        }
    }

    public boolean removeMember(int groupId, int userId) {
        String sql = "DELETE FROM group_members WHERE group_id = ? AND user_id = ?";
        try (Connection conn = DBContext.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, groupId);
            ps.setInt(2, userId);
            return ps.executeUpdate() > 0;
        } catch (SQLException e) {
            System.err.println("[GroupDAOImpl] removeMember error: " + e.getMessage());
            return false;
        }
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
                uniqueMembers.add(createdBy);
                if (memberIds != null) {
                    for (Integer id : memberIds) {
                        if (id != null && id > 0) {
                            uniqueMembers.add(id);
                        }
                    }
                }

                try (PreparedStatement psMember = conn.prepareStatement(insertMemberSql)) {
                    for (Integer uid : uniqueMembers) {
                        psMember.setInt(1, groupId);
                        psMember.setInt(2, uid);
                        psMember.addBatch();
                    }
                    psMember.executeBatch();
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

    public GroupMessage saveGroupMessage(GroupMessage msg) {
        String sql = "INSERT INTO group_messages "
                + "(group_id, sender_id, content, attachment_name, stored_name, content_type, file_size, is_image) "
                + "VALUES (?, ?, ?, ?, ?, ?, ?, ?)";
        try (Connection conn = DBContext.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setInt(1, msg.getGroupId());
            ps.setInt(2, msg.getSenderId());
            ps.setString(3, msg.getContent());
            ps.setString(4, msg.getAttachmentName());
            ps.setString(5, msg.getStoredName());
            ps.setString(6, msg.getContentType());
            ps.setLong(7, msg.getFileSize());
            ps.setBoolean(8, msg.isImage());
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) {
                    msg.setId(keys.getInt(1));
                }
            }
            msg.setSentAt(new Timestamp(System.currentTimeMillis()));
            return msg;
        } catch (SQLException e) {
            System.err.println("[GroupDAOImpl] saveGroupMessage error: " + e.getMessage());
            throw new IllegalStateException("Không thể lưu tin nhắn nhóm: " + e.getMessage());
        }
    }

    public List<GroupMessage> getGroupMessages(int groupId, int limit) {
        List<GroupMessage> list = new ArrayList<>();
        String sql = "SELECT m.id, m.group_id, m.sender_id, u.full_name AS sender_name, u.email AS sender_email, "
                + "m.content, m.attachment_name, m.stored_name, m.content_type, m.file_size, m.is_image, m.sent_at "
                + "FROM group_messages m "
                + "INNER JOIN users u ON m.sender_id = u.id "
                + "WHERE m.group_id = ? "
                + "ORDER BY m.sent_at DESC, m.id DESC "
                + "LIMIT ?";
        try (Connection conn = DBContext.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, groupId);
            ps.setInt(2, Math.max(1, Math.min(limit, 200)));
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(mapGroupMessage(rs));
                }
            }
        } catch (SQLException e) {
            System.err.println("[GroupDAOImpl] getGroupMessages error: " + e.getMessage());
        }
        Collections.reverse(list);
        return list;
    }

    public GroupMessage findGroupMessageByIdForUser(int messageId, int userId) {
        String sql = "SELECT m.id, m.group_id, m.sender_id, u.full_name AS sender_name, u.email AS sender_email, "
                + "m.content, m.attachment_name, m.stored_name, m.content_type, m.file_size, m.is_image, m.sent_at "
                + "FROM group_messages m "
                + "INNER JOIN users u ON m.sender_id = u.id "
                + "INNER JOIN group_members gm ON m.group_id = gm.group_id AND gm.user_id = ? "
                + "WHERE m.id = ? AND m.stored_name IS NOT NULL LIMIT 1";
        try (Connection conn = DBContext.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, userId);
            ps.setInt(2, messageId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return mapGroupMessage(rs);
                }
            }
        } catch (SQLException e) {
            System.err.println("[GroupDAOImpl] findGroupMessageByIdForUser error: " + e.getMessage());
        }
        return null;
    }

    private GroupMessage mapGroupMessage(ResultSet rs) throws SQLException {
        GroupMessage m = new GroupMessage();
        m.setId(rs.getInt("id"));
        m.setGroupId(rs.getInt("group_id"));
        m.setSenderId(rs.getInt("sender_id"));
        m.setSenderName(rs.getString("sender_name"));
        m.setSenderEmail(rs.getString("sender_email"));
        m.setContent(rs.getString("content"));
        m.setAttachmentName(rs.getString("attachment_name"));
        m.setStoredName(rs.getString("stored_name"));
        m.setContentType(rs.getString("content_type"));
        m.setFileSize(rs.getLong("file_size"));
        m.setImage(rs.getBoolean("is_image"));
        m.setSentAt(rs.getTimestamp("sent_at"));
        return m;
    }
}
