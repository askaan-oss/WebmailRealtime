/**
 * api.js — Tầng giao tiếp REST API cho WebmailRealtime (TV3 - Frontend)
 *
 * Khi ghép nối Backend thật (Giai đoạn 5), chỉ cần đổi USE_MOCK = false.
 */
(function (global) {
    "use strict";

    // =========================================================================
    // CẤU HÌNH CHẾ ĐỘ MOCK / REAL API
    // =========================================================================
    const USE_MOCK = false;

    /**
     * Tự động xác định đường dẫn context của ứng dụng Web (ví dụ: /WebmailRealtime).
     */
    function detectContextPath() {
        if (window.location.protocol === "file:") {
            return "http://localhost:8080/WebmailRealtime";
        }
        const pathParts = window.location.pathname.split("/").filter(Boolean);
        if (pathParts.length > 0 && pathParts[0].toLowerCase() === "webmailrealtime") {
            return "/" + pathParts[0];
        }
        return "";
    }

    const API_BASE = detectContextPath() + "/api";

    // =========================================================================
    // DỮ LIỆU GIẢ (MOCK DATA) PHỤC VỤ TEST ĐỘC LẬP GIAI ĐOẠN 3 & 4
    // =========================================================================
    const MOCK_USERS = [
        { id: 1, fullName: "Nguyễn Văn A", email: "user1@webmail.com", password: "123456", role: "ADMIN" },
        { id: 2, fullName: "Trần Thị B", email: "user2@webmail.com", password: "123456", role: "USER" }
    ];

    const MOCK_GROUPS = [
        { id: 1, name: "General", description: "Kênh thông báo chung toàn hệ thống", memberCount: 2 }
    ];

    const MOCK_EMAILS = [
        {
            id: 101,
            folder: "inbox",
            senderName: "Trần Thị B",
            senderEmail: "user2@webmail.com",
            subject: "Chốt hợp đồng API & WebSocket cho PurrChat",
            body: "Chào bạn,\n\nMình đã chốt xong các endpoint /api/login, /api/emails, /api/send, /api/read và WebSocket /ws.\nBạn kiểm tra lại giao diện 3 cột và Popup Toast giúp mình nhé.\n\nTrân trọng,\nTrần Thị B",
            isRead: false,
            isStarred: true,
            sentAt: "2026-12-17 13:45:00"
        },
        {
            id: 102,
            folder: "inbox",
            senderName: "Hệ thống PurrChat",
            senderEmail: "noreply@webmail.com",
            subject: "Chào mừng bạn đến với PurrChat",
            body: "Xin chào,\n\nTài khoản của bạn đã được kích hoạt thành công. Bạn có thể soạn thư mới, đánh dấu sao, xóa thư hoặc thử mô phỏng thông báo đẩy Real-time ngay từ Console (F12) với lệnh:\n\nwindow.simulateNewEmail()\n\nChúc bạn làm việc hiệu quả!",
            isRead: false,
            isStarred: false,
            sentAt: "2026-12-17 10:15:00"
        },
        {
            id: 103,
            folder: "inbox",
            senderName: "Trần Thị B",
            senderEmail: "user2@webmail.com",
            subject: "Tài liệu kịch bản CSDL webmail_db.sql",
            body: "Mình vừa cập nhật file webmail_db.sql trên nhánh main với 3 bảng users, emails và email_recipients. Nhờ mọi người pull về đồng bộ nhé.",
            isRead: true,
            isStarred: false,
            sentAt: "2026-12-16 18:20:00"
        },
        {
            id: 201,
            folder: "sent",
            senderName: "Nguyễn Văn A",
            senderEmail: "user1@webmail.com",
            recipientEmail: "user2@webmail.com",
            subject: "Cập nhật tiến độ giao diện Frontend MVP",
            body: "Chào B,\n\nMình đã dựng xong login.html, index.html 3 cột chuẩn Gmail và đang test Toast Real-time bằng Mock Mode.\n\nThân,\nA",
            isRead: true,
            isStarred: false,
            sentAt: "2026-12-17 11:05:00"
        },
        {
            id: 301,
            folder: "trash",
            senderName: "Thông báo cũ",
            senderEmail: "archive@webmail.com",
            subject: "Bản nháp lịch họp tuần trước",
            body: "Thư này đã được chuyển vào thùng rác để kiểm thử hiển thị mục Trash.",
            isRead: true,
            isStarred: false,
            sentAt: "2026-12-12 09:00:00"
        }
    ];

    let nextMockId = 400;

    function formatNowTimestamp() {
        const d = new Date();
        const pad = (n) => String(n).padStart(2, "0");
        return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())} ${pad(d.getHours())}:${pad(d.getMinutes())}:${pad(d.getSeconds())}`;
    }

    function delay(ms) {
        return new Promise((resolve) => setTimeout(resolve, ms));
    }

    function getCurrentSessionUser() {
        try {
            const raw = sessionStorage.getItem("webmail_user");
            return raw ? JSON.parse(raw) : null;
        } catch (e) {
            return null;
        }
    }

    // =========================================================================
    // HÀM GỌI FETCH CHUNG (REAL API)
    // =========================================================================
    async function requestJson(endpoint, options) {
        const response = await fetch(API_BASE + endpoint, Object.assign({
            credentials: "include",
            headers: {
                "Content-Type": "application/json"
            }
        }, options));

        let data = null;
        try {
            data = await response.json();
        } catch (e) {
            data = null;
        }

        if (!response.ok) {
            if (response.status === 401 && !window.location.pathname.endsWith("login.html")) {
                sessionStorage.removeItem("webmail_user");
                window.location.href = "login.html";
            }
            const message = (data && data.message) || `Lỗi máy chủ (HTTP ${response.status})`;
            throw new Error(message);
        }

        return data;
    }

    // =========================================================================
    // PUBLIC API (KHỚP HỢP ĐỒNG JSON MỤC 3)
    // =========================================================================
    const WebmailAPI = {
        USE_MOCK: USE_MOCK,
        API_BASE: API_BASE,

        /**
         * 1. Đăng nhập: POST /api/login
         */
        async login(email, password) {
            if (USE_MOCK) {
                await delay(200);
                const found = MOCK_USERS.find(
                    (u) => u.email.toLowerCase() === email.toLowerCase() && u.password === password
                );
                if (!found) {
                    return { status: "error", message: "Email hoặc mật khẩu không đúng (Mock: dùng mật khẩu 123456)." };
                }
                return {
                    status: "success",
                    user: { id: found.id, fullName: found.fullName, email: found.email, role: found.role || "USER" }
                };
            }

            return requestJson("/login", {
                method: "POST",
                body: JSON.stringify({ email, password })
            });
        },

        /**
         * Đăng ký: POST /api/register
         */
        async register(fullName, email, password) {
            if (USE_MOCK) {
                await delay(250);
                const exists = MOCK_USERS.some((u) => u.email.toLowerCase() === email.toLowerCase());
                if (exists) {
                    return { status: "error", message: "Email này đã tồn tại trong hệ thống." };
                }
                const newUser = {
                    id: MOCK_USERS.length + 1,
                    fullName,
                    email,
                    password
                };
                MOCK_USERS.push(newUser);
                return { status: "success", message: "Đăng ký tài khoản thành công! Vui lòng đăng nhập." };
            }

            return requestJson("/register", {
                method: "POST",
                body: JSON.stringify({ fullName, email, password })
            });
        },

        /**
         * Đăng xuất: POST /api/logout
         */
        async logout() {
            sessionStorage.removeItem("webmail_user");
            if (USE_MOCK) {
                return { status: "success" };
            }
            try {
                return await requestJson("/logout", { method: "POST" });
            } catch (e) {
                return { status: "success" };
            }
        },

        /**
         * 2. Lấy danh sách thư: GET /api/emails?type=inbox|sent|trash
         */
        async getEmails(type) {
            const folder = type || "inbox";
            if (USE_MOCK) {
                await delay(120);
                return MOCK_EMAILS
                    .filter((m) => m.folder === folder)
                    .map((m) => Object.assign({}, m));
            }

            return requestJson(`/emails?type=${encodeURIComponent(folder)}`, {
                method: "GET"
            });
        },

        /**
         * 3. Gửi thư mới / Trả lời theo chuỗi: POST /api/send
         */
        async sendEmail(recipientEmail, subject, body, attachments, parentId) {
            const items = Array.isArray(attachments) ? attachments : [];
            if (USE_MOCK) {
                await delay(200);
                const user = getCurrentSessionUser() || { fullName: "Nguyễn Văn A", email: "user1@webmail.com" };
                const created = {
                    id: ++nextMockId,
                    folder: "sent",
                    parentId: parentId || null,
                    senderName: `Đến: ${recipientEmail}`,
                    senderEmail: recipientEmail,
                    fromName: user.fullName,
                    fromEmail: user.email,
                    subject,
                    body,
                    isRead: true,
                    isStarred: false,
                    sentAt: formatNowTimestamp(),
                    attachments: items.map((item, idx) => ({
                        id: Date.now() + idx,
                        fileName: item.file.name,
                        contentType: item.file.type || "application/octet-stream",
                        fileSize: item.file.size,
                        isImage: Boolean(item.isImage),
                        previewUrl: item.previewUrl || null
                    }))
                };
                MOCK_EMAILS.unshift(created);
                return { status: "success", message: "Đã gửi thư", emailId: created.id };
            }

            if (items.length > 0) {
                const formData = new FormData();
                formData.append("recipientEmail", recipientEmail);
                formData.append("subject", subject);
                formData.append("body", body);
                if (parentId != null) {
                    formData.append("parentId", String(parentId));
                }
                items.forEach((item) => {
                    const fieldName = item.isImage ? "images" : "files";
                    formData.append(fieldName, item.file, item.file.name);
                });

                const response = await fetch(API_BASE + "/send", {
                    method: "POST",
                    credentials: "include",
                    body: formData
                });
                let data = null;
                try {
                    data = await response.json();
                } catch (e) {
                    data = null;
                }
                if (!response.ok) {
                    if (response.status === 401 && !window.location.pathname.endsWith("login.html")) {
                        sessionStorage.removeItem("webmail_user");
                        window.location.href = "login.html";
                    }
                    throw new Error((data && data.message) || `Lỗi máy chủ (HTTP ${response.status})`);
                }
                return data;
            }

            const payload = { recipientEmail, subject, body };
            if (parentId != null) {
                payload.parentId = Number(parentId);
            }
            return requestJson("/send", {
                method: "POST",
                body: JSON.stringify(payload)
            });
        },

        async getThread(emailId) {
            if (USE_MOCK) {
                const found = MOCK_EMAILS.find((m) => m.id === emailId);
                return found ? [Object.assign({}, found)] : [];
            }
            return requestJson(`/thread?emailId=${encodeURIComponent(emailId)}`, { method: "GET" });
        },

        async getContacts() {
            if (USE_MOCK) {
                return MOCK_USERS.map((u) => ({
                    id: u.id,
                    fullName: u.fullName,
                    email: u.email,
                    role: u.role || "USER",
                    online: true
                }));
            }
            return requestJson("/contacts", { method: "GET" });
        },

        getAttachmentUrl(attachmentId, forceDownload) {
            return `${API_BASE}/attachment?id=${encodeURIComponent(attachmentId)}${forceDownload ? "&download=1" : ""}`;
        },

        async getGroupMessages(groupId) {
            if (USE_MOCK) return [];
            return requestJson(`/group-messages?groupId=${encodeURIComponent(groupId)}`, { method: "GET" });
        },

        async sendGroupChatMessage(groupId, content, file) {
            if (USE_MOCK) {
                return { status: "success", message: { id: Date.now(), groupId, content } };
            }
            if (file) {
                const formData = new FormData();
                formData.append("groupId", String(groupId));
                formData.append("content", content || "");
                formData.append("file", file, file.name);
                const response = await fetch(API_BASE + "/group-messages", {
                    method: "POST",
                    credentials: "include",
                    body: formData
                });
                let data = null;
                try { data = await response.json(); } catch (e) { data = null; }
                if (!response.ok) {
                    throw new Error((data && data.message) || `Lỗi máy chủ (HTTP ${response.status})`);
                }
                return data;
            }
            return requestJson("/group-messages", {
                method: "POST",
                body: JSON.stringify({ groupId: Number(groupId), content })
            });
        },

        getGroupAttachmentUrl(messageId, forceDownload) {
            return `${API_BASE}/group-attachment?id=${encodeURIComponent(messageId)}${forceDownload ? "&download=1" : ""}`;
        },

        async deleteGroup(groupId) {
            if (USE_MOCK) {
                return { status: "success", message: "Đã xóa nhóm chat." };
            }
            return requestJson(`/groups?id=${encodeURIComponent(groupId)}`, { method: "DELETE" });
        },

        async leaveGroup(groupId) {
            if (USE_MOCK) {
                return { status: "success", message: "Đã rời khỏi nhóm chat." };
            }
            return requestJson(`/group-members?groupId=${encodeURIComponent(groupId)}`, { method: "DELETE" });
        },

        async getNotifications() {
            if (USE_MOCK) {
                return { unreadCount: 0, items: [] };
            }
            return requestJson("/notifications", { method: "GET" });
        },

        async markNotificationsRead(action, id) {
            if (USE_MOCK) {
                return { status: "success" };
            }
            return requestJson("/notifications", {
                method: "POST",
                body: JSON.stringify({ action, id })
            });
        },

        /**
         * 4. Cập nhật trạng thái thư: POST /api/read
         * action: "read" | "star" | "delete"
         */
        async updateEmailStatus(emailId, action) {
            if (USE_MOCK) {
                await delay(80);
                const idx = MOCK_EMAILS.findIndex((m) => m.id === emailId);
                if (idx === -1) {
                    return { status: "error", message: "Không tìm thấy thư." };
                }
                const target = MOCK_EMAILS[idx];
                if (action === "read") {
                    target.isRead = true;
                } else if (action === "star") {
                    target.isStarred = !target.isStarred;
                } else if (action === "delete") {
                    if (target.folder === "trash") {
                        MOCK_EMAILS.splice(idx, 1);
                    } else {
                        target.folder = "trash";
                    }
                }
                return { status: "success" };
            }

            return requestJson("/read", {
                method: "POST",
                body: JSON.stringify({ emailId, action })
            });
        },

        /**
         * 5. Lấy danh sách kênh/nhóm thông báo: GET /api/groups (Đề tài 9)
         */
        async getGroups() {
            if (USE_MOCK) {
                await delay(100);
                return MOCK_GROUPS.map((g) => Object.assign({}, g));
            }
            return requestJson("/groups", { method: "GET" });
        },

        /**
         * Lấy danh sách người dùng (chỉ ADMIN): GET /api/users
         */
        async getUsers() {
            if (USE_MOCK) {
                await delay(100);
                return MOCK_USERS.map((u) => ({
                    id: u.id,
                    fullName: u.fullName,
                    email: u.email,
                    role: u.role || "USER"
                }));
            }
            return requestJson("/users", { method: "GET" });
        },

        /**
         * Tạo nhóm mới và thêm thành viên (chỉ ADMIN): POST /api/groups
         */
        async createGroup(name, description, memberIds) {
            if (USE_MOCK) {
                await delay(200);
                const exists = MOCK_GROUPS.some((g) => g.name.toLowerCase() === name.trim().toLowerCase());
                if (exists) {
                    throw new Error(`Tên nhóm '${name.trim()}' đã tồn tại.`);
                }
                const newGroup = {
                    id: MOCK_GROUPS.length + 1,
                    name: name.trim(),
                    description: (description || "").trim(),
                    memberCount: Array.isArray(memberIds) ? memberIds.length : 0
                };
                MOCK_GROUPS.push(newGroup);
                return { status: "success", message: `Đã tạo nhóm '${newGroup.name}' thành công!`, groupId: newGroup.id };
            }
            return requestJson("/groups", {
                method: "POST",
                body: JSON.stringify({
                    name: name.trim(),
                    description: (description || "").trim(),
                    memberIds: memberIds.map(Number)
                })
            });
        },

        /**
         * 6. Gửi thông báo theo kênh/nhóm (chỉ ADMIN): POST /api/send-group (Đề tài 9)
         */
        async sendGroupEmail(groupId, subject, body) {
            if (USE_MOCK) {
                await delay(200);
                const user = getCurrentSessionUser();
                if (!user || user.role !== "ADMIN") {
                    throw new Error("403 Forbidden: Chỉ tài khoản ADMIN mới được gửi thông báo nhóm.");
                }
                const group = MOCK_GROUPS.find((g) => g.id === Number(groupId));
                const created = {
                    id: ++nextMockId,
                    folder: "sent",
                    senderName: `Đến nhóm: ${group ? group.name : "#" + groupId}`,
                    senderEmail: "group@webmail.com",
                    subject,
                    body,
                    isRead: true,
                    isStarred: false,
                    sentAt: formatNowTimestamp()
                };
                MOCK_EMAILS.unshift(created);
                return { status: "success", message: "Đã gửi thông báo đến toàn bộ thành viên nhóm.", emailId: created.id };
            }
            return requestJson("/send-group", {
                method: "POST",
                body: JSON.stringify({ groupId: Number(groupId), subject, body })
            });
        },

        /**
         * Hỗ trợ chèn thư mới vào danh sách Mock khi nhận sự kiện Push/Simulate.
         */
        _injectMockIncomingEmail(notification) {
            if (!USE_MOCK) return null;
            const exists = MOCK_EMAILS.find((m) => m.id === notification.emailId);
            if (exists) return exists;
            const incoming = {
                id: notification.emailId || ++nextMockId,
                folder: "inbox",
                senderName: notification.senderName || "Người gửi",
                senderEmail: notification.senderEmail || "unknown@webmail.com",
                subject: notification.subject || "(Không có tiêu đề)",
                body: notification.body || notification.preview || "",
                isRead: false,
                isStarred: false,
                sentAt: notification.timestamp || formatNowTimestamp()
            };
            MOCK_EMAILS.unshift(incoming);
            return incoming;
        }
    };

    global.WebmailAPI = WebmailAPI;
})(window);
