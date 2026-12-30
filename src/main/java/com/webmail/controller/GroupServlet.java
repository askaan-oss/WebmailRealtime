package com.webmail.controller;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.webmail.model.NotificationGroup;
import com.webmail.model.User;
import com.webmail.notification.WebSocketSessionManager;
import com.webmail.service.EmailService;
import com.webmail.util.JsonUtil;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;

@WebServlet(name = "GroupServlet", urlPatterns = {"/api/groups", "/api/send-group", "/api/users", "/api/contacts", "/api/group-members"})
public class GroupServlet extends HttpServlet {
    private final EmailService emailService = new EmailService();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        HttpSession session = req.getSession(false);
        User currentUser = (session != null) ? (User) session.getAttribute("user") : null;
        if (currentUser == null) {
            JsonUtil.sendError(resp, HttpServletResponse.SC_UNAUTHORIZED, "Vui lòng đăng nhập.");
            return;
        }

        String path = req.getServletPath();
        if ("/api/users".equals(path)) {
            if (!"ADMIN".equalsIgnoreCase(currentUser.getRole())) {
                JsonUtil.sendError(resp, HttpServletResponse.SC_FORBIDDEN, "403 Forbidden: Chỉ tài khoản ADMIN mới được xem danh sách quản trị người dùng.");
                return;
            }
            sendSafeUserList(resp);
            return;
        }

        if ("/api/contacts".equals(path)) {
            sendSafeUserList(resp);
            return;
        }

        List<NotificationGroup> groups = emailService.getGroupsForUser(currentUser);
        JsonUtil.sendJson(resp, HttpServletResponse.SC_OK, groups);
    }

    private void sendSafeUserList(HttpServletResponse resp) throws IOException {
        List<User> users = emailService.getAllUsers();
        WebSocketSessionManager wsManager = WebSocketSessionManager.getInstance();
        List<Map<String, Object>> safeUsers = new ArrayList<>();
        for (User u : users) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", u.getId());
            item.put("fullName", u.getFullName());
            item.put("email", u.getEmail());
            item.put("role", u.getRole());
            item.put("online", wsManager.isUserOnline(u.getId()));
            safeUsers.add(item);
        }
        JsonUtil.sendJson(resp, HttpServletResponse.SC_OK, safeUsers);
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        HttpSession session = req.getSession(false);
        User currentUser = (session != null) ? (User) session.getAttribute("user") : null;
        if (currentUser == null) {
            JsonUtil.sendError(resp, HttpServletResponse.SC_UNAUTHORIZED, "Vui lòng đăng nhập.");
            return;
        }

        String path = req.getServletPath();
        if ("/api/groups".equals(path)) {
            // Mọi người dùng đã đăng nhập đều có thể tạo Group Chat mới
            handleCreateGroup(req, resp, currentUser);
            return;
        }

        // Phát thông báo kênh chính thức vào Inbox toàn nhóm: giữ chặt quyền ADMIN (Đề tài 9)
        if (!"ADMIN".equalsIgnoreCase(currentUser.getRole())) {
            JsonUtil.sendError(resp, HttpServletResponse.SC_FORBIDDEN, "403 Forbidden: Chỉ tài khoản ADMIN mới được phát thông báo chính thức theo nhóm.");
            return;
        }

        handleSendGroup(req, resp, currentUser);
    }

    private void handleCreateGroup(HttpServletRequest req, HttpServletResponse resp, User currentUser) throws IOException {
        try {
            JsonObject payload = JsonUtil.readJsonObject(req);
            String name = JsonUtil.getString(payload, "name");
            String description = JsonUtil.getString(payload, "description");
            List<Integer> memberIds = new ArrayList<>();

            if (payload.has("memberIds") && payload.get("memberIds").isJsonArray()) {
                JsonArray arr = payload.getAsJsonArray("memberIds");
                for (JsonElement el : arr) {
                    if (el != null && !el.isJsonNull()) {
                        memberIds.add(el.getAsInt());
                    }
                }
            }

            int groupId = emailService.createGroup(currentUser, name, description, memberIds);
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("status", "success");
            result.put("message", "Đã tạo nhóm '" + name.trim() + "' thành công!");
            result.put("groupId", groupId);
            JsonUtil.sendJson(resp, HttpServletResponse.SC_CREATED, result);
        } catch (SecurityException e) {
            JsonUtil.sendError(resp, HttpServletResponse.SC_FORBIDDEN, e.getMessage());
        } catch (IllegalArgumentException e) {
            JsonUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST, e.getMessage());
        } catch (Exception e) {
            JsonUtil.sendError(resp, HttpServletResponse.SC_INTERNAL_SERVER_ERROR, "Lỗi tạo nhóm: " + e.getMessage());
        }
    }

    private void handleSendGroup(HttpServletRequest req, HttpServletResponse resp, User currentUser) throws IOException {
        try {
            JsonObject payload = JsonUtil.readJsonObject(req);
            Integer groupId = JsonUtil.getInt(payload, "groupId");
            String subject = JsonUtil.getString(payload, "subject");
            String body = JsonUtil.getString(payload, "body");

            if (groupId == null || subject == null || subject.isBlank() || body == null || body.isBlank()) {
                JsonUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST, "Vui lòng chọn nhóm, nhập tiêu đề và nội dung.");
                return;
            }

            int emailId = emailService.sendGroupEmail(currentUser, groupId, subject, body);
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("status", "success");
            result.put("message", "Đã gửi thông báo đến toàn bộ thành viên nhóm.");
            result.put("emailId", emailId);
            JsonUtil.sendJson(resp, HttpServletResponse.SC_OK, result);
        } catch (SecurityException e) {
            JsonUtil.sendError(resp, HttpServletResponse.SC_FORBIDDEN, e.getMessage());
        } catch (IllegalArgumentException e) {
            JsonUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST, e.getMessage());
        } catch (Exception e) {
            JsonUtil.sendError(resp, HttpServletResponse.SC_INTERNAL_SERVER_ERROR, "Lỗi gửi thông báo nhóm: " + e.getMessage());
        }
    }

    @Override
    protected void doDelete(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        HttpSession session = req.getSession(false);
        User currentUser = (session != null) ? (User) session.getAttribute("user") : null;
        if (currentUser == null) {
            JsonUtil.sendError(resp, HttpServletResponse.SC_UNAUTHORIZED, "Vui lòng đăng nhập.");
            return;
        }

        String path = req.getServletPath();
        String idParam = "/api/group-members".equals(path) ? req.getParameter("groupId") : req.getParameter("id");
        int groupId;
        try {
            groupId = Integer.parseInt(idParam);
        } catch (NumberFormatException e) {
            JsonUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST, "Mã nhóm không hợp lệ.");
            return;
        }

        try {
            Map<String, Object> result = new LinkedHashMap<>();
            if ("/api/group-members".equals(path)) {
                emailService.leaveGroup(currentUser, groupId);
                result.put("status", "success");
                result.put("message", "Đã rời khỏi nhóm chat.");
            } else {
                emailService.deleteGroup(currentUser, groupId);
                result.put("status", "success");
                result.put("message", "Đã xóa nhóm chat thành công.");
            }
            JsonUtil.sendJson(resp, HttpServletResponse.SC_OK, result);
        } catch (SecurityException e) {
            JsonUtil.sendError(resp, HttpServletResponse.SC_FORBIDDEN, e.getMessage());
        } catch (IllegalArgumentException e) {
            JsonUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST, e.getMessage());
        } catch (Exception e) {
            JsonUtil.sendError(resp, HttpServletResponse.SC_INTERNAL_SERVER_ERROR, "Lỗi xử lý nhóm: " + e.getMessage());
        }
    }
}
