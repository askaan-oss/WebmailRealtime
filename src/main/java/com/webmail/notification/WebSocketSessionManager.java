package com.webmail.notification;

import java.io.IOException;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import javax.websocket.Session;

public final class WebSocketSessionManager {
    private static final WebSocketSessionManager INSTANCE = new WebSocketSessionManager();

    private final ConcurrentHashMap<Integer, Set<Session>> userSessions = new ConcurrentHashMap<>();

    private WebSocketSessionManager() {}

    public static WebSocketSessionManager getInstance() {
        return INSTANCE;
    }

    public void addSession(int userId, Session session) {
        if (session == null) {
            return;
        }
        userSessions.computeIfAbsent(userId, k -> ConcurrentHashMap.newKeySet()).add(session);
    }

    public void removeSession(int userId, Session session) {
        if (session == null) {
            return;
        }
        Set<Session> sessions = userSessions.get(userId);
        if (sessions != null) {
            sessions.remove(session);
            if (sessions.isEmpty()) {
                userSessions.remove(userId, sessions);
            }
        }
    }

    public boolean isUserOnline(int userId) {
        Set<Session> sessions = userSessions.get(userId);
        return sessions != null && !sessions.isEmpty();
    }

    public void sendToUser(int userId, String jsonMessage) {
        Set<Session> sessions = userSessions.get(userId);
        if (sessions == null || sessions.isEmpty()) {
            return;
        }
        for (Session session : new HashSet<>(sessions)) {
            sendTextSafe(userId, session, jsonMessage);
        }
    }

    public void sendToUsers(List<Integer> userIds, String jsonMessage) {
        if (userIds == null || userIds.isEmpty()) {
            return;
        }
        Set<Integer> uniqueIds = new HashSet<>(userIds);
        for (Integer userId : uniqueIds) {
            if (userId != null) {
                sendToUser(userId, jsonMessage);
            }
        }
    }

    public void broadcast(String jsonMessage) {
        for (Integer userId : new HashSet<>(userSessions.keySet())) {
            sendToUser(userId, jsonMessage);
        }
    }

    private void sendTextSafe(int userId, Session session, String jsonMessage) {
        if (session == null || !session.isOpen()) {
            removeSession(userId, session);
            return;
        }
        synchronized (session) {
            try {
                if (session.isOpen()) {
                    session.getBasicRemote().sendText(jsonMessage);
                }
            } catch (IOException | IllegalStateException e) {
                System.err.println("[WebSocketSessionManager] Send failed for user " + userId + ": " + e.getMessage());
                removeSession(userId, session);
            }
        }
    }
}
