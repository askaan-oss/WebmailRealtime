package com.webmail.controller;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.webmail.notification.WebSocketSessionManager;
import java.io.IOException;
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
            if (obj.has("type") && "PING".equalsIgnoreCase(obj.get("type").getAsString())) {
                sendPong(session);
            }
        } catch (Exception ignored) {
            // Bỏ qua các thông điệp không đúng định dạng
        }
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
