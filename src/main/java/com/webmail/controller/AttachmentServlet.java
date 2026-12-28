package com.webmail.controller;

import com.webmail.model.EmailAttachment;
import com.webmail.model.User;
import com.webmail.service.EmailService;
import com.webmail.util.JsonUtil;
import com.webmail.util.UploadUtil;
import java.io.IOException;
import java.io.OutputStream;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;

@WebServlet(name = "AttachmentServlet", urlPatterns = {"/api/attachment"})
public class AttachmentServlet extends HttpServlet {
    private final EmailService emailService = new EmailService();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        HttpSession session = req.getSession(false);
        User currentUser = (session != null) ? (User) session.getAttribute("user") : null;
        if (currentUser == null) {
            JsonUtil.sendError(resp, HttpServletResponse.SC_UNAUTHORIZED, "Vui lòng đăng nhập để tải tệp đính kèm.");
            return;
        }

        String idParam = req.getParameter("id");
        int attachmentId;
        try {
            attachmentId = Integer.parseInt(idParam);
        } catch (NumberFormatException e) {
            JsonUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST, "Mã tệp không hợp lệ.");
            return;
        }

        EmailAttachment att = emailService.getAttachmentForUser(attachmentId, currentUser.getId());
        if (att == null) {
            JsonUtil.sendError(resp, HttpServletResponse.SC_NOT_FOUND, "Không tìm thấy tệp hoặc bạn không có quyền truy cập.");
            return;
        }

        Path filePath = UploadUtil.getUploadDirectory().resolve(att.getStoredName());
        if (!Files.exists(filePath)) {
            JsonUtil.sendError(resp, HttpServletResponse.SC_NOT_FOUND, "Tệp không còn tồn tại trên máy chủ.");
            return;
        }

        boolean forceDownload = "1".equals(req.getParameter("download")) || "true".equalsIgnoreCase(req.getParameter("download"));
        String dispositionType = (att.isImage() && !forceDownload) ? "inline" : "attachment";
        String encodedName = URLEncoder.encode(att.getFileName(), StandardCharsets.UTF_8).replace("+", "%20");

        resp.setContentType(att.getContentType());
        resp.setContentLengthLong(Files.size(filePath));
        resp.setHeader("Content-Disposition", dispositionType + "; filename*=UTF-8''" + encodedName);

        try (OutputStream out = resp.getOutputStream()) {
            Files.copy(filePath, out);
            out.flush();
        }
    }
}
