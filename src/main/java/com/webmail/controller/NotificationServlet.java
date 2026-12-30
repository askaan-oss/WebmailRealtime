package com.webmail.controller;

import com.google.gson.JsonObject;
import com.webmail.model.User;
import com.webmail.service.EmailService;
import com.webmail.util.JsonUtil;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;

@WebServlet(name = "NotificationServlet", urlPatterns = {"/api/notifications"})
public class NotificationServlet extends HttpServlet {
    private final EmailService emailService = new EmailService();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        HttpSession session = req.getSession(false);
        User currentUser = (session != null) ? (User) session.getAttribute("user") : null;
        if (currentUser == null) {
            JsonUtil.sendError(resp, HttpServletResponse.SC_UNAUTHORIZED, "Vui lòng đăng nhập.");
            return;
        }
        Map<String, Object> data = emailService.getUserNotifications(currentUser.getId());
        JsonUtil.sendJson(resp, HttpServletResponse.SC_OK, data);
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        HttpSession session = req.getSession(false);
        User currentUser = (session != null) ? (User) session.getAttribute("user") : null;
        if (currentUser == null) {
            JsonUtil.sendError(resp, HttpServletResponse.SC_UNAUTHORIZED, "Vui lòng đăng nhập.");
            return;
        }
        try {
            JsonObject payload = JsonUtil.readJsonObject(req);
            String action = JsonUtil.getString(payload, "action");
            Integer id = JsonUtil.getInt(payload, "id");
            emailService.markNotificationsRead(currentUser.getId(), action, id);

            Map<String, Object> result = new LinkedHashMap<>();
            result.put("status", "success");
            JsonUtil.sendJson(resp, HttpServletResponse.SC_OK, result);
        } catch (Exception e) {
            JsonUtil.sendError(resp, HttpServletResponse.SC_INTERNAL_SERVER_ERROR, "Lỗi cập nhật thông báo: " + e.getMessage());
        }
    }
}
