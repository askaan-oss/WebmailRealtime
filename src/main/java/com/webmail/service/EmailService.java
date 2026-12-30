package com.webmail.service;

import com.webmail.dao.AttachmentDAOImpl;
import com.webmail.dao.EmailDAOImpl;
import com.webmail.dao.GroupDAOImpl;
import com.webmail.dao.NotificationDAOImpl;
import com.webmail.dao.UserDAOImpl;
import com.webmail.model.Email;
import com.webmail.model.EmailAttachment;
import com.webmail.model.EmailNotificationDTO;
import com.webmail.model.GroupMessage;
import com.webmail.model.NotificationGroup;
import com.webmail.model.User;
import com.webmail.model.UserNotification;
import com.webmail.notification.NotificationSender;
import com.webmail.notification.WebSocketNotificationSender;
import com.webmail.notification.WebSocketSessionManager;
import com.webmail.util.JsonUtil;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class EmailService {
    private static final DateTimeFormatter TS_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final UserDAOImpl userDAO;
    private final EmailDAOImpl emailDAO;
    private final GroupDAOImpl groupDAO;
    private final AttachmentDAOImpl attachmentDAO;
    private final NotificationDAOImpl notificationDAO;
    private final NotificationSender notificationSender;

    public EmailService() {
        this(new UserDAOImpl(), new EmailDAOImpl(), new GroupDAOImpl(), new AttachmentDAOImpl(), new NotificationDAOImpl(), new WebSocketNotificationSender());
    }

    public EmailService(UserDAOImpl userDAO, EmailDAOImpl emailDAO, GroupDAOImpl groupDAO, AttachmentDAOImpl attachmentDAO, NotificationDAOImpl notificationDAO, NotificationSender notificationSender) {
        this.userDAO = userDAO;
        this.emailDAO = emailDAO;
        this.groupDAO = groupDAO;
        this.attachmentDAO = attachmentDAO;
        this.notificationDAO = notificationDAO;
        this.notificationSender = notificationSender;
    }

    public List<Email> getEmails(int userId, String type) {
        return emailDAO.getEmailsByType(userId, type);
    }

    public List<Email> getThreadEmails(int emailId, int userId) {
        return emailDAO.getThreadEmails(emailId, userId);
    }

    public boolean updateEmailStatus(int emailId, int userId, String action) {
        return emailDAO.updateEmailStatus(emailId, userId, action);
    }

    public int sendEmail(User sender, String recipientEmail, String subject, String body) {
        return sendEmail(sender, recipientEmail, subject, body, null, null);
    }

    public int sendEmail(User sender, String recipientEmail, String subject, String body, List<EmailAttachment> attachments) {
        return sendEmail(sender, recipientEmail, subject, body, attachments, null);
    }

    public int sendEmail(User sender, String recipientEmailRaw, String subject, String body, List<EmailAttachment> attachments, Integer parentId) {
        if (sender == null || recipientEmailRaw == null || recipientEmailRaw.isBlank()) {
            throw new IllegalArgumentException("Thiếu thông tin người nhận.");
        }

        // Hỗ trợ gửi nhiều người nhận cùng lúc phân tách bằng dấu phẩy hoặc chấm phẩy
        String[] parts = recipientEmailRaw.split("[,;]+");
        Set<Integer> recipientIdSet = new LinkedHashSet<>();
        List<String> notFound = new ArrayList<>();

        for (String raw : parts) {
            String email = raw.trim();
            if (email.isEmpty()) continue;
            User recipient = userDAO.findByEmail(email);
            if (recipient == null) {
                notFound.add(email);
            } else {
                recipientIdSet.add(recipient.getId());
            }
        }

        if (!notFound.isEmpty()) {
            throw new IllegalArgumentException("Không tìm thấy người nhận với email: " + String.join(", ", notFound));
        }
        if (recipientIdSet.isEmpty()) {
            throw new IllegalArgumentException("Vui lòng nhập ít nhất 1 địa chỉ email người nhận hợp lệ.");
        }

        List<Integer> recipientIds = new ArrayList<>(recipientIdSet);
        int emailId = emailDAO.saveGroupEmail(sender.getId(), recipientIds, subject.trim(), body.trim(), parentId);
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
        notificationDAO.saveNotificationsForUsers(
                recipientIds,
                "NEW_EMAIL",
                sender.getFullName() + ": " + subject.trim(),
                dto.getPreview(),
                emailId
        );
        notificationSender.sendToGroup(recipientIds, dto);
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

        int emailId = emailDAO.saveGroupEmail(sender.getId(), targetIds, subject.trim(), body.trim(), null);
        if (emailId <= 0) {
            throw new IllegalStateException("Không thể lưu thông báo nhóm vào cơ sở dữ liệu.");
        }

        EmailNotificationDTO dto = buildNotification(emailId, sender, subject.trim(), body.trim());
        notificationDAO.saveNotificationsForUsers(
                targetIds,
                "NEW_EMAIL",
                "[Thông báo nhóm] " + sender.getFullName() + ": " + subject.trim(),
                dto.getPreview(),
                emailId
        );
        notificationSender.sendToGroup(targetIds, dto);
        return emailId;
    }

    public List<NotificationGroup> getAllGroups() {
        return groupDAO.getAllGroups();
    }

    public List<NotificationGroup> getGroupsForUser(User user) {
        if (user == null) return new ArrayList<>();
        if ("ADMIN".equalsIgnoreCase(user.getRole())) {
            return groupDAO.getAllGroupsForUser(user.getId());
        }
        return groupDAO.getGroupsForUser(user.getId());
    }

    public List<User> getAllUsers() {
        return userDAO.findAllUsers();
    }

    public int createGroup(User creator, String name, String description, List<Integer> memberIds) {
        if (creator == null) {
            throw new SecurityException("Vui lòng đăng nhập để tạo nhóm.");
        }
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Vui lòng nhập tên nhóm.");
        }
        List<Integer> members = new ArrayList<>();
        members.add(creator.getId());
        if (memberIds != null) {
            for (Integer id : memberIds) {
                if (id != null && id > 0 && !members.contains(id)) {
                    members.add(id);
                }
            }
        }
        String cleanDesc = (description != null) ? description.trim() : "";
        int groupId = groupDAO.createGroup(name.trim(), cleanDesc, creator.getId(), members);

        // Đẩy thông báo GROUP_CREATED cho các thành viên khác đang online
        List<Integer> others = new ArrayList<>();
        for (Integer uid : members) {
            if (uid != null && uid != creator.getId()) {
                others.add(uid);
            }
        }
        if (!others.isEmpty()) {
            notificationDAO.saveNotificationsForUsers(
                    others,
                    "GROUP_CREATED",
                    "Nhóm chat mới: #" + name.trim(),
                    creator.getFullName() + " đã thêm bạn vào nhóm chat này.",
                    groupId
            );
            Map<String, Object> wsPayload = new LinkedHashMap<>();
            wsPayload.put("type", "GROUP_CREATED");
            wsPayload.put("groupId", groupId);
            wsPayload.put("groupName", name.trim());
            wsPayload.put("createdByName", creator.getFullName());
            WebSocketSessionManager.getInstance().sendToUsers(others, JsonUtil.toJson(wsPayload));
        }
        return groupId;
    }

    public List<GroupMessage> getGroupMessages(int groupId, User user) {
        if (user == null) {
            throw new SecurityException("Vui lòng đăng nhập.");
        }
        if (!"ADMIN".equalsIgnoreCase(user.getRole()) && !groupDAO.isMember(groupId, user.getId())) {
            throw new SecurityException("Bạn không phải thành viên của nhóm này.");
        }
        List<GroupMessage> messages = groupDAO.getGroupMessages(groupId, 100);
        groupDAO.markGroupRead(groupId, user.getId());
        return messages;
    }

    public GroupMessage sendGroupChatMessage(User sender, int groupId, String content, EmailAttachment attachment) {
        if (sender == null) {
            throw new SecurityException("Vui lòng đăng nhập.");
        }
        if (!groupDAO.isMember(groupId, sender.getId())) {
            throw new SecurityException("Bạn không phải thành viên của nhóm này.");
        }
        String cleanContent = (content != null) ? content.trim() : "";
        if (cleanContent.isEmpty() && attachment == null) {
            throw new IllegalArgumentException("Vui lòng nhập nội dung tin nhắn hoặc chọn tệp đính kèm.");
        }

        GroupMessage msg = new GroupMessage();
        msg.setGroupId(groupId);
        msg.setSenderId(sender.getId());
        msg.setSenderName(sender.getFullName());
        msg.setSenderEmail(sender.getEmail());
        msg.setContent(cleanContent);
        if (attachment != null) {
            msg.setAttachmentName(attachment.getFileName());
            msg.setStoredName(attachment.getStoredName());
            msg.setContentType(attachment.getContentType());
            msg.setFileSize(attachment.getFileSize());
            msg.setImage(attachment.isImage());
        }

        GroupMessage saved = groupDAO.saveGroupMessage(msg);
        groupDAO.markGroupRead(groupId, sender.getId());

        // Đẩy tin nhắn chat nhóm real-time qua WebSocket tới tất cả thành viên online
        NotificationGroup group = groupDAO.findGroupById(groupId);
        String groupName = group != null ? group.getName() : ("Nhóm " + groupId);
        List<Integer> memberIds = groupDAO.getGroupMemberIds(groupId);

        List<Integer> otherMembers = new ArrayList<>();
        for (Integer uid : memberIds) {
            if (uid != null && uid != sender.getId()) {
                otherMembers.add(uid);
            }
        }
        if (!otherMembers.isEmpty()) {
            String notifBody = !cleanContent.isEmpty()
                    ? cleanContent
                    : (attachment != null ? "[Đính kèm: " + attachment.getFileName() + "]" : "Tin nhắn mới");
            notificationDAO.saveNotificationsForUsers(
                    otherMembers,
                    "GROUP_MESSAGE",
                    "#" + groupName + " · " + sender.getFullName(),
                    notifBody,
                    groupId
            );
        }

        Map<String, Object> wsPayload = new LinkedHashMap<>();
        wsPayload.put("type", "GROUP_MESSAGE");
        wsPayload.put("groupId", groupId);
        wsPayload.put("groupName", groupName);
        wsPayload.put("message", saved);
        WebSocketSessionManager.getInstance().sendToUsers(memberIds, JsonUtil.toJson(wsPayload));

        return saved;
    }

    public GroupMessage getGroupAttachmentForUser(int messageId, int userId) {
        return groupDAO.findGroupMessageByIdForUser(messageId, userId);
    }

    public void deleteGroup(User actor, int groupId) {
        if (actor == null) {
            throw new SecurityException("Vui lòng đăng nhập.");
        }
        NotificationGroup group = groupDAO.findGroupById(groupId);
        if (group == null) {
            throw new IllegalArgumentException("Nhóm không tồn tại hoặc đã bị xóa.");
        }
        if ("General".equalsIgnoreCase(group.getName())) {
            throw new IllegalArgumentException("Không thể xóa kênh mặc định General của hệ thống.");
        }
        boolean isOwner = group.getCreatedBy() == actor.getId();
        boolean isAdmin = "ADMIN".equalsIgnoreCase(actor.getRole());
        if (!isOwner && !isAdmin) {
            throw new SecurityException("403 Forbidden: Chỉ Nhóm trưởng hoặc ADMIN mới có quyền xóa nhóm này.");
        }

        List<Integer> memberIds = groupDAO.getGroupMemberIds(groupId);
        boolean deleted = groupDAO.deleteGroup(groupId);
        if (!deleted) {
            throw new IllegalStateException("Không thể xóa nhóm. Vui lòng thử lại.");
        }

        List<Integer> otherMembers = new ArrayList<>();
        for (Integer uid : memberIds) {
            if (uid != null && uid != actor.getId()) {
                otherMembers.add(uid);
            }
        }
        if (!otherMembers.isEmpty()) {
            notificationDAO.saveNotificationsForUsers(
                    otherMembers,
                    "GROUP_DELETED",
                    "Nhóm #" + group.getName() + " đã bị giải tán",
                    actor.getFullName() + " đã xóa nhóm chat này.",
                    groupId
            );
        }

        Map<String, Object> wsPayload = new LinkedHashMap<>();
        wsPayload.put("type", "GROUP_DELETED");
        wsPayload.put("groupId", groupId);
        wsPayload.put("groupName", group.getName());
        wsPayload.put("deletedBy", actor.getFullName());
        WebSocketSessionManager.getInstance().sendToUsers(memberIds, JsonUtil.toJson(wsPayload));
    }

    public Map<String, Object> getUserNotifications(int userId) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("unreadCount", notificationDAO.countUnread(userId));
        data.put("items", notificationDAO.getRecentByUserId(userId, 30));
        return data;
    }

    public void markNotificationsRead(int userId, String action, Integer notificationId) {
        if ("read_all".equalsIgnoreCase(action)) {
            notificationDAO.markAllAsRead(userId);
        } else if (notificationId != null) {
            notificationDAO.markAsRead(notificationId, userId);
        }
    }

    public void leaveGroup(User actor, int groupId) {
        if (actor == null) {
            throw new SecurityException("Vui lòng đăng nhập.");
        }
        NotificationGroup group = groupDAO.findGroupById(groupId);
        if (group == null) {
            throw new IllegalArgumentException("Nhóm không tồn tại.");
        }
        if ("General".equalsIgnoreCase(group.getName())) {
            throw new IllegalArgumentException("Không thể rời khỏi kênh chung General.");
        }
        if (group.getCreatedBy() == actor.getId()) {
            throw new IllegalArgumentException("Bạn là Nhóm trưởng. Hãy chọn 'Xóa nhóm' nếu muốn giải tán nhóm này.");
        }
        boolean removed = groupDAO.removeMember(groupId, actor.getId());
        if (!removed) {
            throw new IllegalArgumentException("Bạn không phải thành viên của nhóm này.");
        }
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
