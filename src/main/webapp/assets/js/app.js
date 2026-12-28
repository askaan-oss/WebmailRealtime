/**
 * app.js — Điều khiển DOM, danh sách thư, khung đọc chi tiết và Popup Toast Real-time
 */
(function (global) {
    "use strict";

    const FOLDER_LABELS = {
        inbox: "Hộp thư đến",
        sent: "Đã gửi",
        trash: "Thùng rác"
    };

    const state = {
        user: null,
        currentFolder: "inbox",
        emails: [],
        selectedEmailId: null,
        searchQuery: "",
        inboxUnreadCount: 0,
        lastToastEmailId: null
    };

    // DOM Elements
    const dom = {
        searchInput: document.getElementById("searchInput"),
        wsStatusBadge: document.getElementById("wsStatusBadge"),
        wsStatusText: document.getElementById("wsStatusText"),
        currentUserAvatar: document.getElementById("currentUserAvatar"),
        currentUserName: document.getElementById("currentUserName"),
        currentUserRoleBadge: document.getElementById("currentUserRoleBadge"),
        currentUserEmail: document.getElementById("currentUserEmail"),
        logoutBtn: document.getElementById("logoutBtn"),
        groupBroadcastBtn: document.getElementById("groupBroadcastBtn"),
        modeIndicator: document.getElementById("modeIndicator"),

        folderBtns: document.querySelectorAll(".folder-btn"),
        inboxUnreadBadge: document.getElementById("inboxUnreadBadge"),
        folderTitle: document.getElementById("folderTitle"),
        folderCount: document.getElementById("folderCount"),
        refreshBtn: document.getElementById("refreshBtn"),
        emailListContainer: document.getElementById("emailListContainer"),

        detailEmptyState: document.getElementById("detailEmptyState"),
        detailContent: document.getElementById("detailContent"),
        detailSubject: document.getElementById("detailSubject"),
        detailAvatar: document.getElementById("detailAvatar"),
        detailSenderName: document.getElementById("detailSenderName"),
        detailSenderEmail: document.getElementById("detailSenderEmail"),
        detailSentAt: document.getElementById("detailSentAt"),
        detailBody: document.getElementById("detailBody"),
        detailReadStatus: document.getElementById("detailReadStatus"),
        detailReplyBtn: document.getElementById("detailReplyBtn"),
        detailStarBtn: document.getElementById("detailStarBtn"),
        detailDeleteBtn: document.getElementById("detailDeleteBtn"),

        composeModalEl: document.getElementById("composeModal"),
        composeForm: document.getElementById("composeForm"),
        composeAlert: document.getElementById("composeAlert"),
        recipientEmail: document.getElementById("recipientEmail"),
        emailSubject: document.getElementById("emailSubject"),
        emailBody: document.getElementById("emailBody"),
        sendEmailBtn: document.getElementById("sendEmailBtn"),

        groupModalEl: document.getElementById("groupModal"),
        groupForm: document.getElementById("groupForm"),
        groupAlert: document.getElementById("groupAlert"),
        groupSelect: document.getElementById("groupSelect"),
        groupSubject: document.getElementById("groupSubject"),
        groupBody: document.getElementById("groupBody"),
        sendGroupBtn: document.getElementById("sendGroupBtn"),

        notificationToastEl: document.getElementById("notificationToast"),
        toastClickTarget: document.getElementById("toastClickTarget"),
        toastSender: document.getElementById("toastSender"),
        toastTime: document.getElementById("toastTime"),
        toastSubject: document.getElementById("toastSubject"),
        toastPreview: document.getElementById("toastPreview"),

        actionToastEl: document.getElementById("actionToast"),
        actionToastMessage: document.getElementById("actionToastMessage")
    };

    let wsClient = null;

    // =========================================================================
    // HELPERS
    // =========================================================================
    function escapeHtml(text) {
        const div = document.createElement("div");
        div.textContent = text == null ? "" : String(text);
        return div.innerHTML;
    }

    function getInitials(nameOrEmail) {
        if (!nameOrEmail) return "U";
        const parts = nameOrEmail.trim().split(/\s+/);
        if (parts.length >= 2) {
            return (parts[0][0] + parts[parts.length - 1][0]).toUpperCase();
        }
        return nameOrEmail.trim().slice(0, 2).toUpperCase();
    }

    function formatShortTime(timestamp) {
        if (!timestamp) return "";
        const str = String(timestamp);
        // "2026-12-17 13:45:00" -> "13:45" if today, else "17/12"
        const match = str.match(/^(\d{4})-(\d{2})-(\d{2})[ T](\d{2}):(\d{2})/);
        if (!match) return str;
        const [, year, month, day, hour, minute] = match;
        const now = new Date();
        const isToday =
            now.getFullYear() === Number(year) &&
            now.getMonth() + 1 === Number(month) &&
            now.getDate() === Number(day);
        return isToday ? `${hour}:${minute}` : `${day}/${month}`;
    }

    function showActionToast(message) {
        dom.actionToastMessage.textContent = message;
        bootstrap.Toast.getOrCreateInstance(dom.actionToastEl).show();
    }

    function setComposeAlert(message, type) {
        if (!message) {
            dom.composeAlert.className = "alert d-none py-2 px-3 small";
            dom.composeAlert.textContent = "";
            return;
        }
        dom.composeAlert.className = `alert alert-${type || "danger"} py-2 px-3 small`;
        dom.composeAlert.textContent = message;
    }

    function updateWsStatusUI(status) {
        dom.wsStatusBadge.classList.remove("ws-connected", "ws-reconnecting", "ws-disconnected");
        if (status === "connected") {
            dom.wsStatusBadge.classList.add("ws-connected");
            dom.wsStatusText.textContent = "Real-time: Online";
        } else if (status === "mock") {
            dom.wsStatusBadge.classList.add("ws-connected");
            dom.wsStatusText.textContent = "Mock Mode (Sẵn sàng)";
        } else if (status === "reconnecting") {
            dom.wsStatusBadge.classList.add("ws-reconnecting");
            dom.wsStatusText.textContent = "Đang kết nối lại...";
        } else {
            dom.wsStatusBadge.classList.add("ws-disconnected");
            dom.wsStatusText.textContent = "Ngoại tuyến";
        }
    }

    function updateInboxUnreadBadge(count) {
        state.inboxUnreadCount = Math.max(0, count);
        if (state.inboxUnreadCount > 0) {
            dom.inboxUnreadBadge.textContent = state.inboxUnreadCount;
            dom.inboxUnreadBadge.classList.remove("d-none");
        } else {
            dom.inboxUnreadBadge.textContent = "0";
            dom.inboxUnreadBadge.classList.add("d-none");
        }
    }

    // =========================================================================
    // AUTH & INIT
    // =========================================================================
    function loadCurrentUser() {
        try {
            const raw = sessionStorage.getItem("webmail_user");
            if (!raw) return null;
            return JSON.parse(raw);
        } catch (e) {
            return null;
        }
    }

    function renderUserHeader() {
        if (!state.user) return;
        const name = state.user.fullName || state.user.email || "Người dùng";
        dom.currentUserName.textContent = name;
        dom.currentUserEmail.textContent = state.user.email || "";
        dom.currentUserAvatar.textContent = getInitials(name);

        const isAdmin = String(state.user.role || "").toUpperCase() === "ADMIN";
        dom.currentUserRoleBadge.classList.toggle("d-none", !isAdmin);
        dom.groupBroadcastBtn.classList.toggle("d-none", !isAdmin);

        if (window.WebmailAPI.USE_MOCK) {
            dom.modeIndicator.innerHTML = '<i class="bi bi-cpu text-primary"></i><span>Chế độ: Mock Data</span>';
        } else {
            dom.modeIndicator.innerHTML = '<i class="bi bi-hdd-network text-success"></i><span>Chế độ: Live API</span>';
        }
    }

    // =========================================================================
    // EMAIL LIST & DETAIL RENDERING
    // =========================================================================
    function getFilteredEmails() {
        const q = state.searchQuery.trim().toLowerCase();
        if (!q) return state.emails;
        return state.emails.filter((m) => {
            const hay = `${m.senderName || ""} ${m.senderEmail || ""} ${m.subject || ""} ${m.body || ""}`.toLowerCase();
            return hay.includes(q);
        });
    }

    function renderEmailList() {
        const list = getFilteredEmails();
        dom.folderTitle.textContent = FOLDER_LABELS[state.currentFolder] || state.currentFolder;
        dom.folderCount.textContent = list.length;

        if (state.currentFolder === "inbox") {
            const unread = state.emails.filter((m) => !m.isRead).length;
            updateInboxUnreadBadge(unread);
        }

        if (list.length === 0) {
            dom.emailListContainer.innerHTML = `
                <div class="text-center py-5 px-3 text-muted">
                    <i class="bi bi-inbox fs-2 d-block mb-2 opacity-50"></i>
                    <div class="small fw-medium">Không có thư nào trong mục này</div>
                </div>
            `;
            return;
        }

        const html = list.map((email) => {
            const isUnread = !email.isRead;
            const isActive = email.id === state.selectedEmailId;
            const previewText = (email.body || "").replace(/\s+/g, " ").trim();
            const classes = [
                "email-item",
                isUnread ? "unread" : "",
                isActive ? "active" : ""
            ].filter(Boolean).join(" ");

            return `
                <div class="${classes}" data-email-id="${email.id}" role="button" tabindex="0">
                    <button type="button"
                            class="star-btn ${email.isStarred ? "starred" : ""}"
                            data-action="star"
                            data-email-id="${email.id}"
                            title="${email.isStarred ? "Bỏ gắn sao" : "Gắn sao"}">
                        <i class="bi ${email.isStarred ? "bi-star-fill" : "bi-star"}"></i>
                    </button>
                    <div class="email-item-main">
                        <div class="email-item-top">
                            <span class="email-sender">
                                ${isUnread ? '<span class="unread-dot" title="Chưa đọc"></span>' : ""}
                                ${escapeHtml(email.senderName || email.senderEmail)}
                            </span>
                            <span class="email-time">${escapeHtml(formatShortTime(email.sentAt))}</span>
                        </div>
                        <div class="email-subject">${escapeHtml(email.subject || "(Không có tiêu đề)")}</div>
                        <div class="email-preview">${escapeHtml(previewText)}</div>
                    </div>
                </div>
            `;
        }).join("");

        dom.emailListContainer.innerHTML = html;
    }

    function renderEmailDetail(email) {
        if (!email) {
            dom.detailContent.classList.add("d-none");
            dom.detailEmptyState.classList.remove("d-none");
            return;
        }

        dom.detailEmptyState.classList.add("d-none");
        dom.detailContent.classList.remove("d-none");

        dom.detailSubject.textContent = email.subject || "(Không có tiêu đề)";
        dom.detailAvatar.textContent = getInitials(email.senderName || email.senderEmail);
        dom.detailSenderName.textContent = email.senderName || "Không rõ";
        dom.detailSenderEmail.textContent = email.senderEmail ? `<${email.senderEmail}>` : "";
        dom.detailSentAt.textContent = email.sentAt || "";
        dom.detailBody.textContent = email.body || "";

        dom.detailReadStatus.textContent = email.isRead ? "Đã đọc" : "Chưa đọc";
        if (email.isStarred) {
            dom.detailStarBtn.className = "btn btn-sm btn-warning text-dark";
            dom.detailStarBtn.innerHTML = '<i class="bi bi-star-fill me-1"></i><span>Đã gắn sao</span>';
        } else {
            dom.detailStarBtn.className = "btn btn-sm btn-outline-warning";
            dom.detailStarBtn.innerHTML = '<i class="bi bi-star me-1"></i><span>Gắn sao</span>';
        }
    }

    // =========================================================================
    // DATA ACTIONS
    // =========================================================================
    async function loadFolder(folder, keepSelection) {
        state.currentFolder = folder;
        if (!keepSelection) {
            state.selectedEmailId = null;
            renderEmailDetail(null);
        }

        dom.folderBtns.forEach((btn) => {
            btn.classList.toggle("active", btn.dataset.folder === folder);
        });

        dom.emailListContainer.innerHTML = `
            <div class="text-center py-5 text-muted small">
                <div class="spinner-border spinner-border-sm text-primary me-2" role="status"></div>
                Đang tải thư...
            </div>
        `;

        try {
            const emails = await window.WebmailAPI.getEmails(folder);
            state.emails = Array.isArray(emails) ? emails : [];
            renderEmailList();

            if (keepSelection && state.selectedEmailId != null) {
                const selected = state.emails.find((m) => m.id === state.selectedEmailId) || null;
                renderEmailDetail(selected);
            }
        } catch (err) {
            dom.emailListContainer.innerHTML = `
                <div class="text-center py-5 px-3 text-danger small">
                    <i class="bi bi-exclamation-triangle fs-3 d-block mb-2"></i>
                    ${escapeHtml(err.message || "Không thể tải danh sách thư.")}
                </div>
            `;
        }
    }

    async function selectEmail(emailId) {
        const email = state.emails.find((m) => m.id === emailId);
        if (!email) return;

        state.selectedEmailId = email.id;

        // Tự động đánh dấu đã đọc nếu đang chưa đọc
        if (!email.isRead) {
            email.isRead = true;
            renderEmailList();
            renderEmailDetail(email);
            try {
                await window.WebmailAPI.updateEmailStatus(email.id, "read");
            } catch (err) {
                console.warn("[API] Lỗi đánh dấu đã đọc:", err);
            }
        } else {
            renderEmailList();
            renderEmailDetail(email);
        }
    }

    async function toggleStar(emailId) {
        const email = state.emails.find((m) => m.id === emailId);
        if (!email) return;

        email.isStarred = !email.isStarred;
        renderEmailList();
        if (state.selectedEmailId === email.id) {
            renderEmailDetail(email);
        }

        try {
            await window.WebmailAPI.updateEmailStatus(email.id, "star");
        } catch (err) {
            // Rollback nếu lỗi
            email.isStarred = !email.isStarred;
            renderEmailList();
            if (state.selectedEmailId === email.id) {
                renderEmailDetail(email);
            }
            showActionToast("Không thể cập nhật trạng thái gắn sao.");
        }
    }

    async function deleteEmail(emailId) {
        const idx = state.emails.findIndex((m) => m.id === emailId);
        if (idx === -1) return;

        try {
            const res = await window.WebmailAPI.updateEmailStatus(emailId, "delete");
            if (res && res.status === "success") {
                state.emails.splice(idx, 1);
                if (state.selectedEmailId === emailId) {
                    state.selectedEmailId = null;
                    renderEmailDetail(null);
                }
                renderEmailList();
                showActionToast(
                    state.currentFolder === "trash"
                        ? "Đã xóa vĩnh viễn thư."
                        : "Đã chuyển thư vào Thùng rác."
                );
            }
        } catch (err) {
            showActionToast(err.message || "Xóa thư thất bại.");
        }
    }

    // =========================================================================
    // REAL-TIME PUSH NOTIFICATION (NEW_EMAIL)
    // =========================================================================
    function handleNewEmailNotification(payload) {
        if (!payload) return;

        const incoming = {
            id: payload.emailId || Date.now(),
            folder: "inbox",
            senderName: payload.senderName || "Người gửi mới",
            senderEmail: payload.senderEmail || "",
            subject: payload.subject || "(Không có tiêu đề)",
            body: payload.body || payload.preview || "",
            isRead: false,
            isStarred: false,
            sentAt: payload.timestamp || "Vừa xong"
        };

        // Đồng bộ vào dữ liệu Mock nếu đang bật Mock Mode
        if (window.WebmailAPI.USE_MOCK && typeof window.WebmailAPI._injectMockIncomingEmail === "function") {
            window.WebmailAPI._injectMockIncomingEmail(incoming);
        }

        // Chèn ngay lên đầu danh sách nếu đang mở Hộp thư đến
        if (state.currentFolder === "inbox") {
            const exists = state.emails.some((m) => m.id === incoming.id);
            if (!exists) {
                state.emails.unshift(incoming);
                renderEmailList();
            }
        } else {
            updateInboxUnreadBadge(state.inboxUnreadCount + 1);
        }

        // Bật Popup Toast góc màn hình
        state.lastToastEmailId = incoming.id;
        dom.toastSender.textContent = incoming.senderName + (incoming.senderEmail ? ` (${incoming.senderEmail})` : "");
        dom.toastSubject.textContent = incoming.subject;
        dom.toastPreview.textContent = payload.preview || incoming.body;
        dom.toastTime.textContent = formatShortTime(incoming.sentAt) || "Vừa xong";

        bootstrap.Toast.getOrCreateInstance(dom.notificationToastEl).show();
    }

    /**
     * Hàm kiểm thử độc lập Toast từ F12 Console (Giai đoạn 4)
     * Ví dụ: window.simulateNewEmail() hoặc truyền object JSON mẫu theo Mục 3.
     */
    global.simulateNewEmail = function (customPayload) {
        const now = new Date();
        const pad = (n) => String(n).padStart(2, "0");
        const ts = `${now.getFullYear()}-${pad(now.getMonth() + 1)}-${pad(now.getDate())} ${pad(now.getHours())}:${pad(now.getMinutes())}:${pad(now.getSeconds())}`;

        const sample = Object.assign({
            type: "NEW_EMAIL",
            emailId: Math.floor(500 + Math.random() * 500),
            senderName: "Trần Thị B",
            senderEmail: "user2@webmail.com",
            subject: "Thư kiểm thử Real-time WebSocket",
            preview: "Xin chào! Đây là thông báo đẩy tức thì không cần tải lại trang (F5).",
            timestamp: ts
        }, customPayload || {});

        handleNewEmailNotification(sample);
        return sample;
    };

    // =========================================================================
    // EVENT BINDINGS
    // =========================================================================
    function bindEvents() {
        // Folder switching
        dom.folderBtns.forEach((btn) => {
            btn.addEventListener("click", () => {
                const folder = btn.dataset.folder;
                if (folder && folder !== state.currentFolder) {
                    loadFolder(folder, false);
                }
            });
        });

        // Refresh button
        dom.refreshBtn.addEventListener("click", () => {
            loadFolder(state.currentFolder, true);
        });

        // Client search filter
        dom.searchInput.addEventListener("input", (e) => {
            state.searchQuery = e.target.value || "";
            renderEmailList();
        });

        // Email list delegation (select / star)
        dom.emailListContainer.addEventListener("click", (e) => {
            const starBtn = e.target.closest('[data-action="star"]');
            if (starBtn) {
                e.stopPropagation();
                toggleStar(Number(starBtn.dataset.emailId));
                return;
            }

            const item = e.target.closest(".email-item");
            if (item) {
                selectEmail(Number(item.dataset.emailId));
            }
        });

        // Detail pane actions
        dom.detailStarBtn.addEventListener("click", () => {
            if (state.selectedEmailId != null) {
                toggleStar(state.selectedEmailId);
            }
        });

        dom.detailDeleteBtn.addEventListener("click", () => {
            if (state.selectedEmailId != null) {
                deleteEmail(state.selectedEmailId);
            }
        });

        dom.detailReplyBtn.addEventListener("click", () => {
            const current = state.emails.find((m) => m.id === state.selectedEmailId);
            if (!current) return;
            setComposeAlert("", "");
            dom.recipientEmail.value = current.senderEmail || "";
            const subj = current.subject || "";
            dom.emailSubject.value = subj.toLowerCase().startsWith("re:") ? subj : `Re: ${subj}`;
            dom.emailBody.value = "";
            bootstrap.Modal.getOrCreateInstance(dom.composeModalEl).show();
            setTimeout(() => dom.emailBody.focus(), 200);
        });

        // Reset alert when opening compose modal
        dom.composeModalEl.addEventListener("show.bs.modal", () => {
            setComposeAlert("", "");
        });

        // Compose submit
        dom.composeForm.addEventListener("submit", async (e) => {
            e.preventDefault();
            setComposeAlert("", "");

            const recipientEmail = dom.recipientEmail.value.trim();
            const subject = dom.emailSubject.value.trim();
            const body = dom.emailBody.value.trim();

            if (!recipientEmail || !subject || !body) {
                setComposeAlert("Vui lòng nhập đầy đủ người nhận, tiêu đề và nội dung thư.", "warning");
                return;
            }

            dom.sendEmailBtn.disabled = true;
            dom.sendEmailBtn.innerHTML = '<span class="spinner-border spinner-border-sm me-1"></span>Đang gửi...';

            try {
                const res = await window.WebmailAPI.sendEmail(recipientEmail, subject, body);
                if (res && res.status === "success") {
                    bootstrap.Modal.getOrCreateInstance(dom.composeModalEl).hide();
                    dom.composeForm.reset();
                    showActionToast(res.message || "Đã gửi thư thành công!");
                    if (state.currentFolder === "sent") {
                        loadFolder("sent", false);
                    }
                } else {
                    setComposeAlert((res && res.message) || "Gửi thư thất bại.", "danger");
                }
            } catch (err) {
                setComposeAlert(err.message || "Không thể kết nối máy chủ để gửi thư.", "danger");
            } finally {
                dom.sendEmailBtn.disabled = false;
                dom.sendEmailBtn.innerHTML = '<i class="bi bi-send-fill me-1"></i>Gửi thư';
            }
        });

        // Click on Toast -> jump to inbox & open the new email
        dom.toastClickTarget.addEventListener("click", async () => {
            bootstrap.Toast.getOrCreateInstance(dom.notificationToastEl).hide();
            const targetId = state.lastToastEmailId;
            if (state.currentFolder !== "inbox") {
                await loadFolder("inbox", false);
            }
            if (targetId != null) {
                selectEmail(targetId);
            }
        });

        // Group Notification Modal (ADMIN)
        dom.groupModalEl.addEventListener("show.bs.modal", () => {
            loadGroupsForModal();
        });

        dom.groupForm.addEventListener("submit", async (e) => {
            e.preventDefault();
            setGroupAlert("", "");

            const groupId = dom.groupSelect.value;
            const subject = dom.groupSubject.value.trim();
            const body = dom.groupBody.value.trim();

            if (!groupId || !subject || !body) {
                setGroupAlert("Vui lòng chọn nhóm, nhập tiêu đề và nội dung.", "warning");
                return;
            }

            dom.sendGroupBtn.disabled = true;
            dom.sendGroupBtn.innerHTML = '<span class="spinner-border spinner-border-sm me-1"></span>Đang gửi...';

            try {
                const res = await window.WebmailAPI.sendGroupEmail(groupId, subject, body);
                if (res && res.status === "success") {
                    bootstrap.Modal.getOrCreateInstance(dom.groupModalEl).hide();
                    dom.groupForm.reset();
                    showActionToast(res.message || "Đã gửi thông báo nhóm thành công!");
                    if (state.currentFolder === "sent") {
                        loadFolder("sent", false);
                    }
                } else {
                    setGroupAlert((res && res.message) || "Gửi thông báo nhóm thất bại.", "danger");
                }
            } catch (err) {
                setGroupAlert(err.message || "Không thể gửi thông báo nhóm.", "danger");
            } finally {
                dom.sendGroupBtn.disabled = false;
                dom.sendGroupBtn.innerHTML = '<i class="bi bi-broadcast me-1"></i>Phát thông báo nhóm';
            }
        });

        // Logout
        dom.logoutBtn.addEventListener("click", async () => {
            if (wsClient) {
                wsClient.disconnect();
            }
            await window.WebmailAPI.logout();
            window.location.href = "login.html";
        });
    }

    function setGroupAlert(message, type) {
        if (!message) {
            dom.groupAlert.className = "alert d-none py-2 px-3 small";
            dom.groupAlert.textContent = "";
            return;
        }
        dom.groupAlert.className = `alert alert-${type || "danger"} py-2 px-3 small`;
        dom.groupAlert.textContent = message;
    }

    async function loadGroupsForModal() {
        setGroupAlert("", "");
        dom.groupSelect.innerHTML = '<option value="">Đang tải danh sách nhóm...</option>';
        try {
            const groups = await window.WebmailAPI.getGroups();
            if (!Array.isArray(groups) || groups.length === 0) {
                dom.groupSelect.innerHTML = '<option value="">Chưa có nhóm thông báo nào</option>';
                return;
            }
            dom.groupSelect.innerHTML = groups.map((g) => {
                const count = g.memberCount != null ? ` (${g.memberCount} thành viên)` : "";
                return `<option value="${g.id}">${escapeHtml(g.name)}${escapeHtml(count)}</option>`;
            }).join("");
        } catch (err) {
            dom.groupSelect.innerHTML = '<option value="">Lỗi tải danh sách nhóm</option>';
            setGroupAlert(err.message || "Không thể tải danh sách nhóm.", "danger");
        }
    }

    // =========================================================================
    // BOOTSTRAP APPLICATION
    // =========================================================================
    function init() {
        state.user = loadCurrentUser();
        if (!state.user) {
            window.location.href = "login.html";
            return;
        }

        renderUserHeader();
        bindEvents();
        loadFolder("inbox", false);

        // Khởi tạo WebSocket Client
        wsClient = new window.WebmailSocketClient({
            onNewEmail: handleNewEmailNotification,
            onStatusChange: updateWsStatusUI
        });
        global.webmailSocket = wsClient;

        if (window.WebmailAPI.USE_MOCK) {
            updateWsStatusUI("mock");
        } else {
            wsClient.connect();
        }
    }

    document.addEventListener("DOMContentLoaded", init);
})(window);
