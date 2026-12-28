package com.webmail.service;

import com.webmail.dao.AttachmentDAOImpl;
import com.webmail.dao.EmailDAOImpl;
import com.webmail.dao.GroupDAOImpl;
import com.webmail.dao.UserDAOImpl;
import com.webmail.model.Email;
import com.webmail.model.EmailAttachment;
import com.webmail.model.EmailNotificationDTO;
import com.webmail.model.NotificationGroup;
import com.webmail.model.User;
import com.webmail.notification.NotificationSender;
import com.webmail.notification.WebSocketNotificationSender;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

public class EmailService {
    private static final DateTimeFormatter TS_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final UserDAOImpl userDAO;
    private final EmailDAOImpl emailDAO;
    private final GroupDAOImpl groupDAO;
    private final AttachmentDAOImpl attachmentDAO;
    private final NotificationSender notificationSender;

    public EmailService() {
        this(new UserDAOImpl(), new EmailDAOImpl(), new GroupDAOImpl(), new AttachmentDAOImpl(), new WebSocketNotificationSender());
    }

    public EmailService(UserDAOImpl userDAO, EmailDAOImpl emailDAO, GroupDAOImpl groupDAO, AttachmentDAOImpl attachmentDAO, NotificationSender notificationSender) {
        this.userDAO = userDAO;
        this.emailDAO = emailDAO;
        this.groupDAO = groupDAO;
        this.attachmentDAO = attachmentDAO;
        this.notificationSender = notificationSender;
    }

    public List<Email> getEmails(int userId, String type) {
        return emailDAO.getEmailsByType(userId, type);
    }

    public boolean updateEmailStatus(int emailId, int userId, String action) {
        return emailDAO.updateEmailStatus(emailId, userId, action);
    }

    public int sendEmail(User sender, String recipientEmail, String subject, String body) {
        return sendEmail(sender, recipientEmail, subject, body, null);
    }

    public int sendEmail(User sender, String recipientEmail, String subject, String body, List<EmailAttachment> attachments) {
        if (sender == null || recipientEmail == null || recipientEmail.isBlank()) {
            throw new IllegalArgumentException("Thiếu thông tin người nhận.");
        }
        User recipient = userDAO.findByEmail(recipientEmail.trim());
        if (recipient == null) {
            throw new IllegalArgumentException("Không tìm thấy người nhận với email: " + recipientEmail);
        }

        int emailId = emailDAO.saveEmail(sender.getId(), recipient.getId(), subject.trim(), body.trim());
        if (emailId <= 0) {
            throw new IllegalStateException("Không thể lưu thư vào cơ sở dữ liệu.");
        }

        if (attachments != null && !attachments.isEmpty()) {
            attachmentDAO.saveAttachments(emailId, attachments);
        }

        String previewBody = body.trim();
        if (attachments != null && !attachments.isEmpty()) {
            previewBody = "[Đính kèm " + attachments.size() + " tệp] " + previewBody;
        }
        EmailNotificationDTO dto = buildNotification(emailId, sender, subject.trim(), previewBody);
        notificationSender.sendNewEmailNotification(recipient.getId(), dto);
        return emailId;
    }

    public EmailAttachment getAttachmentForUser(int attachmentId, int userId) {
        return attachmentDAO.findByIdForUser(attachmentId, userId);
    }

    public int sendGroupEmail(User sender, int groupId, String subject, String body) {
        if (sender == null || !"ADMIN".equalsIgnoreCase(sender.getRole())) {
            throw new SecurityException("Chỉ tài khoản ADMIN mới có quyền gửi thông báo theo nhóm.");
        }

        List<Integer> memberIds = groupDAO.getGroupMemberIds(groupId);
        if (memberIds.isEmpty()) {
            throw new IllegalArgumentException("Nhóm không tồn tại hoặc chưa có thành viên.");
        }

        List<Integer> targetIds = new ArrayList<>();
        for (Integer id : memberIds) {
            if (id != null && id != sender.getId()) {
                targetIds.add(id);
            }
        }
        if (targetIds.isEmpty()) {
            targetIds = memberIds;
        }

        int emailId = emailDAO.saveGroupEmail(sender.getId(), targetIds, subject.trim(), body.trim());
        if (emailId <= 0) {
            throw new IllegalStateException("Không thể lưu thông báo nhóm vào cơ sở dữ liệu.");
        }

        EmailNotificationDTO dto = buildNotification(emailId, sender, subject.trim(), body.trim());
        notificationSender.sendToGroup(targetIds, dto);
        return emailId;
    }

    public List<NotificationGroup> getAllGroups() {
        return groupDAO.getAllGroups();
    }

    public List<User> getAllUsers() {
        return userDAO.findAllUsers();
    }

    public int createGroup(User creator, String name, String description, List<Integer> memberIds) {
        if (creator == null || !"ADMIN".equalsIgnoreCase(creator.getRole())) {
            throw new SecurityException("Chỉ tài khoản ADMIN mới có quyền tạo nhóm.");
        }
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Vui lòng nhập tên nhóm.");
        }
        if (memberIds == null || memberIds.isEmpty()) {
            throw new IllegalArgumentException("Vui lòng chọn ít nhất 1 thành viên cho nhóm.");
        }
        String cleanDesc = (description != null) ? description.trim() : "";
        return groupDAO.createGroup(name.trim(), cleanDesc, creator.getId(), memberIds);
    }

    private EmailNotificationDTO buildNotification(int emailId, User sender, String subject, String body) {
        String compact = body.replaceAll("\\s+", " ").trim();
        String preview = compact.length() > 120 ? compact.substring(0, 120) + "..." : compact;
        String now = LocalDateTime.now().format(TS_FMT);
        return new EmailNotificationDTO(
                emailId,
                sender.getFullName(),
                sender.getEmail(),
                subject,
                preview,
                now
        );
    }
}
