package com.webmail.controller;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.webmail.dao.GroupDAOImpl;
import com.webmail.dao.UserDAOImpl;
import com.webmail.model.User;
import com.webmail.notification.WebSocketSessionManager;
import com.webmail.util.JsonUtil;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.websocket.CloseReason;
import javax.websocket.EndpointConfig;
import javax.websocket.OnClose;
import javax.websocket.OnError;
import javax.websocket.OnMessage;
import javax.websocket.OnOpen;
import javax.websocket.Session;
import javax.websocket.server.ServerEndpoint;

@ServerEndpoint(value = "/ws", configurator = WebSocketConfigurator.class)
public class WebSocketEndpoint {

    private final WebSocketSessionManager sessionManager = WebSocketSessionManager.getInstance();
    private final GroupDAOImpl groupDAO = new GroupDAOImpl();
    private final UserDAOImpl userDAO = new UserDAOImpl();

    @OnOpen
    public void onOpen(Session session, EndpointConfig config) {
        Object userIdObj = config.getUserProperties().get(WebSocketConfigurator.USER_ID_KEY);
        if (!(userIdObj instanceof Integer)) {
            try {
                session.close(new CloseReason(CloseReason.CloseCodes.VIOLATED_POLICY, "Unauthenticated"));
            } catch (IOException ignored) {
            }
            return;
        }
        int userId = (Integer) userIdObj;
        session.getUserProperties().put(WebSocketConfigurator.USER_ID_KEY, userId);
        sessionManager.addSession(userId, session);
    }

    @OnMessage
    public void onMessage(String message, Session session) {
        if (message == null || message.isBlank()) {
            return;
        }
        String trimmed = message.trim();
        if ("PING".equalsIgnoreCase(trimmed)) {
            sendPong(session);
            return;
        }
        try {
            JsonObject obj = JsonParser.parseString(trimmed).getAsJsonObject();
            String type = obj.has("type") ? obj.get("type").getAsString() : "";
            if ("PING".equalsIgnoreCase(type)) {
                sendPong(session);
            } else if ("TYPING".equalsIgnoreCase(type) && obj.has("groupId")) {
                handleGroupTyping(session, obj.get("groupId").getAsInt());
            }
        } catch (Exception ignored) {
            // Bỏ qua các thông điệp không đúng định dạng
        }
    }

    private void handleGroupTyping(Session session, int groupId) {
        Object userIdObj = session.getUserProperties().get(WebSocketConfigurator.USER_ID_KEY);
        if (!(userIdObj instanceof Integer)) {
            return;
        }
        int senderId = (Integer) userIdObj;
        if (!groupDAO.isMember(groupId, senderId)) {
            return;
        }
        User sender = userDAO.findById(senderId);
        String fullName = (sender != null && sender.getFullName() != null) ? sender.getFullName() : "Thành viên";

        List<Integer> memberIds = groupDAO.getGroupMemberIds(groupId);
        List<Integer> others = new ArrayList<>();
        for (Integer uid : memberIds) {
            if (uid != null && uid != senderId) {
                others.add(uid);
            }
        }
        if (others.isEmpty()) {
            return;
        }

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("type", "GROUP_TYPING");
        payload.put("groupId", groupId);
        payload.put("userId", senderId);
        payload.put("fullName", fullName);
        sessionManager.sendToUsers(others, JsonUtil.toJson(payload));
    }

    @OnClose
    public void onClose(Session session) {
        Object userIdObj = session.getUserProperties().get(WebSocketConfigurator.USER_ID_KEY);
        if (userIdObj instanceof Integer) {
            sessionManager.removeSession((Integer) userIdObj, session);
        }
    }

    @OnError
    public void onError(Session session, Throwable throwable) {
        if (session != null) {
            Object userIdObj = session.getUserProperties().get(WebSocketConfigurator.USER_ID_KEY);
            if (userIdObj instanceof Integer) {
                sessionManager.removeSession((Integer) userIdObj, session);
            }
        }
    }

    private void sendPong(Session session) {
        if (session != null && session.isOpen()) {
            synchronized (session) {
                try {
                    session.getBasicRemote().sendText("{\"type\":\"PONG\"}");
                } catch (IOException ignored) {
                }
            }
        }
    }
}
