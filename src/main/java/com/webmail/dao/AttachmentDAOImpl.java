package com.webmail.dao;

import com.webmail.model.EmailAttachment;
import com.webmail.util.DBContext;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class AttachmentDAOImpl {

    private EmailAttachment mapRow(ResultSet rs) throws SQLException {
        EmailAttachment att = new EmailAttachment();
        att.setId(rs.getInt("id"));
        att.setEmailId(rs.getInt("email_id"));
        att.setFileName(rs.getString("file_name"));
        att.setStoredName(rs.getString("stored_name"));
        att.setContentType(rs.getString("content_type"));
        att.setFileSize(rs.getLong("file_size"));
        att.setImage(rs.getBoolean("is_image"));
        att.setCreatedAt(rs.getTimestamp("created_at"));
        return att;
    }

    public void saveAttachments(int emailId, List<EmailAttachment> attachments) {
        if (attachments == null || attachments.isEmpty()) {
            return;
        }
        String sql = "INSERT INTO email_attachments (email_id, file_name, stored_name, content_type, file_size, is_image) "
                + "VALUES (?, ?, ?, ?, ?, ?)";
        try (Connection conn = DBContext.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            for (EmailAttachment att : attachments) {
                ps.setInt(1, emailId);
                ps.setString(2, att.getFileName());
                ps.setString(3, att.getStoredName());
                ps.setString(4, att.getContentType());
                ps.setLong(5, att.getFileSize());
                ps.setBoolean(6, att.isImage());
                ps.executeUpdate();
                try (ResultSet keys = ps.getGeneratedKeys()) {
                    if (keys.next()) {
                        att.setId(keys.getInt(1));
                        att.setEmailId(emailId);
                    }
                }
            }
        } catch (SQLException e) {
            System.err.println("[AttachmentDAOImpl] saveAttachments error: " + e.getMessage());
            throw new IllegalStateException("Không thể lưu thông tin tệp đính kèm: " + e.getMessage());
        }
    }

    public Map<Integer, List<EmailAttachment>> findByEmailIds(List<Integer> emailIds) {
        Map<Integer, List<EmailAttachment>> map = new HashMap<>();
        if (emailIds == null || emailIds.isEmpty()) {
            return map;
        }

        String placeholders = String.join(",", Collections.nCopies(emailIds.size(), "?"));
        String sql = "SELECT id, email_id, file_name, stored_name, content_type, file_size, is_image, created_at "
                + "FROM email_attachments WHERE email_id IN (" + placeholders + ") ORDER BY id ASC";

        try (Connection conn = DBContext.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            for (int i = 0; i < emailIds.size(); i++) {
                ps.setInt(i + 1, emailIds.get(i));
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    EmailAttachment att = mapRow(rs);
                    map.computeIfAbsent(att.getEmailId(), k -> new ArrayList<>()).add(att);
                }
            }
        } catch (SQLException e) {
            System.err.println("[AttachmentDAOImpl] findByEmailIds error: " + e.getMessage());
        }
        return map;
    }

    public EmailAttachment findByIdForUser(int attachmentId, int userId) {
        String sql = "SELECT a.id, a.email_id, a.file_name, a.stored_name, a.content_type, a.file_size, a.is_image, a.created_at "
                + "FROM email_attachments a "
                + "INNER JOIN emails e ON a.email_id = e.id "
                + "LEFT JOIN email_recipients er ON e.id = er.email_id AND er.recipient_id = ? "
                + "WHERE a.id = ? AND (e.sender_id = ? OR er.recipient_id = ?) "
                + "LIMIT 1";
        try (Connection conn = DBContext.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, userId);
            ps.setInt(2, attachmentId);
            ps.setInt(3, userId);
            ps.setInt(4, userId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return mapRow(rs);
                }
            }
        } catch (SQLException e) {
            System.err.println("[AttachmentDAOImpl] findByIdForUser error: " + e.getMessage());
        }
        return null;
    }
}
