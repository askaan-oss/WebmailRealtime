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

@WebServlet(name = "SendEmailServlet", urlPatterns = {"/api/send"})
public class SendEmailServlet extends HttpServlet {
    private final EmailService emailService = new EmailService();

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        HttpSession session = req.getSession(false);
        User currentUser = (session != null) ? (User) session.getAttribute("user") : null;
        if (currentUser == null) {
            JsonUtil.sendError(resp, HttpServletResponse.SC_UNAUTHORIZED, "Vui lòng đăng nhập trước khi gửi thư.");
            return;
        }

        try {
            JsonObject payload = JsonUtil.readJsonObject(req);
            String recipientEmail = JsonUtil.getString(payload, "recipientEmail");
            String subject = JsonUtil.getString(payload, "subject");
            String body = JsonUtil.getString(payload, "body");

            if (recipientEmail == null || recipientEmail.isBlank()
                    || subject == null || subject.isBlank()
                    || body == null || body.isBlank()) {
                JsonUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST, "Vui lòng nhập đầy đủ người nhận, tiêu đề và nội dung.");
                return;
            }

            int emailId = emailService.sendEmail(currentUser, recipientEmail, subject, body);
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("status", "success");
            result.put("message", "Đã gửi thư");
            result.put("emailId", emailId);
            JsonUtil.sendJson(resp, HttpServletResponse.SC_OK, result);
        } catch (IllegalArgumentException e) {
            JsonUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST, e.getMessage());
        } catch (Exception e) {
            JsonUtil.sendError(resp, HttpServletResponse.SC_INTERNAL_SERVER_ERROR, "Lỗi khi gửi thư: " + e.getMessage());
        }
    }
}
