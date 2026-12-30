package com.webmail.dao;

import com.webmail.model.Email;
import com.webmail.model.EmailAttachment;
import com.webmail.util.DBContext;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

public class EmailDAOImpl implements IEmailDAO {
    private final AttachmentDAOImpl attachmentDAO = new AttachmentDAOImpl();

    @Override
    public int saveEmail(int senderId, int recipientId, String subject, String body) {
        return saveGroupEmail(senderId, Collections.singletonList(recipientId), subject, body, null);
    }

    public int saveGroupEmail(int senderId, List<Integer> recipientIds, String subject, String body) {
        return saveGroupEmail(senderId, recipientIds, subject, body, null);
    }

    public int saveGroupEmail(int senderId, List<Integer> recipientIds, String subject, String body, Integer parentId) {
        if (recipientIds == null || recipientIds.isEmpty()) {
            return -1;
        }
        String findThreadSql = "SELECT COALESCE(thread_id, id) AS tid FROM emails WHERE id = ?";
        String insertEmailSql = "INSERT INTO emails (sender_id, parent_id, thread_id, subject, body) VALUES (?, ?, ?, ?, ?)";
        String updateThreadSql = "UPDATE emails SET thread_id = ? WHERE id = ?";
        String insertRecipientSql = "INSERT INTO email_recipients (email_id, recipient_id) VALUES (?, ?)";

        try (Connection conn = DBContext.getConnection()) {
            conn.setAutoCommit(false);
            try {
                Integer resolvedThreadId = null;
                if (parentId != null && parentId > 0) {
                    try (PreparedStatement psFind = conn.prepareStatement(findThreadSql)) {
                        psFind.setInt(1, parentId);
                        try (ResultSet rs = psFind.executeQuery()) {
                            if (rs.next()) {
                                resolvedThreadId = rs.getInt("tid");
                            }
                        }
                    }
                }

                int emailId = -1;
                try (PreparedStatement psEmail = conn.prepareStatement(insertEmailSql, Statement.RETURN_GENERATED_KEYS)) {
                    psEmail.setInt(1, senderId);
                    if (parentId != null && parentId > 0) {
                        psEmail.setInt(2, parentId);
                    } else {
                        psEmail.setNull(2, Types.INTEGER);
                    }
                    if (resolvedThreadId != null) {
                        psEmail.setInt(3, resolvedThreadId);
                    } else {
                        psEmail.setNull(3, Types.INTEGER);
                    }
                    psEmail.setString(4, subject);
                    psEmail.setString(5, body);
                    psEmail.executeUpdate();
                    try (ResultSet keys = psEmail.getGeneratedKeys()) {
                        if (keys.next()) {
                            emailId = keys.getInt(1);
                        }
                    }
                }

                if (emailId <= 0) {
                    conn.rollback();
                    return -1;
                }

                if (resolvedThreadId == null) {
                    try (PreparedStatement psUpd = conn.prepareStatement(updateThreadSql)) {
                        psUpd.setInt(1, emailId);
                        psUpd.setInt(2, emailId);
                        psUpd.executeUpdate();
                    }
                }

                try (PreparedStatement psRec = conn.prepareStatement(insertRecipientSql)) {
                    for (Integer recipientId : recipientIds) {
                        if (recipientId != null) {
                            psRec.setInt(1, emailId);
                            psRec.setInt(2, recipientId);
                            psRec.addBatch();
                        }
                    }
                    psRec.executeBatch();
                }

                conn.commit();
                return emailId;
            } catch (SQLException ex) {
                conn.rollback();
                throw ex;
            } finally {
                conn.setAutoCommit(true);
            }
        } catch (SQLException e) {
            System.err.println("[EmailDAOImpl] saveGroupEmail error: " + e.getMessage());
            return -1;
        }
    }

    @Override
    public List<Email> getEmailsByType(int userId, String type) {
        String folder = (type == null || type.isBlank()) ? "inbox" : type.toLowerCase();
        List<Email> result = new ArrayList<>();

        String sql;
        if ("sent".equals(folder)) {
            sql = "SELECT e.id, e.sender_id, e.parent_id, COALESCE(e.thread_id, e.id) AS thread_id, "
                    + "GROUP_CONCAT(DISTINCT u_rec.full_name SEPARATOR ', ') AS display_name, "
                    + "GROUP_CONCAT(DISTINCT u_rec.email SEPARATOR ', ') AS display_email, "
                    + "e.subject, e.body, TRUE AS is_read, FALSE AS is_starred, FALSE AS is_deleted, e.sent_at "
                    + "FROM emails e "
                    + "LEFT JOIN email_recipients er ON e.id = er.email_id "
                    + "LEFT JOIN users u_rec ON er.recipient_id = u_rec.id "
                    + "WHERE e.sender_id = ? "
                    + "GROUP BY e.id, e.sender_id, e.parent_id, e.thread_id, e.subject, e.body, e.sent_at "
                    + "ORDER BY e.sent_at DESC, e.id DESC";
        } else if ("trash".equals(folder)) {
            sql = "SELECT e.id, e.sender_id, e.parent_id, COALESCE(e.thread_id, e.id) AS thread_id, "
                    + "u_sender.full_name AS display_name, u_sender.email AS display_email, "
                    + "e.subject, e.body, er.is_read, er.is_starred, er.is_deleted, e.sent_at "
                    + "FROM email_recipients er "
                    + "INNER JOIN emails e ON er.email_id = e.id "
                    + "INNER JOIN users u_sender ON e.sender_id = u_sender.id "
                    + "WHERE er.recipient_id = ? AND er.is_deleted = TRUE "
                    + "ORDER BY e.sent_at DESC, e.id DESC";
        } else {
            sql = "SELECT e.id, e.sender_id, e.parent_id, COALESCE(e.thread_id, e.id) AS thread_id, "
                    + "u_sender.full_name AS display_name, u_sender.email AS display_email, "
                    + "e.subject, e.body, er.is_read, er.is_starred, er.is_deleted, e.sent_at "
                    + "FROM email_recipients er "
                    + "INNER JOIN emails e ON er.email_id = e.id "
                    + "INNER JOIN users u_sender ON e.sender_id = u_sender.id "
                    + "WHERE er.recipient_id = ? AND er.is_deleted = FALSE "
                    + "ORDER BY e.sent_at DESC, e.id DESC";
        }

        try (Connection conn = DBContext.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Email email = new Email();
                    email.setId(rs.getInt("id"));
                    email.setSenderId(rs.getInt("sender_id"));
                    int pid = rs.getInt("parent_id");
                    email.setParentId(rs.wasNull() ? null : pid);
                    int tid = rs.getInt("thread_id");
                    email.setThreadId(rs.wasNull() ? email.getId() : tid);

                    String displayName = rs.getString("display_name");
                    String displayEmail = rs.getString("display_email");
                    if ("sent".equals(folder)) {
                        email.setSenderName("Đến: " + (displayName != null ? displayName : "(Không rõ)"));
                        email.setSenderEmail(displayEmail != null ? displayEmail : "");
                    } else {
                        email.setSenderName(displayName);
                        email.setSenderEmail(displayEmail);
                    }
                    email.setSubject(rs.getString("subject"));
                    email.setBody(rs.getString("body"));
                    email.setRead(rs.getBoolean("is_read"));
                    email.setStarred(rs.getBoolean("is_starred"));
                    email.setDeleted(rs.getBoolean("is_deleted"));
                    email.setSentAt(rs.getTimestamp("sent_at"));
                    result.add(email);
                }
            }
        } catch (SQLException e) {
            System.err.println("[EmailDAOImpl] getEmailsByType error: " + e.getMessage());
        }

        populateAttachments(result);
        return result;
    }

    public List<Email> getThreadEmails(int emailId, int userId) {
        List<Email> thread = new ArrayList<>();
        String resolveSql = "SELECT COALESCE(e.thread_id, e.id) AS tid "
                + "FROM emails e "
                + "LEFT JOIN email_recipients er ON e.id = er.email_id AND er.recipient_id = ? "
                + "WHERE e.id = ? AND (e.sender_id = ? OR er.recipient_id = ?) LIMIT 1";

        String listSql = "SELECT DISTINCT e.id, e.sender_id, e.parent_id, COALESCE(e.thread_id, e.id) AS thread_id, "
                + "u_sender.full_name AS sender_name, u_sender.email AS sender_email, "
                + "e.subject, e.body, COALESCE(er.is_read, TRUE) AS is_read, "
                + "COALESCE(er.is_starred, FALSE) AS is_starred, COALESCE(er.is_deleted, FALSE) AS is_deleted, e.sent_at "
                + "FROM emails e "
                + "INNER JOIN users u_sender ON e.sender_id = u_sender.id "
                + "LEFT JOIN email_recipients er ON e.id = er.email_id AND er.recipient_id = ? "
                + "WHERE COALESCE(e.thread_id, e.id) = ? AND (e.sender_id = ? OR er.recipient_id = ?) "
                + "ORDER BY e.sent_at ASC, e.id ASC";

        try (Connection conn = DBContext.getConnection()) {
            Integer threadId = null;
            try (PreparedStatement ps = conn.prepareStatement(resolveSql)) {
                ps.setInt(1, userId);
                ps.setInt(2, emailId);
                ps.setInt(3, userId);
                ps.setInt(4, userId);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        threadId = rs.getInt("tid");
                    }
                }
            }
            if (threadId == null) {
                return thread;
            }

            try (PreparedStatement ps = conn.prepareStatement(listSql)) {
                ps.setInt(1, userId);
                ps.setInt(2, threadId);
                ps.setInt(3, userId);
                ps.setInt(4, userId);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        Email email = new Email();
                        email.setId(rs.getInt("id"));
                        email.setSenderId(rs.getInt("sender_id"));
                        int pid = rs.getInt("parent_id");
                        email.setParentId(rs.wasNull() ? null : pid);
                        email.setThreadId(rs.getInt("thread_id"));
                        email.setSenderName(rs.getString("sender_name"));
                        email.setSenderEmail(rs.getString("sender_email"));
                        email.setSubject(rs.getString("subject"));
                        email.setBody(rs.getString("body"));
                        email.setRead(rs.getBoolean("is_read"));
                        email.setStarred(rs.getBoolean("is_starred"));
                        email.setDeleted(rs.getBoolean("is_deleted"));
                        email.setSentAt(rs.getTimestamp("sent_at"));
                        thread.add(email);
                    }
                }
            }
        } catch (SQLException e) {
            System.err.println("[EmailDAOImpl] getThreadEmails error: " + e.getMessage());
        }

        populateAttachments(thread);
        return thread;
    }

    private void populateAttachments(List<Email> emails) {
        if (emails == null || emails.isEmpty()) {
            return;
        }
        List<Integer> emailIds = new ArrayList<>();
        for (Email em : emails) {
            emailIds.add(em.getId());
        }
        Map<Integer, List<EmailAttachment>> attMap = attachmentDAO.findByEmailIds(emailIds);
        for (Email em : emails) {
            List<EmailAttachment> atts = attMap.get(em.getId());
            if (atts != null) {
                em.setAttachments(atts);
            }
        }
    }

    @Override
    public boolean updateEmailStatus(int emailId, int userId, String action) {
        if (action == null) {
            return false;
        }
        String normalized = action.trim().toLowerCase();

        try (Connection conn = DBContext.getConnection()) {
            if ("read".equals(normalized)) {
                String sql = "UPDATE email_recipients SET is_read = TRUE WHERE email_id = ? AND recipient_id = ?";
                try (PreparedStatement ps = conn.prepareStatement(sql)) {
                    ps.setInt(1, emailId);
                    ps.setInt(2, userId);
                    return ps.executeUpdate() > 0;
                }
            } else if ("star".equals(normalized)) {
                String sql = "UPDATE email_recipients SET is_starred = NOT is_starred WHERE email_id = ? AND recipient_id = ?";
                try (PreparedStatement ps = conn.prepareStatement(sql)) {
                    ps.setInt(1, emailId);
                    ps.setInt(2, userId);
                    return ps.executeUpdate() > 0;
                }
            } else if ("delete".equals(normalized)) {
                String checkSql = "SELECT is_deleted FROM email_recipients WHERE email_id = ? AND recipient_id = ?";
                try (PreparedStatement checkPs = conn.prepareStatement(checkSql)) {
                    checkPs.setInt(1, emailId);
                    checkPs.setInt(2, userId);
                    try (ResultSet rs = checkPs.executeQuery()) {
                        if (rs.next()) {
                            boolean alreadyDeleted = rs.getBoolean("is_deleted");
                            String updateSql = alreadyDeleted
                                    ? "DELETE FROM email_recipients WHERE email_id = ? AND recipient_id = ?"
                                    : "UPDATE email_recipients SET is_deleted = TRUE WHERE email_id = ? AND recipient_id = ?";
                            try (PreparedStatement updPs = conn.prepareStatement(updateSql)) {
                                updPs.setInt(1, emailId);
                                updPs.setInt(2, userId);
                                return updPs.executeUpdate() > 0;
                            }
                        }
                    }
                }
                String deleteSentSql = "DELETE FROM emails WHERE id = ? AND sender_id = ?";
                try (PreparedStatement delPs = conn.prepareStatement(deleteSentSql)) {
                    delPs.setInt(1, emailId);
                    delPs.setInt(2, userId);
                    return delPs.executeUpdate() > 0;
                }
            }
        } catch (SQLException e) {
            System.err.println("[EmailDAOImpl] updateEmailStatus error: " + e.getMessage());
        }

        return false;
    }
}
