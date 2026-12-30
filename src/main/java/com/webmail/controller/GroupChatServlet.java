package com.webmail.controller;

import com.google.gson.JsonObject;
import com.webmail.model.EmailAttachment;
import com.webmail.model.GroupMessage;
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
import java.util.Collections;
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

@WebServlet(name = "GroupChatServlet", urlPatterns = {"/api/group-messages", "/api/group-attachment"})
@MultipartConfig(
        fileSizeThreshold = 1024 * 1024,
        maxFileSize = 25L * 1024L * 1024L,
        maxRequestSize = 30L * 1024L * 1024L
)
public class GroupChatServlet extends HttpServlet {
    private final EmailService emailService = new EmailService();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        HttpSession session = req.getSession(false);
        User currentUser = (session != null) ? (User) session.getAttribute("user") : null;
        if (currentUser == null) {
            JsonUtil.sendError(resp, HttpServletResponse.SC_UNAUTHORIZED, "Vui lòng đăng nhập.");
            return;
        }

        if ("/api/group-attachment".equals(req.getServletPath())) {
            handleAttachmentDownload(req, resp, currentUser);
            return;
        }

        String groupIdRaw = req.getParameter("groupId");
        int groupId;
        try {
            groupId = Integer.parseInt(groupIdRaw);
        } catch (NumberFormatException e) {
            JsonUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST, "Mã nhóm không hợp lệ.");
            return;
        }

        try {
            List<GroupMessage> messages = emailService.getGroupMessages(groupId, currentUser);
            JsonUtil.sendJson(resp, HttpServletResponse.SC_OK, messages);
        } catch (SecurityException e) {
            JsonUtil.sendError(resp, HttpServletResponse.SC_FORBIDDEN, e.getMessage());
        }
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        req.setCharacterEncoding("UTF-8");
        HttpSession session = req.getSession(false);
        User currentUser = (session != null) ? (User) session.getAttribute("user") : null;
        if (currentUser == null) {
            JsonUtil.sendError(resp, HttpServletResponse.SC_UNAUTHORIZED, "Vui lòng đăng nhập.");
            return;
        }

        EmailAttachment savedAttachment = null;
        try {
            Integer groupId;
            String content;
            String ct = req.getContentType();

            if (ct != null && ct.toLowerCase().startsWith("multipart/form-data")) {
                String gidRaw = readPartText(req, "groupId");
                groupId = (gidRaw != null && !gidRaw.isBlank()) ? Integer.parseInt(gidRaw.trim()) : null;
                content = readPartText(req, "content");
                Part filePart = req.getPart("file");
                if (filePart != null && filePart.getSize() > 0) {
                    savedAttachment = UploadUtil.savePartToDisk(filePart, false);
                }
            } else {
                JsonObject payload = JsonUtil.readJsonObject(req);
                groupId = JsonUtil.getInt(payload, "groupId");
                content = JsonUtil.getString(payload, "content");
            }

            if (groupId == null) {
                throw new IllegalArgumentException("Thiếu mã nhóm (groupId).");
            }

            GroupMessage saved = emailService.sendGroupChatMessage(currentUser, groupId, content, savedAttachment);
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("status", "success");
            result.put("message", saved);
            JsonUtil.sendJson(resp, HttpServletResponse.SC_CREATED, result);
        } catch (IllegalStateException e) {
            if (savedAttachment != null) {
                UploadUtil.deleteStoredFilesQuietly(Collections.singletonList(savedAttachment));
            }
            JsonUtil.sendError(resp, HttpServletResponse.SC_REQUEST_ENTITY_TOO_LARGE,
                    "Tệp đính kèm vượt quá giới hạn 25 MB.");
        } catch (SecurityException e) {
            if (savedAttachment != null) {
                UploadUtil.deleteStoredFilesQuietly(Collections.singletonList(savedAttachment));
            }
            JsonUtil.sendError(resp, HttpServletResponse.SC_FORBIDDEN, e.getMessage());
        } catch (IllegalArgumentException e) {
            if (savedAttachment != null) {
                UploadUtil.deleteStoredFilesQuietly(Collections.singletonList(savedAttachment));
            }
            JsonUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST, e.getMessage());
        } catch (Exception e) {
            if (savedAttachment != null) {
                UploadUtil.deleteStoredFilesQuietly(Collections.singletonList(savedAttachment));
            }
            JsonUtil.sendError(resp, HttpServletResponse.SC_INTERNAL_SERVER_ERROR, "Lỗi gửi tin nhắn nhóm: " + e.getMessage());
        }
    }

    private void handleAttachmentDownload(HttpServletRequest req, HttpServletResponse resp, User currentUser) throws IOException {
        int msgId;
        try {
            msgId = Integer.parseInt(req.getParameter("id"));
        } catch (NumberFormatException e) {
            JsonUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST, "Mã tệp không hợp lệ.");
            return;
        }

        GroupMessage msg = emailService.getGroupAttachmentForUser(msgId, currentUser.getId());
        if (msg == null || msg.getStoredName() == null) {
            JsonUtil.sendError(resp, HttpServletResponse.SC_NOT_FOUND, "Không tìm thấy tệp hoặc bạn không thuộc nhóm này.");
            return;
        }

        Path filePath = UploadUtil.getUploadDirectory().resolve(msg.getStoredName());
        if (!Files.exists(filePath)) {
            JsonUtil.sendError(resp, HttpServletResponse.SC_NOT_FOUND, "Tệp không còn tồn tại trên máy chủ.");
            return;
        }

        boolean forceDownload = "1".equals(req.getParameter("download")) || "true".equalsIgnoreCase(req.getParameter("download"));
        String dispositionType = (msg.isImage() && !forceDownload) ? "inline" : "attachment";
        String encodedName = URLEncoder.encode(msg.getAttachmentName(), StandardCharsets.UTF_8).replace("+", "%20");

        resp.setContentType(msg.getContentType() != null ? msg.getContentType() : "application/octet-stream");
        resp.setContentLengthLong(Files.size(filePath));
        resp.setHeader("Content-Disposition", dispositionType + "; filename*=UTF-8''" + encodedName);

        try (OutputStream out = resp.getOutputStream()) {
            Files.copy(filePath, out);
            out.flush();
        }
    }

    private String readPartText(HttpServletRequest req, String name) throws Exception {
        Part part = req.getPart(name);
        if (part == null) {
            return req.getParameter(name);
        }
        return new String(part.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
    }
}
