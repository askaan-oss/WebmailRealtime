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
