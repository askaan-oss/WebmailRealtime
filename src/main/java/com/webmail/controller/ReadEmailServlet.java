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

@WebServlet(name = "ReadEmailServlet", urlPatterns = {"/api/read"})
public class ReadEmailServlet extends HttpServlet {
    private final EmailService emailService = new EmailService();

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        HttpSession session = req.getSession(false);
        User currentUser = (session != null) ? (User) session.getAttribute("user") : null;
        if (currentUser == null) {
            JsonUtil.sendError(resp, HttpServletResponse.SC_UNAUTHORIZED, "Vui lòng đăng nhập lại.");
            return;
        }

        try {
            JsonObject payload = JsonUtil.readJsonObject(req);
            Integer emailId = JsonUtil.getInt(payload, "emailId");
            String action = JsonUtil.getString(payload, "action");

            if (emailId == null || action == null || action.isBlank()) {
                JsonUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST, "Thiếu emailId hoặc action.");
                return;
            }

            boolean updated = emailService.updateEmailStatus(emailId, currentUser.getId(), action);
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("status", updated ? "success" : "error");
            if (!updated) {
                result.put("message", "Không thể cập nhật trạng thái thư.");
            }
            JsonUtil.sendJson(resp, updated ? HttpServletResponse.SC_OK : HttpServletResponse.SC_BAD_REQUEST, result);
        } catch (Exception e) {
            JsonUtil.sendError(resp, HttpServletResponse.SC_INTERNAL_SERVER_ERROR, "Lỗi cập nhật thư: " + e.getMessage());
        }
    }
}
