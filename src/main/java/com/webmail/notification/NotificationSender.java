package com.webmail.notification;

import com.webmail.model.EmailNotificationDTO;

public interface NotificationSender {
    void sendNewEmailNotification(int recipientUserId, EmailNotificationDTO notification);
}
