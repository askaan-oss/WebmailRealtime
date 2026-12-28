package com.webmail.util;

import com.webmail.model.EmailAttachment;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import javax.servlet.http.Part;

public final class UploadUtil {
    public static final long MAX_FILE_SIZE = 25L * 1024L * 1024L;     // 25 MB / tệp
    public static final long MAX_TOTAL_SIZE = 60L * 1024L * 1024L;    // 60 MB / thư
    public static final int MAX_FILE_COUNT = 5;                       // Tối đa 5 tệp/ảnh

    private static final Set<String> IMAGE_MIME_TYPES = new HashSet<>(Arrays.asList(
            "image/jpeg", "image/jpg", "image/png", "image/gif", "image/webp"
    ));

    private static final Set<String> IMAGE_EXTENSIONS = new HashSet<>(Arrays.asList(
            ".jpg", ".jpeg", ".png", ".gif", ".webp"
    ));

    private UploadUtil() {}

    public static Path getUploadDirectory() throws IOException {
        String envDir = System.getenv("UPLOAD_DIR");
        Path dir = (envDir != null && !envDir.isBlank())
                ? Paths.get(envDir.trim())
                : Paths.get(System.getProperty("user.home"), "webmail_uploads");
        if (!Files.exists(dir)) {
            Files.createDirectories(dir);
        }
        return dir;
    }

    public static String extractFileName(Part part) {
        String submitted = part.getSubmittedFileName();
        if (submitted == null || submitted.isBlank()) {
            return null;
        }
        // Loại bỏ đường dẫn cục bộ nếu trình duyệt gửi kèm
        String normalized = submitted.replace("\\", "/");
        int slash = normalized.lastIndexOf('/');
        String base = (slash >= 0) ? normalized.substring(slash + 1) : normalized;
        return base.trim();
    }

    public static boolean isImageFile(String contentType, String fileName) {
        if (contentType != null && IMAGE_MIME_TYPES.contains(contentType.toLowerCase())) {
            return true;
        }
        if (fileName != null) {
            int dot = fileName.lastIndexOf('.');
            if (dot >= 0) {
                String ext = fileName.substring(dot).toLowerCase();
                return IMAGE_EXTENSIONS.contains(ext);
            }
        }
        return false;
    }

    public static EmailAttachment savePartToDisk(Part part, boolean requireImage) throws IOException {
        String originalName = extractFileName(part);
        if (originalName == null || originalName.isBlank()) {
            return null;
        }

        long size = part.getSize();
        if (size <= 0) {
            throw new IllegalArgumentException("Tệp '" + originalName + "' rỗng.");
        }
        if (size > MAX_FILE_SIZE) {
            throw new IllegalArgumentException("Tệp '" + originalName + "' vượt quá giới hạn 25 MB.");
        }

        String contentType = part.getContentType();
        if (contentType == null || contentType.isBlank()) {
            contentType = "application/octet-stream";
        }

        boolean isImage = isImageFile(contentType, originalName);
        if (requireImage && !isImage) {
            throw new IllegalArgumentException("Tệp '" + originalName + "' không phải định dạng ảnh hợp lệ (JPG, PNG, GIF, WEBP).");
        }

        String ext = "";
        int dot = originalName.lastIndexOf('.');
        if (dot >= 0 && dot < originalName.length() - 1) {
            String rawExt = originalName.substring(dot).replaceAll("[^a-zA-Z0-9.]", "");
            if (rawExt.length() <= 12) {
                ext = rawExt.toLowerCase();
            }
        }

        String storedName = UUID.randomUUID().toString().replace("-", "") + ext;
        Path target = getUploadDirectory().resolve(storedName);
        try (InputStream in = part.getInputStream()) {
            Files.copy(in, target, StandardCopyOption.REPLACE_EXISTING);
        }

        EmailAttachment att = new EmailAttachment();
        att.setFileName(originalName);
        att.setStoredName(storedName);
        att.setContentType(contentType);
        att.setFileSize(size);
        att.setImage(isImage);
        return att;
    }

    public static void deleteStoredFilesQuietly(Iterable<EmailAttachment> attachments) {
        if (attachments == null) return;
        try {
            Path dir = getUploadDirectory();
            for (EmailAttachment att : attachments) {
                if (att != null && att.getStoredName() != null) {
                    Files.deleteIfExists(dir.resolve(att.getStoredName()));
                }
            }
        } catch (IOException ignored) {
        }
    }
}
