package com.webmail.dao;

import com.webmail.model.NotificationGroup;
import com.webmail.util.DBContext;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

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
}
