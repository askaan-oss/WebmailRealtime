package com.webmail.notification;

import com.webmail.model.EmailNotificationDTO;
import java.util.List;

public interface NotificationSender {
    // 1. Gửi thông báo cá nhân (1-1)
    void sendNewEmailNotification(int recipientUserId, EmailNotificationDTO notification);

    // 2. Gửi thông báo theo kênh / nhóm (Đề tài 9)
    void sendToGroup(List<Integer> recipientUserIds, EmailNotificationDTO notification);

    // 3. Gửi thông báo toàn hệ thống (ADMIN broadcast)
    void broadcast(EmailNotificationDTO notification);
}
