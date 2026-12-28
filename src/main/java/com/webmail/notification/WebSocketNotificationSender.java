package com.webmail.notification;

import com.webmail.model.EmailNotificationDTO;
import com.webmail.util.JsonUtil;
import java.util.List;

public class WebSocketNotificationSender implements NotificationSender {
    private final WebSocketSessionManager sessionManager = WebSocketSessionManager.getInstance();

    @Override
    public void sendNewEmailNotification(int recipientUserId, EmailNotificationDTO notification) {
        if (notification == null) {
            return;
        }
        String json = JsonUtil.toJson(notification);
        sessionManager.sendToUser(recipientUserId, json);
    }

    @Override
    public void sendToGroup(List<Integer> recipientUserIds, EmailNotificationDTO notification) {
        if (notification == null || recipientUserIds == null || recipientUserIds.isEmpty()) {
            return;
        }
        String json = JsonUtil.toJson(notification);
        sessionManager.sendToUsers(recipientUserIds, json);
    }

    @Override
    public void broadcast(EmailNotificationDTO notification) {
        if (notification == null) {
            return;
        }
        String json = JsonUtil.toJson(notification);
        sessionManager.broadcast(json);
    }
}
