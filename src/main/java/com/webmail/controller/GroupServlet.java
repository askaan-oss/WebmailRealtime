package com.webmail.controller;

import com.google.gson.JsonObject;
import com.webmail.model.NotificationGroup;
import com.webmail.model.User;
import com.webmail.service.EmailService;
import com.webmail.util.JsonUtil;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;

@WebServlet(name = "GroupServlet", urlPatterns = {"/api/groups", "/api/send-group"})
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

        List<NotificationGroup> groups = emailService.getAllGroups();
        JsonUtil.sendJson(resp, HttpServletResponse.SC_OK, groups);
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        HttpSession session = req.getSession(false);
        User currentUser = (session != null) ? (User) session.getAttribute("user") : null;
        if (currentUser == null) {
            JsonUtil.sendError(resp, HttpServletResponse.SC_UNAUTHORIZED, "Vui lòng đăng nhập.");
            return;
        }

        // Kiểm tra phân quyền ADMIN theo Đề tài 9
        if (!"ADMIN".equalsIgnoreCase(currentUser.getRole())) {
            JsonUtil.sendError(resp, HttpServletResponse.SC_FORBIDDEN, "403 Forbidden: Chỉ tài khoản ADMIN mới được gửi thông báo nhóm.");
            return;
        }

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
}
