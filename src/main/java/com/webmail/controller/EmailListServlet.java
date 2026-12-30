package com.webmail.controller;

import com.webmail.model.Email;
import com.webmail.model.User;
import com.webmail.service.EmailService;
import com.webmail.util.JsonUtil;
import java.io.IOException;
import java.util.List;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;

@WebServlet(name = "EmailListServlet", urlPatterns = {"/api/emails", "/api/thread"})
public class EmailListServlet extends HttpServlet {
    private final EmailService emailService = new EmailService();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        HttpSession session = req.getSession(false);
        User currentUser = (session != null) ? (User) session.getAttribute("user") : null;
        if (currentUser == null) {
            JsonUtil.sendError(resp, HttpServletResponse.SC_UNAUTHORIZED, "Phiên đăng nhập đã hết hạn. Vui lòng đăng nhập lại.");
            return;
        }

        if ("/api/thread".equals(req.getServletPath())) {
            String emailIdRaw = req.getParameter("emailId");
            int emailId;
            try {
                emailId = Integer.parseInt(emailIdRaw);
            } catch (NumberFormatException e) {
                JsonUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST, "Mã thư không hợp lệ.");
                return;
            }
            List<Email> thread = emailService.getThreadEmails(emailId, currentUser.getId());
            JsonUtil.sendJson(resp, HttpServletResponse.SC_OK, thread);
            return;
        }

        String type = req.getParameter("type");
        List<Email> emails = emailService.getEmails(currentUser.getId(), type);
        JsonUtil.sendJson(resp, HttpServletResponse.SC_OK, emails);
    }
}
