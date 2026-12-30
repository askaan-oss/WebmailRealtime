package com.webmail.controller;

import com.google.gson.JsonObject;
import com.webmail.model.EmailAttachment;
import com.webmail.model.User;
import com.webmail.service.EmailService;
import com.webmail.util.JsonUtil;
import com.webmail.util.UploadUtil;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.servlet.annotation.MultipartConfig;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;
import javax.servlet.http.Part;

@WebServlet(name = "SendEmailServlet", urlPatterns = {"/api/send"})
@MultipartConfig(
        fileSizeThreshold = 1024 * 1024,          // 1 MB
        maxFileSize = 25L * 1024L * 1024L,        // 25 MB / tệp
        maxRequestSize = 62L * 1024L * 1024L      // 62 MB / request (tổng đính kèm 60 MB + form text)
)
public class SendEmailServlet extends HttpServlet {
    private final EmailService emailService = new EmailService();

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        req.setCharacterEncoding("UTF-8");
        HttpSession session = req.getSession(false);
        User currentUser = (session != null) ? (User) session.getAttribute("user") : null;
        if (currentUser == null) {
            JsonUtil.sendError(resp, HttpServletResponse.SC_UNAUTHORIZED, "Vui lòng đăng nhập trước khi gửi thư.");
            return;
        }

        String contentType = req.getContentType();
        if (contentType != null && contentType.toLowerCase().startsWith("multipart/form-data")) {
            handleMultipartSend(req, resp, currentUser);
        } else {
            handleJsonSend(req, resp, currentUser);
        }
    }

    private void handleJsonSend(HttpServletRequest req, HttpServletResponse resp, User currentUser) throws IOException {
        try {
            JsonObject payload = JsonUtil.readJsonObject(req);
            String recipientEmail = JsonUtil.getString(payload, "recipientEmail");
            String subject = JsonUtil.getString(payload, "subject");
            String body = JsonUtil.getString(payload, "body");
            Integer parentId = JsonUtil.getInt(payload, "parentId");

            if (recipientEmail == null || recipientEmail.isBlank()
                    || subject == null || subject.isBlank()
                    || body == null || body.isBlank()) {
                JsonUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST, "Vui lòng nhập đầy đủ người nhận, tiêu đề và nội dung.");
                return;
            }

            int emailId = emailService.sendEmail(currentUser, recipientEmail, subject, body, null, parentId);
            sendSuccessResponse(resp, emailId, 0);
        } catch (IllegalArgumentException e) {
            JsonUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST, e.getMessage());
        } catch (Exception e) {
            JsonUtil.sendError(resp, HttpServletResponse.SC_INTERNAL_SERVER_ERROR, "Lỗi khi gửi thư: " + e.getMessage());
        }
    }

    private void handleMultipartSend(HttpServletRequest req, HttpServletResponse resp, User currentUser) throws IOException {
        List<EmailAttachment> savedAttachments = new ArrayList<>();
        try {
            String recipientEmail = readPartText(req, "recipientEmail");
            String subject = readPartText(req, "subject");
            String body = readPartText(req, "body");
            String parentIdRaw = readPartText(req, "parentId");
            Integer parentId = null;
            if (parentIdRaw != null && !parentIdRaw.isBlank()) {
                try {
                    parentId = Integer.parseInt(parentIdRaw.trim());
                } catch (NumberFormatException ignored) {
                }
            }

            if (recipientEmail == null || recipientEmail.isBlank()
                    || subject == null || subject.isBlank()
                    || body == null || body.isBlank()) {
                JsonUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST, "Vui lòng nhập đầy đủ người nhận, tiêu đề và nội dung.");
                return;
            }

            long totalSize = 0L;
            Collection<Part> parts = req.getParts();
            for (Part part : parts) {
                String fieldName = part.getName();
                if (!"files".equals(fieldName) && !"images".equals(fieldName)) {
                    continue;
                }
                String fileName = UploadUtil.extractFileName(part);
                if (fileName == null || fileName.isBlank()) {
                    continue;
                }

                if (savedAttachments.size() >= UploadUtil.MAX_FILE_COUNT) {
                    throw new IllegalArgumentException("Chỉ được đính kèm tối đa " + UploadUtil.MAX_FILE_COUNT + " tệp/ảnh mỗi thư.");
                }

                totalSize += part.getSize();
                if (totalSize > UploadUtil.MAX_TOTAL_SIZE) {
                    throw new IllegalArgumentException("Tổng dung lượng tệp đính kèm vượt quá giới hạn 60 MB.");
                }

                boolean requireImage = "images".equals(fieldName);
                EmailAttachment att = UploadUtil.savePartToDisk(part, requireImage);
                if (att != null) {
                    savedAttachments.add(att);
                }
            }

            int emailId = emailService.sendEmail(currentUser, recipientEmail, subject, body, savedAttachments, parentId);
            sendSuccessResponse(resp, emailId, savedAttachments.size());
        } catch (IllegalStateException e) {
            // Tomcat ném IllegalStateException khi vượt @MultipartConfig maxFileSize / maxRequestSize
            UploadUtil.deleteStoredFilesQuietly(savedAttachments);
            JsonUtil.sendError(resp, HttpServletResponse.SC_REQUEST_ENTITY_TOO_LARGE,
                    "Tệp đính kèm vượt quá dung lượng cho phép (tối đa 25 MB/tệp, tổng 60 MB).");
        } catch (IllegalArgumentException e) {
            UploadUtil.deleteStoredFilesQuietly(savedAttachments);
            JsonUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST, e.getMessage());
        } catch (Exception e) {
            UploadUtil.deleteStoredFilesQuietly(savedAttachments);
            JsonUtil.sendError(resp, HttpServletResponse.SC_INTERNAL_SERVER_ERROR, "Lỗi khi gửi thư: " + e.getMessage());
        }
    }

    private String readPartText(HttpServletRequest req, String name) throws Exception {
        Part part = req.getPart(name);
        if (part == null) {
            return req.getParameter(name);
        }
        return new String(part.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
    }

    private void sendSuccessResponse(HttpServletResponse resp, int emailId, int attachmentCount) throws IOException {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("status", "success");
        result.put("message", attachmentCount > 0 ? "Đã gửi thư kèm " + attachmentCount + " tệp đính kèm" : "Đã gửi thư");
        result.put("emailId", emailId);
        JsonUtil.sendJson(resp, HttpServletResponse.SC_OK, result);
    }
}
