/**
 * app.js — Điều khiển DOM, Chuỗi hội thoại (Thread), Trả lời nhanh,
 * Group Chat 2 chiều Real-time và Popup Toast cho PurrChat (WebmailRealtime)
 */
(function (global) {
    "use strict";

    const FOLDER_LABELS = {
        inbox: "Hộp thư đến",
        sent: "Đã gửi",
        trash: "Thùng rác"
    };

    const MAX_FILE_SIZE = 25 * 1024 * 1024;  // 25 MB / tệp
    const MAX_TOTAL_SIZE = 60 * 1024 * 1024; // 60 MB / thư
    const MAX_FILE_COUNT = 5;

    const state = {
        user: null,
        viewMode: "mail", // "mail" | "chat"
        currentFolder: "inbox",
        emails: [],
        selectedEmailId: null,
        currentThread: [],
        searchQuery: "",
        inboxUnreadCount: 0,
        lastToastEmailId: null,
        lastToastGroupId: null,

        composeAttachments: [],
        quickReplyAttachments: [],

        contacts: [],
        groups: [],
        activeGroupId: null,
        groupMessages: [],
        groupUnreadCounts: {},
        notifications: [],
        notifUnreadCount: 0,
        chatPendingFile: null,
        lastTypingSentAt: 0,
        typingClearTimer: null
    };

    // DOM Elements
    const dom = {
        mailWorkspace: document.getElementById("mailWorkspace"),
        mailListPane: document.getElementById("mailListPane"),
        mailDetailPane: document.getElementById("mailDetailPane"),
        groupChatPane: document.getElementById("groupChatPane"),

        searchInput: document.getElementById("searchInput"),
        wsStatusBadge: document.getElementById("wsStatusBadge"),
        wsStatusText: document.getElementById("wsStatusText"),
        notifBellBtn: document.getElementById("notifBellBtn"),
        notifBellBadge: document.getElementById("notifBellBadge"),
        notifListContainer: document.getElementById("notifListContainer"),
        markAllNotifReadBtn: document.getElementById("markAllNotifReadBtn"),
        currentUserAvatar: document.getElementById("currentUserAvatar"),
        currentUserName: document.getElementById("currentUserName"),
        currentUserRoleBadge: document.getElementById("currentUserRoleBadge"),
        currentUserEmail: document.getElementById("currentUserEmail"),
        logoutBtn: document.getElementById("logoutBtn"),
        groupBroadcastBtn: document.getElementById("groupBroadcastBtn"),
        modeIndicator: document.getElementById("modeIndicator"),

        folderBtns: document.querySelectorAll(".folder-btn[data-folder]"),
        inboxUnreadBadge: document.getElementById("inboxUnreadBadge"),
        groupsTotalUnreadBadge: document.getElementById("groupsTotalUnreadBadge"),
        sidebarGroupList: document.getElementById("sidebarGroupList"),
        folderTitle: document.getElementById("folderTitle"),
        folderCount: document.getElementById("folderCount"),
        refreshBtn: document.getElementById("refreshBtn"),
        emailListContainer: document.getElementById("emailListContainer"),

        detailEmptyState: document.getElementById("detailEmptyState"),
        detailContent: document.getElementById("detailContent"),
        detailScrollArea: document.getElementById("detailScrollArea"),
        detailSubject: document.getElementById("detailSubject"),
        detailThreadList: document.getElementById("detailThreadList"),
        detailThreadBadge: document.getElementById("detailThreadBadge"),
        detailReadStatus: document.getElementById("detailReadStatus"),
        detailReplyBtn: document.getElementById("detailReplyBtn"),
        detailStarBtn: document.getElementById("detailStarBtn"),
        detailDeleteBtn: document.getElementById("detailDeleteBtn"),

        quickReplyForm: document.getElementById("quickReplyForm"),
        quickReplyTarget: document.getElementById("quickReplyTarget"),
        quickReplyInput: document.getElementById("quickReplyInput"),
        quickReplyAttachBtn: document.getElementById("quickReplyAttachBtn"),
        quickReplyFileInput: document.getElementById("quickReplyFileInput"),
        quickReplyAttachments: document.getElementById("quickReplyAttachments"),
        quickReplySendBtn: document.getElementById("quickReplySendBtn"),

        // Group Chat 2-way
        chatGroupName: document.getElementById("chatGroupName"),
        chatGroupDesc: document.getElementById("chatGroupDesc"),
        chatOwnerBadge: document.getElementById("chatOwnerBadge"),
        chatGroupMemberBadge: document.getElementById("chatGroupMemberBadge"),
        leaveGroupBtn: document.getElementById("leaveGroupBtn"),
        deleteGroupBtn: document.getElementById("deleteGroupBtn"),
        chatMessagesContainer: document.getElementById("chatMessagesContainer"),
        chatTypingIndicator: document.getElementById("chatTypingIndicator"),
        chatForm: document.getElementById("chatForm"),
        chatInput: document.getElementById("chatInput"),
        chatFileBtn: document.getElementById("chatFileBtn"),
        chatFileInput: document.getElementById("chatFileInput"),
        chatAttachmentPreview: document.getElementById("chatAttachmentPreview"),
        chatSendBtn: document.getElementById("chatSendBtn"),

        // Compose Modal
        composeModalEl: document.getElementById("composeModal"),
        composeForm: document.getElementById("composeForm"),
        composeAlert: document.getElementById("composeAlert"),
        recipientEmail: document.getElementById("recipientEmail"),
        recipientSuggestions: document.getElementById("recipientSuggestions"),
        emailSubject: document.getElementById("emailSubject"),
        emailBody: document.getElementById("emailBody"),
        sendEmailBtn: document.getElementById("sendEmailBtn"),
        attachFileBtn: document.getElementById("attachFileBtn"),
        attachImageBtn: document.getElementById("attachImageBtn"),
        attachFileInput: document.getElementById("attachFileInput"),
        attachImageInput: document.getElementById("attachImageInput"),
        attachmentSizeSummary: document.getElementById("attachmentSizeSummary"),
        composeAttachmentPreview: document.getElementById("composeAttachmentPreview"),

        // Lightbox
        imagePreviewModalEl: document.getElementById("imagePreviewModal"),
        imagePreviewTitle: document.getElementById("imagePreviewTitle"),
        imagePreviewImg: document.getElementById("imagePreviewImg"),
        imagePreviewDownloadBtn: document.getElementById("imagePreviewDownloadBtn"),

        // Admin Official Group Modal
        groupModalEl: document.getElementById("groupModal"),
        tabSendGroup: document.getElementById("tab-send-group"),
        groupForm: document.getElementById("groupForm"),
        groupAlert: document.getElementById("groupAlert"),
        groupSelect: document.getElementById("groupSelect"),
        groupSubject: document.getElementById("groupSubject"),
        groupBody: document.getElementById("groupBody"),
        sendGroupBtn: document.getElementById("sendGroupBtn"),
        createGroupForm: document.getElementById("createGroupForm"),
        createGroupAlert: document.getElementById("createGroupAlert"),
        newGroupName: document.getElementById("newGroupName"),
        newGroupDesc: document.getElementById("newGroupDesc"),
        memberCheckboxList: document.getElementById("memberCheckboxList"),
        selectAllMembersBtn: document.getElementById("selectAllMembersBtn"),
        createGroupBtn: document.getElementById("createGroupBtn"),

        // User Create Group Chat Modal
        createGroupModalEl: document.getElementById("createGroupModal"),
        userCreateGroupForm: document.getElementById("userCreateGroupForm"),
        userCreateGroupAlert: document.getElementById("userCreateGroupAlert"),
        userNewGroupName: document.getElementById("userNewGroupName"),
        userNewGroupDesc: document.getElementById("userNewGroupDesc"),
        userMemberCheckboxList: document.getElementById("userMemberCheckboxList"),
        userSelectAllMembersBtn: document.getElementById("userSelectAllMembersBtn"),
        userCreateGroupBtn: document.getElementById("userCreateGroupBtn"),

        // Toasts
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
        const match = str.match(/^(\d{4})-(\d{2})-(\d{2})[ T](\d{2}):(\d{2})/);
        if (!match) return str;
        const [, year, month, day, hour, minute] = match;
        const now = new Date();
        const isToday =
            now.getFullYear() === Number(year) &&
            now.getMonth() + 1 === Number(month) &&
            now.getDate() === Number(day);
        return isToday ? `${hour}:${minute}` : `${day}/${month} ${hour}:${minute}`;
    }

    function formatFileSize(bytes) {
        if (!bytes || bytes < 1024) return `${bytes || 0} B`;
        if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KB`;
        return `${(bytes / (1024 * 1024)).toFixed(2)} MB`;
    }

    function showActionToast(message) {
        dom.actionToastMessage.textContent = message;
        bootstrap.Toast.getOrCreateInstance(dom.actionToastEl).show();
    }

    function setAlert(el, message, type) {
        if (!el) return;
        if (!message) {
            el.className = "alert d-none py-2 px-3 small";
            el.textContent = "";
            return;
        }
        el.className = `alert alert-${type || "danger"} py-2 px-3 small`;
        el.textContent = message;
    }

    function openImageLightbox(src, name, downloadUrl) {
        dom.imagePreviewTitle.textContent = name || "Xem ảnh";
        dom.imagePreviewImg.src = src;
        dom.imagePreviewDownloadBtn.href = downloadUrl || src;
        dom.imagePreviewDownloadBtn.setAttribute("download", name || "image");
        bootstrap.Modal.getOrCreateInstance(dom.imagePreviewModalEl).show();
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

    function formatUnreadBadge(count) {
        const n = Number(count) || 0;
        if (n <= 0) return "";
        return n > 5 ? "5+" : String(n);
    }

    function updateInboxUnreadBadge(count) {
        state.inboxUnreadCount = Math.max(0, count);
        if (state.inboxUnreadCount > 0) {
            dom.inboxUnreadBadge.textContent = formatUnreadBadge(state.inboxUnreadCount);
            dom.inboxUnreadBadge.classList.remove("d-none");
        } else {
            dom.inboxUnreadBadge.textContent = "0";
            dom.inboxUnreadBadge.classList.add("d-none");
        }
    }

    // =========================================================================
    // NOTIFICATION CENTER (BELL HISTORY)
    // =========================================================================
    async function loadNotifications() {
        try {
            const data = await window.WebmailAPI.getNotifications();
            state.notifUnreadCount = (data && data.unreadCount) || 0;
            state.notifications = (data && Array.isArray(data.items)) ? data.items : [];
            renderNotificationCenter();
        } catch (e) {
            // ignore silently
        }
    }

    function renderNotificationCenter() {
        if (state.notifUnreadCount > 0) {
            dom.notifBellBadge.textContent = formatUnreadBadge(state.notifUnreadCount);
            dom.notifBellBadge.classList.remove("d-none");
        } else {
            dom.notifBellBadge.textContent = "0";
            dom.notifBellBadge.classList.add("d-none");
        }

        if (state.notifications.length === 0) {
            dom.notifListContainer.innerHTML = '<div class="text-center py-4 text-muted x-small">Chưa có thông báo nào</div>';
            return;
        }

        dom.notifListContainer.innerHTML = state.notifications.map((n) => {
            const icon = n.type === "NEW_EMAIL"
                ? "bi-envelope-fill"
                : (n.type === "GROUP_MESSAGE" ? "bi-chat-dots-fill" : "bi-people-fill");
            return `
                <div class="notif-item ${n.isRead ? "" : "unread"}" data-notif-id="${n.id}" data-notif-type="${escapeHtml(n.type)}" data-notif-ref="${n.refId != null ? n.refId : ""}">
                    <span class="notif-item-icon"><i class="bi ${icon}"></i></span>
                    <div class="flex-grow-1 min-w-0">
                        <div class="small ${n.isRead ? "fw-medium" : "fw-bold"} text-dark text-truncate">${escapeHtml(n.title)}</div>
                        <div class="x-small text-muted text-truncate">${escapeHtml(n.message)}</div>
                        <div class="x-small text-muted mt-1">${escapeHtml(formatShortTime(n.createdAt))}</div>
                    </div>
                    ${n.isRead ? "" : '<span class="unread-dot mt-2"></span>'}
                </div>
            `;
        }).join("");
    }

    // =========================================================================
    // VIEW SWITCHING (MAIL vs GROUP CHAT)
    // =========================================================================
    function switchToMailMode() {
        state.viewMode = "mail";
        state.activeGroupId = null;
        dom.mailWorkspace.classList.remove("chat-mode");
        dom.mailListPane.classList.remove("d-none");
        dom.mailDetailPane.classList.remove("d-none");
        dom.groupChatPane.classList.add("d-none");
        renderSidebarGroups();
    }

    function switchToChatMode(groupId) {
        state.viewMode = "chat";
        state.activeGroupId = Number(groupId);
        state.groupUnreadCounts[state.activeGroupId] = 0;

        dom.folderBtns.forEach((btn) => btn.classList.remove("active"));
        dom.mailWorkspace.classList.add("chat-mode");
        dom.mailListPane.classList.add("d-none");
        dom.mailDetailPane.classList.add("d-none");
        dom.groupChatPane.classList.remove("d-none");
        dom.chatTypingIndicator.textContent = "";

        renderSidebarGroups();
        loadGroupChat(state.activeGroupId);
    }

    // =========================================================================
    // ATTACHMENTS HELPERS (COMPOSE + QUICK REPLY + PASTE CTRL+V)
    // =========================================================================
    function extractPastedImages(clipboardEvent) {
        const items = clipboardEvent.clipboardData && clipboardEvent.clipboardData.items;
        if (!items) return [];
        const files = [];
        for (const item of items) {
            if (item.kind === "file" && item.type && item.type.startsWith("image/")) {
                const blob = item.getAsFile();
                if (blob) {
                    const ext = (item.type.split("/")[1] || "png").replace("jpeg", "jpg");
                    const named = new File([blob], `pasted_${Date.now()}.${ext}`, { type: item.type });
                    files.push(named);
                }
            }
        }
        return files;
    }

    function clearComposeAttachments() {
        state.composeAttachments.forEach((item) => {
            if (item.previewUrl) URL.revokeObjectURL(item.previewUrl);
        });
        state.composeAttachments = [];
        dom.attachFileInput.value = "";
        dom.attachImageInput.value = "";
        renderComposeAttachments();
    }

    function addFilesToTarget(fileList, targetArray, isImageMode, onError) {
        const files = Array.from(fileList || []);
        if (files.length === 0) return;
        let currentTotal = targetArray.reduce((sum, item) => sum + item.file.size, 0);

        for (const file of files) {
            if (targetArray.length >= MAX_FILE_COUNT) {
                onError(`Chỉ được đính kèm tối đa ${MAX_FILE_COUNT} tệp/ảnh mỗi thư.`, "warning");
                break;
            }
            if (file.size <= 0) {
                onError(`Tệp "${file.name}" rỗng.`, "warning");
                continue;
            }
            if (file.size > MAX_FILE_SIZE) {
                onError(`Tệp "${file.name}" (${formatFileSize(file.size)}) vượt quá giới hạn 25 MB.`, "danger");
                continue;
            }
            if (currentTotal + file.size > MAX_TOTAL_SIZE) {
                onError("Tổng dung lượng đính kèm vượt quá giới hạn 60 MB.", "danger");
                break;
            }
            const detectedImage = Boolean(file.type && file.type.startsWith("image/"));
            if (isImageMode && !detectedImage) {
                onError(`"${file.name}" không phải định dạng ảnh hợp lệ.`, "warning");
                continue;
            }
            currentTotal += file.size;
            targetArray.push({
                uid: `${Date.now()}_${Math.random().toString(36).slice(2, 7)}`,
                file,
                isImage: isImageMode || detectedImage,
                previewUrl: (isImageMode || detectedImage) ? URL.createObjectURL(file) : null
            });
        }
    }

    function renderComposeAttachments() {
        const items = state.composeAttachments;
        const totalSize = items.reduce((sum, item) => sum + item.file.size, 0);
        if (items.length === 0) {
            dom.composeAttachmentPreview.classList.add("d-none");
            dom.composeAttachmentPreview.innerHTML = "";
            dom.attachmentSizeSummary.textContent = "Tối đa 25 MB/tệp · Tổng 60 MB · Tối đa 5 mục";
            return;
        }
        dom.attachmentSizeSummary.textContent = `Đã chọn ${items.length}/${MAX_FILE_COUNT} mục · ${formatFileSize(totalSize)} / 60 MB`;
        dom.composeAttachmentPreview.classList.remove("d-none");
        dom.composeAttachmentPreview.innerHTML = items.map((item) => {
            if (item.isImage && item.previewUrl) {
                return `
                    <div class="att-thumb-card" title="${escapeHtml(item.file.name)}">
                        <img src="${item.previewUrl}" alt="${escapeHtml(item.file.name)}">
                        <button type="button" class="att-remove-btn" data-remove-att="${item.uid}" title="Gỡ ảnh">&times;</button>
                        <div class="att-thumb-caption">${escapeHtml(item.file.name)}</div>
                    </div>
                `;
            }
            return `
                <div class="att-chip" title="${escapeHtml(item.file.name)}">
                    <i class="bi bi-file-earmark-text text-primary"></i>
                    <span class="att-chip-name">${escapeHtml(item.file.name)}</span>
                    <span class="text-muted x-small flex-shrink-0">(${formatFileSize(item.file.size)})</span>
                    <button type="button" class="att-remove-btn" data-remove-att="${item.uid}" title="Gỡ tệp">&times;</button>
                </div>
            `;
        }).join("");
    }

    function clearQuickReplyAttachments() {
        state.quickReplyAttachments.forEach((item) => {
            if (item.previewUrl) URL.revokeObjectURL(item.previewUrl);
        });
        state.quickReplyAttachments = [];
        dom.quickReplyFileInput.value = "";
        renderQuickReplyAttachments();
    }

    function renderQuickReplyAttachments() {
        const items = state.quickReplyAttachments;
        if (items.length === 0) {
            dom.quickReplyAttachments.classList.add("d-none");
            dom.quickReplyAttachments.innerHTML = "";
            return;
        }
        dom.quickReplyAttachments.classList.remove("d-none");
        dom.quickReplyAttachments.innerHTML = items.map((item) => `
            <span class="att-chip py-1">
                <i class="bi ${item.isImage ? "bi-image" : "bi-paperclip"} text-primary"></i>
                <span class="att-chip-name">${escapeHtml(item.file.name)}</span>
                <button type="button" class="att-remove-btn" data-remove-qr="${item.uid}">&times;</button>
            </span>
        `).join("");
    }

    // =========================================================================
    // CONTACTS AUTOCOMPLETE (WITH ONLINE STATUS)
    // =========================================================================
    async function loadContacts() {
        try {
            const list = await window.WebmailAPI.getContacts();
            state.contacts = Array.isArray(list) ? list : [];
        } catch (e) {
            state.contacts = [];
        }
    }

    function renderRecipientSuggestions() {
        const raw = dom.recipientEmail.value || "";
        const segments = raw.split(",");
        const currentTerm = segments[segments.length - 1].trim().toLowerCase();
        const existing = new Set(segments.slice(0, -1).map((s) => s.trim().toLowerCase()).filter(Boolean));

        const matches = state.contacts.filter((c) => {
            if (!c.email || existing.has(c.email.toLowerCase())) return false;
            if (!currentTerm) return c.id !== state.user.id;
            return c.email.toLowerCase().includes(currentTerm) || (c.fullName || "").toLowerCase().includes(currentTerm);
        }).slice(0, 6);

        if (matches.length === 0) {
            dom.recipientSuggestions.classList.add("d-none");
            dom.recipientSuggestions.innerHTML = "";
            return;
        }

        dom.recipientSuggestions.innerHTML = matches.map((c) => `
            <div class="contact-suggestion-item" data-pick-email="${escapeHtml(c.email)}">
                <div class="min-w-0">
                    <span class="${c.online ? "online-dot" : "offline-dot"} me-2" title="${c.online ? "Đang online" : "Ngoại tuyến"}"></span>
                    <span class="fw-medium">${escapeHtml(c.fullName)}</span>
                    <span class="text-muted ms-1">&lt;${escapeHtml(c.email)}&gt;</span>
                </div>
                <span class="x-small ${c.online ? "text-success" : "text-muted"}">${c.online ? "Online" : "Offline"}</span>
            </div>
        `).join("");
        dom.recipientSuggestions.classList.remove("d-none");
    }

    // =========================================================================
    // EMAIL LIST, THREAD & INLINE QUICK REPLY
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

        dom.emailListContainer.innerHTML = list.map((email) => {
            const isUnread = !email.isRead;
            const isActive = email.id === state.selectedEmailId;
            const hasAttachments = Array.isArray(email.attachments) && email.attachments.length > 0;
            const previewText = (email.body || "").replace(/\s+/g, " ").trim();
            const classes = ["email-item", isUnread ? "unread" : "", isActive ? "active" : ""].filter(Boolean).join(" ");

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
                            <span class="email-time">
                                ${hasAttachments ? '<i class="bi bi-paperclip me-1 text-primary" title="Có tệp đính kèm"></i>' : ""}
                                ${escapeHtml(formatShortTime(email.sentAt))}
                            </span>
                        </div>
                        <div class="email-subject">${escapeHtml(email.subject || "(Không có tiêu đề)")}</div>
                        <div class="email-preview">${escapeHtml(previewText)}</div>
                    </div>
                </div>
            `;
        }).join("");
    }

    function buildAttachmentsHtml(attachments) {
        const list = Array.isArray(attachments) ? attachments : [];
        if (list.length === 0) return "";
        const images = list.filter((a) => a.isImage);
        const files = list.filter((a) => !a.isImage);

        let html = `<div class="mt-3 pt-2 border-top"><div class="x-small fw-semibold text-secondary mb-2"><i class="bi bi-paperclip me-1"></i>Đính kèm (${list.length})</div>`;
        if (images.length > 0) {
            html += `<div class="detail-image-grid mb-2">` + images.map((img) => {
                const viewUrl = img.previewUrl || window.WebmailAPI.getAttachmentUrl(img.id, false);
                const dlUrl = img.previewUrl || window.WebmailAPI.getAttachmentUrl(img.id, true);
                return `
                    <div class="detail-image-card">
                        <img src="${viewUrl}" alt="${escapeHtml(img.fileName)}" data-preview-src="${viewUrl}" data-preview-name="${escapeHtml(img.fileName)}" data-preview-dl="${dlUrl}">
                        <div class="detail-image-footer">
                            <span class="text-truncate" title="${escapeHtml(img.fileName)}">${escapeHtml(img.fileName)}</span>
                            <a href="${dlUrl}" class="text-primary flex-shrink-0" title="Tải ảnh" download="${escapeHtml(img.fileName)}"><i class="bi bi-download"></i></a>
                        </div>
                    </div>
                `;
            }).join("") + `</div>`;
        }
        if (files.length > 0) {
            html += `<div class="detail-file-list">` + files.map((file) => {
                const dlUrl = file.previewUrl || window.WebmailAPI.getAttachmentUrl(file.id, true);
                return `
                    <div class="detail-file-card">
                        <i class="bi bi-file-earmark-arrow-down fs-5 text-primary flex-shrink-0"></i>
                        <div class="flex-grow-1 min-w-0">
                            <div class="small fw-semibold text-truncate" title="${escapeHtml(file.fileName)}">${escapeHtml(file.fileName)}</div>
                            <div class="x-small text-muted">${formatFileSize(file.fileSize)}</div>
                        </div>
                        <a href="${dlUrl}" class="btn btn-sm btn-outline-primary flex-shrink-0" download="${escapeHtml(file.fileName)}">Tải</a>
                    </div>
                `;
            }).join("") + `</div>`;
        }
        html += `</div>`;
        return html;
    }

    function renderEmailDetail(email, threadList) {
        if (!email) {
            dom.detailContent.classList.add("d-none");
            dom.detailEmptyState.classList.remove("d-none");
            state.currentThread = [];
            return;
        }

        const items = (Array.isArray(threadList) && threadList.length > 0) ? threadList : [email];
        state.currentThread = items;

        dom.detailEmptyState.classList.add("d-none");
        dom.detailContent.classList.remove("d-none");
        dom.detailSubject.textContent = email.subject || "(Không có tiêu đề)";
        dom.detailReadStatus.textContent = email.isRead ? "Đã đọc" : "Chưa đọc";

        if (items.length > 1) {
            dom.detailThreadBadge.textContent = `${items.length} tin trong hội thoại`;
            dom.detailThreadBadge.classList.remove("d-none");
        } else {
            dom.detailThreadBadge.classList.add("d-none");
        }

        if (email.isStarred) {
            dom.detailStarBtn.className = "btn btn-sm btn-warning text-dark";
            dom.detailStarBtn.innerHTML = '<i class="bi bi-star-fill me-1"></i><span>Đã gắn sao</span>';
        } else {
            dom.detailStarBtn.className = "btn btn-sm btn-outline-warning";
            dom.detailStarBtn.innerHTML = '<i class="bi bi-star me-1"></i><span>Gắn sao</span>';
        }

        dom.detailThreadList.innerHTML = items.map((msg, idx) => {
            const isLatest = idx === items.length - 1;
            const isMe = msg.senderId === state.user.id;
            const cardClasses = [
                "thread-card",
                isMe ? "thread-mine" : "",
                isLatest ? "thread-latest" : ""
            ].filter(Boolean).join(" ");
            return `
                <div class="${cardClasses}">
                    <div class="thread-card-header">
                        <div class="avatar-circle avatar-sm">${escapeHtml(getInitials(msg.senderName || msg.senderEmail))}</div>
                        <div class="flex-grow-1 min-w-0">
                            <div class="d-flex align-items-center justify-content-between gap-2 flex-wrap">
                                <div class="min-w-0">
                                    <span class="fw-semibold small">${escapeHtml(msg.senderName || "Không rõ")}</span>
                                    ${isMe ? '<span class="badge text-bg-primary ms-1 x-small">Bạn</span>' : ""}
                                    <span class="x-small text-muted ms-1">${msg.senderEmail ? `&lt;${escapeHtml(msg.senderEmail)}&gt;` : ""}</span>
                                </div>
                                <div class="d-flex align-items-center gap-2 flex-shrink-0">
                                    ${items.length > 1 ? `<span class="thread-index-pill">#${idx + 1}</span>` : ""}
                                    <time class="x-small text-muted">${escapeHtml(msg.sentAt || "")}</time>
                                </div>
                            </div>
                        </div>
                    </div>
                    <div class="thread-card-body">
                        <div class="detail-body">${escapeHtml(msg.body || "")}</div>
                        ${buildAttachmentsHtml(msg.attachments)}
                    </div>
                </div>
            `;
        }).join("");

        // Cập nhật dòng tiêu đề "Trả lời nhanh tới: ..."
        const latestMsg = items[items.length - 1];
        let targetName = latestMsg.senderName || latestMsg.senderEmail || "";
        let targetEmail = latestMsg.senderEmail || "";
        if (latestMsg.senderId === state.user.id) {
            const other = [...items].reverse().find((m) => m.senderId !== state.user.id);
            if (other) {
                targetName = other.senderName || other.senderEmail;
                targetEmail = other.senderEmail || "";
            } else if (email.senderEmail) {
                targetName = email.senderName || email.senderEmail;
                targetEmail = email.senderEmail;
            }
        }
        dom.quickReplyTarget.innerHTML = `<i class="bi bi-reply-fill text-primary me-1"></i>Trả lời nhanh tới: <span class="text-dark">${escapeHtml(targetName)}</span> ${targetEmail ? `<span class="text-muted fw-normal">&lt;${escapeHtml(targetEmail)}&gt;</span>` : ""}`;

        dom.detailScrollArea.scrollTop = dom.detailScrollArea.scrollHeight;
    }

    async function loadFolder(folder, keepSelection) {
        switchToMailMode();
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
                if (selected) {
                    const thread = await window.WebmailAPI.getThread(selected.id);
                    renderEmailDetail(selected, thread);
                } else {
                    renderEmailDetail(null);
                }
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
        clearQuickReplyAttachments();
        dom.quickReplyInput.value = "";

        if (!email.isRead) {
            email.isRead = true;
            renderEmailList();
            window.WebmailAPI.updateEmailStatus(email.id, "read").catch(() => {});
        } else {
            renderEmailList();
        }

        renderEmailDetail(email, [email]);
        try {
            const thread = await window.WebmailAPI.getThread(email.id);
            if (state.selectedEmailId === email.id) {
                renderEmailDetail(email, thread);
            }
        } catch (err) {
            console.warn("[Thread] Lỗi tải chuỗi hội thoại:", err);
        }
    }

    async function toggleStar(emailId) {
        const email = state.emails.find((m) => m.id === emailId);
        if (!email) return;
        email.isStarred = !email.isStarred;
        renderEmailList();
        if (state.selectedEmailId === email.id) {
            renderEmailDetail(email, state.currentThread);
        }
        try {
            await window.WebmailAPI.updateEmailStatus(email.id, "star");
        } catch (err) {
            email.isStarred = !email.isStarred;
            renderEmailList();
            if (state.selectedEmailId === email.id) {
                renderEmailDetail(email, state.currentThread);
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
                showActionToast(state.currentFolder === "trash" ? "Đã xóa vĩnh viễn thư." : "Đã chuyển thư vào Thùng rác.");
            }
        } catch (err) {
            showActionToast(err.message || "Xóa thư thất bại.");
        }
    }

    // =========================================================================
    // GROUP CHAT 2-WAY (SIDEBAR + CHAT ROOM + REAL-TIME)
    // =========================================================================
    async function loadSidebarGroups() {
        try {
            const groups = await window.WebmailAPI.getGroups();
            state.groups = Array.isArray(groups) ? groups : [];
            // Đồng bộ số tin nhắn chưa đọc bền vững từ server
            state.groups.forEach((g) => {
                if (state.viewMode === "chat" && state.activeGroupId === g.id) {
                    state.groupUnreadCounts[g.id] = 0;
                } else {
                    state.groupUnreadCounts[g.id] = Number(g.unreadCount) || 0;
                }
            });
            renderSidebarGroups();
        } catch (e) {
            dom.sidebarGroupList.innerHTML = '<div class="x-small text-muted px-2">Không tải được nhóm</div>';
        }
    }

    function renderSidebarGroups() {
        const totalGroupUnread = state.groups.reduce((sum, g) => sum + (Number(state.groupUnreadCounts[g.id]) || 0), 0);
        if (totalGroupUnread > 0) {
            dom.groupsTotalUnreadBadge.textContent = formatUnreadBadge(totalGroupUnread);
            dom.groupsTotalUnreadBadge.classList.remove("d-none");
        } else {
            dom.groupsTotalUnreadBadge.textContent = "0";
            dom.groupsTotalUnreadBadge.classList.add("d-none");
        }

        if (state.groups.length === 0) {
            dom.sidebarGroupList.innerHTML = '<div class="x-small text-muted px-2">Chưa có nhóm nào</div>';
            return;
        }
        dom.sidebarGroupList.innerHTML = state.groups.map((g) => {
            const isActive = state.viewMode === "chat" && state.activeGroupId === g.id;
            const unread = Number(state.groupUnreadCounts[g.id]) || 0;
            return `
                <button type="button" class="folder-btn ${isActive ? "active" : ""} ${unread > 0 ? "has-unread" : ""}" data-group-id="${g.id}">
                    <span class="d-flex align-items-center gap-2 min-w-0">
                        <i class="bi bi-hash"></i>
                        <span class="text-truncate">${escapeHtml(g.name)}</span>
                    </span>
                    ${unread > 0
                        ? `<span class="badge rounded-pill text-bg-danger">${formatUnreadBadge(unread)}</span>`
                        : `<span class="x-small text-muted">${g.memberCount || 0}</span>`}
                </button>
            `;
        }).join("");
    }

    function formatDateDividerLabel(timestamp) {
        if (!timestamp) return "Hôm nay";
        const match = String(timestamp).match(/^(\d{4})-(\d{2})-(\d{2})/);
        if (!match) return "Hôm nay";
        const [, year, month, day] = match;
        const now = new Date();
        if (now.getFullYear() === Number(year) && now.getMonth() + 1 === Number(month) && now.getDate() === Number(day)) {
            return "Hôm nay";
        }
        return `${day}/${month}/${year}`;
    }

    async function loadGroupChat(groupId) {
        const group = state.groups.find((g) => g.id === groupId);
        dom.chatGroupName.textContent = group ? group.name : `Nhóm #${groupId}`;
        dom.chatGroupDesc.textContent = (group && group.description) || "Phòng chat nhóm 2 chiều thời gian thực";
        dom.chatGroupMemberBadge.textContent = `${(group && group.memberCount) || 0} thành viên`;

        const isGeneral = group && String(group.name || "").toLowerCase() === "general";
        const isOwner = group && group.createdBy === state.user.id;
        const isAdmin = String(state.user.role || "").toUpperCase() === "ADMIN";

        dom.chatOwnerBadge.classList.toggle("d-none", !isOwner);
        dom.deleteGroupBtn.classList.toggle("d-none", isGeneral || (!isOwner && !isAdmin));
        dom.leaveGroupBtn.classList.toggle("d-none", isGeneral || isOwner);

        dom.chatMessagesContainer.innerHTML = `
            <div class="text-center py-5 text-muted small">
                <div class="spinner-border spinner-border-sm text-primary me-2"></div>Đang tải tin nhắn...
            </div>
        `;
        try {
            const msgs = await window.WebmailAPI.getGroupMessages(groupId);
            state.groupMessages = Array.isArray(msgs) ? msgs : [];
            renderGroupMessages();
        } catch (err) {
            dom.chatMessagesContainer.innerHTML = `<div class="text-center py-5 text-danger small">${escapeHtml(err.message || "Không thể tải tin nhắn nhóm.")}</div>`;
        }
    }

    function buildChatMessageHtml(m, isGrouped) {
        const isMine = m.senderId === state.user.id;
        let attHtml = "";
        if (m.attachmentName) {
            const viewUrl = window.WebmailAPI.getGroupAttachmentUrl(m.id, false);
            const dlUrl = window.WebmailAPI.getGroupAttachmentUrl(m.id, true);
            if (m.isImage) {
                attHtml = `<img src="${viewUrl}" alt="${escapeHtml(m.attachmentName)}" class="chat-bubble-img" data-preview-src="${viewUrl}" data-preview-name="${escapeHtml(m.attachmentName)}" data-preview-dl="${dlUrl}">`;
            } else {
                attHtml = `
                    <div class="mt-2 p-2 rounded ${isMine ? "bg-white bg-opacity-25" : "bg-light border"} d-flex align-items-center gap-2">
                        <i class="bi bi-file-earmark-arrow-down"></i>
                        <a href="${dlUrl}" class="small text-truncate ${isMine ? "text-white" : "text-primary"} text-decoration-none fw-medium" download="${escapeHtml(m.attachmentName)}">${escapeHtml(m.attachmentName)}</a>
                    </div>
                `;
            }
        }
        const textPart = m.content ? `<div class="chat-bubble-text">${escapeHtml(m.content)}</div>` : "";
        return `
            <div class="chat-row ${isMine ? "mine" : "theirs"} ${isGrouped ? "chat-grouped" : ""}" data-msg-id="${m.id}">
                ${isGrouped
                    ? '<div class="chat-avatar-spacer"></div>'
                    : `<div class="avatar-circle avatar-sm">${escapeHtml(getInitials(m.senderName || m.senderEmail))}</div>`}
                <div class="min-w-0">
                    ${isGrouped ? "" : `<div class="chat-bubble-meta">${isMine ? "Bạn" : escapeHtml(m.senderName || m.senderEmail)} · ${escapeHtml(formatShortTime(m.sentAt))}</div>`}
                    <div class="chat-bubble">${textPart}${attHtml}</div>
                </div>
            </div>
        `;
    }

    function renderGroupMessages() {
        if (state.groupMessages.length === 0) {
            dom.chatMessagesContainer.innerHTML = `
                <div class="chat-stream-inner">
                    <div class="text-center py-5 text-muted small">
                        <i class="bi bi-chat-dots fs-2 d-block mb-2 opacity-50"></i>
                        Chưa có tin nhắn nào. Hãy bắt đầu cuộc trò chuyện!
                    </div>
                </div>
            `;
            return;
        }
        let html = '<div class="chat-stream-inner">';
        let lastDateLabel = null;
        let lastSenderId = null;

        state.groupMessages.forEach((m) => {
            const dateLabel = formatDateDividerLabel(m.sentAt);
            const isNewDate = dateLabel !== lastDateLabel;
            if (isNewDate) {
                html += `<div class="chat-date-divider">${escapeHtml(dateLabel)}</div>`;
                lastDateLabel = dateLabel;
                lastSenderId = null;
            }
            const isGrouped = !isNewDate && m.senderId === lastSenderId;
            html += buildChatMessageHtml(m, isGrouped);
            lastSenderId = m.senderId;
        });

        html += "</div>";
        dom.chatMessagesContainer.innerHTML = html;
        dom.chatMessagesContainer.scrollTop = dom.chatMessagesContainer.scrollHeight;
    }

    function setChatPendingFile(file) {
        if (!file) {
            state.chatPendingFile = null;
            dom.chatFileInput.value = "";
            dom.chatAttachmentPreview.classList.add("d-none");
            dom.chatAttachmentPreview.innerHTML = "";
            return;
        }
        if (file.size > MAX_FILE_SIZE) {
            showActionToast(`Tệp "${file.name}" vượt quá giới hạn 25 MB.`);
            return;
        }
        state.chatPendingFile = file;
        dom.chatAttachmentPreview.classList.remove("d-none");
        dom.chatAttachmentPreview.innerHTML = `
            <span class="att-chip py-1">
                <i class="bi ${file.type && file.type.startsWith("image/") ? "bi-image" : "bi-paperclip"} text-primary"></i>
                <span class="att-chip-name">${escapeHtml(file.name)}</span>
                <span class="x-small text-muted">(${formatFileSize(file.size)})</span>
                <button type="button" class="att-remove-btn" id="clearChatFileBtn">&times;</button>
            </span>
        `;
    }

    // =========================================================================
    // REAL-TIME WEBSOCKET HANDLERS (NEW_EMAIL, GROUP_MESSAGE, GROUP_TYPING)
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

        if (window.WebmailAPI.USE_MOCK && typeof window.WebmailAPI._injectMockIncomingEmail === "function") {
            window.WebmailAPI._injectMockIncomingEmail(incoming);
        }

        if (state.viewMode === "mail" && state.currentFolder === "inbox") {
            if (!window.WebmailAPI.USE_MOCK) {
                loadFolder("inbox", true);
            } else if (!state.emails.some((m) => m.id === incoming.id)) {
                state.emails.unshift(incoming);
                renderEmailList();
            }
        } else {
            updateInboxUnreadBadge(state.inboxUnreadCount + 1);
        }

        state.lastToastEmailId = incoming.id;
        state.lastToastGroupId = null;
        dom.toastSender.textContent = incoming.senderName + (incoming.senderEmail ? ` (${incoming.senderEmail})` : "");
        dom.toastSubject.textContent = incoming.subject;
        dom.toastPreview.textContent = payload.preview || incoming.body;
        dom.toastTime.textContent = formatShortTime(incoming.sentAt) || "Vừa xong";
        bootstrap.Toast.getOrCreateInstance(dom.notificationToastEl).show();
        loadNotifications();
    }

    function handleGroupMessageEvent(payload) {
        if (!payload || !payload.message) return;
        const msg = payload.message;
        const gid = Number(payload.groupId || msg.groupId);
        const isCurrentRoom = state.viewMode === "chat" && state.activeGroupId === gid;

        // Nếu nhóm mới chưa có trong sidebar, nạp lại danh sách nhóm
        if (!state.groups.some((g) => g.id === gid)) {
            loadSidebarGroups();
        }

        if (isCurrentRoom) {
            if (!state.groupMessages.some((m) => m.id === msg.id)) {
                state.groupMessages.push(msg);
                renderGroupMessages();
            }
            dom.chatTypingIndicator.textContent = "";
        } else if (msg.senderId !== state.user.id) {
            state.groupUnreadCounts[gid] = (state.groupUnreadCounts[gid] || 0) + 1;
            renderSidebarGroups();
        }

        // Luôn bật Popup Toast khi nhận tin nhắn nhóm từ người khác (kể cả đang mở phòng chat)
        if (msg.senderId !== state.user.id) {
            const group = state.groups.find((g) => g.id === gid);
            const gName = payload.groupName || (group ? group.name : "Nhóm " + gid);
            state.lastToastEmailId = null;
            state.lastToastGroupId = gid;
            dom.toastSender.textContent = `#${gName} · ${msg.senderName || "Thành viên"}`;
            dom.toastSubject.textContent = "Tin nhắn nhóm mới";
            dom.toastPreview.textContent = msg.content || (msg.attachmentName ? `[Đính kèm: ${msg.attachmentName}]` : "");
            dom.toastTime.textContent = formatShortTime(msg.sentAt) || "Vừa xong";
            bootstrap.Toast.getOrCreateInstance(dom.notificationToastEl).show();
            loadNotifications();
        }
    }

    function handleGroupCreatedEvent(payload) {
        if (!payload || payload.groupId == null) return;
        loadSidebarGroups();
        loadNotifications();
        const gid = Number(payload.groupId);
        state.lastToastEmailId = null;
        state.lastToastGroupId = gid;
        dom.toastSender.textContent = payload.createdByName || "Nhóm trưởng";
        dom.toastSubject.textContent = `Nhóm mới: #${payload.groupName || gid}`;
        dom.toastPreview.textContent = "Bạn vừa được thêm vào phòng chat nhóm mới. Bấm để mở ngay!";
        dom.toastTime.textContent = "Vừa xong";
        bootstrap.Toast.getOrCreateInstance(dom.notificationToastEl).show();
    }

    function handleGroupTypingEvent(payload) {
        if (!payload || state.viewMode !== "chat" || Number(payload.groupId) !== state.activeGroupId) {
            return;
        }
        if (payload.userId === state.user.id) return;
        dom.chatTypingIndicator.textContent = `${payload.fullName || "Ai đó"} đang nhập...`;
        if (state.typingClearTimer) clearTimeout(state.typingClearTimer);
        state.typingClearTimer = setTimeout(() => {
            dom.chatTypingIndicator.textContent = "";
        }, 3000);
    }

    function handleGroupDeletedEvent(payload) {
        if (!payload || payload.groupId == null) return;
        const gid = Number(payload.groupId);
        state.groups = state.groups.filter((g) => g.id !== gid);
        delete state.groupUnreadCounts[gid];
        renderSidebarGroups();

        if (state.viewMode === "chat" && state.activeGroupId === gid) {
            showActionToast(`Nhóm "${payload.groupName || "#" + gid}" đã bị giải tán.`);
            loadFolder("inbox", false);
        }
    }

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
    // GROUP MODALS (ADMIN + USER CREATE GROUP)
    // =========================================================================
    function renderUserCheckboxesHtml(containerEl, users, preservedUncheckedIds) {
        if (!Array.isArray(users) || users.length === 0) {
            containerEl.innerHTML = '<div class="text-muted small">Chưa có người dùng nào.</div>';
            return;
        }
        const uncheckedSet = preservedUncheckedIds || new Set();
        containerEl.innerHTML = users.map((u) => {
            const isSelf = u.id === state.user.id;
            const checkedAttr = (isSelf || !uncheckedSet.has(u.id)) ? "checked" : "";
            const roleBadge = String(u.role || "").toUpperCase() === "ADMIN" ? '<span class="badge text-bg-danger ms-1">ADMIN</span>' : "";
            return `
                <div class="form-check py-1">
                    <input class="form-check-input group-member-checkbox" type="checkbox" value="${u.id}" id="chk_${containerEl.id}_${u.id}" ${checkedAttr} ${isSelf ? "disabled" : ""}>
                    <label class="form-check-label small" for="chk_${containerEl.id}_${u.id}">
                        <span class="${u.online ? "online-dot" : "offline-dot"} me-1"></span>
                        <span class="fw-medium">${escapeHtml(u.fullName)}</span>
                        <span class="text-muted">(${escapeHtml(u.email)})</span>
                        ${isSelf ? '<span class="badge text-bg-light border text-secondary ms-1">Bạn</span>' : ""}
                        ${roleBadge}
                    </label>
                </div>
            `;
        }).join("");
    }

    async function populateUserCheckboxes(containerEl, alertEl) {
        setAlert(alertEl, "", "");
        const hasCache = Array.isArray(state.contacts) && state.contacts.length > 0;
        if (hasCache) {
            // Hiển thị tức thì từ danh bạ đã tải sẵn (0ms), rồi cập nhật ngầm
            renderUserCheckboxesHtml(containerEl, state.contacts);
        } else {
            containerEl.innerHTML = '<div class="text-muted small"><span class="spinner-border spinner-border-sm me-1"></span>Đang tải danh bạ...</div>';
        }

        try {
            const users = await window.WebmailAPI.getContacts();
            state.contacts = Array.isArray(users) ? users : [];
            const uncheckedIds = new Set();
            containerEl.querySelectorAll(".group-member-checkbox:not(:checked)").forEach((cb) => {
                uncheckedIds.add(Number(cb.value));
            });
            renderUserCheckboxesHtml(containerEl, state.contacts, hasCache ? uncheckedIds : null);
        } catch (err) {
            if (!hasCache) {
                containerEl.innerHTML = '<div class="text-danger small">Không thể tải danh sách thành viên.</div>';
                setAlert(alertEl, err.message || "Không thể tải danh sách thành viên.", "danger");
            }
        }
    }

    async function loadGroupsForAdminModal(preselectGroupId) {
        setAlert(dom.groupAlert, "", "");
        const hasCache = Array.isArray(state.groups) && state.groups.length > 0;
        if (hasCache) {
            dom.groupSelect.innerHTML = state.groups.map((g) => `<option value="${g.id}">${escapeHtml(g.name)} (${g.memberCount || 0} thành viên)</option>`).join("");
            if (preselectGroupId != null) dom.groupSelect.value = String(preselectGroupId);
        } else {
            dom.groupSelect.innerHTML = '<option value="">Đang tải danh sách nhóm...</option>';
        }
        try {
            const groups = await window.WebmailAPI.getGroups();
            state.groups = Array.isArray(groups) ? groups : [];
            renderSidebarGroups();
            if (state.groups.length === 0) {
                dom.groupSelect.innerHTML = '<option value="">Chưa có nhóm nào</option>';
                return;
            }
            const currentVal = preselectGroupId != null ? String(preselectGroupId) : dom.groupSelect.value;
            dom.groupSelect.innerHTML = state.groups.map((g) => `<option value="${g.id}">${escapeHtml(g.name)} (${g.memberCount || 0} thành viên)</option>`).join("");
            if (currentVal) {
                dom.groupSelect.value = currentVal;
            }
        } catch (err) {
            if (!hasCache) {
                dom.groupSelect.innerHTML = '<option value="">Lỗi tải danh sách nhóm</option>';
                setAlert(dom.groupAlert, err.message || "Không thể tải danh sách nhóm.", "danger");
            }
        }
    }

    // =========================================================================
    // EVENT BINDINGS
    // =========================================================================
    function bindEvents() {
        // Mail folders
        dom.folderBtns.forEach((btn) => {
            btn.addEventListener("click", () => {
                const folder = btn.dataset.folder;
                if (folder) {
                    loadFolder(folder, false);
                }
            });
        });

        // Sidebar Group Chats click
        dom.sidebarGroupList.addEventListener("click", (e) => {
            const btn = e.target.closest("[data-group-id]");
            if (btn) {
                switchToChatMode(Number(btn.dataset.groupId));
            }
        });

        // Refresh & Search
        dom.refreshBtn.addEventListener("click", () => loadFolder(state.currentFolder, true));
        dom.searchInput.addEventListener("input", (e) => {
            state.searchQuery = e.target.value || "";
            renderEmailList();
        });

        // Email list click
        dom.emailListContainer.addEventListener("click", (e) => {
            const starBtn = e.target.closest('[data-action="star"]');
            if (starBtn) {
                e.stopPropagation();
                toggleStar(Number(starBtn.dataset.emailId));
                return;
            }
            const item = e.target.closest(".email-item");
            if (item) selectEmail(Number(item.dataset.emailId));
        });

        // Detail toolbar actions
        dom.detailStarBtn.addEventListener("click", () => {
            if (state.selectedEmailId != null) toggleStar(state.selectedEmailId);
        });
        dom.detailDeleteBtn.addEventListener("click", () => {
            if (state.selectedEmailId != null) deleteEmail(state.selectedEmailId);
        });
        dom.detailReplyBtn.addEventListener("click", () => {
            dom.quickReplyInput.focus();
            dom.quickReplyInput.scrollIntoView({ behavior: "smooth", block: "nearest" });
        });

        // Lightbox delegation (Thread images + Chat images)
        document.addEventListener("click", (e) => {
            const img = e.target.closest("img[data-preview-src]");
            if (!img) return;
            openImageLightbox(img.dataset.previewSrc, img.dataset.previewName, img.dataset.previewDl);
        });

        // Inline Quick Reply
        dom.quickReplyAttachBtn.addEventListener("click", () => dom.quickReplyFileInput.click());
        dom.quickReplyFileInput.addEventListener("change", (e) => {
            addFilesToTarget(e.target.files, state.quickReplyAttachments, false, (msg) => showActionToast(msg));
            renderQuickReplyAttachments();
            dom.quickReplyFileInput.value = "";
        });
        dom.quickReplyAttachments.addEventListener("click", (e) => {
            const btn = e.target.closest("[data-remove-qr]");
            if (!btn) return;
            const idx = state.quickReplyAttachments.findIndex((x) => x.uid === btn.dataset.removeQr);
            if (idx !== -1) {
                const [rem] = state.quickReplyAttachments.splice(idx, 1);
                if (rem && rem.previewUrl) URL.revokeObjectURL(rem.previewUrl);
                renderQuickReplyAttachments();
            }
        });
        dom.quickReplyInput.addEventListener("paste", (e) => {
            const imgs = extractPastedImages(e);
            if (imgs.length > 0) {
                addFilesToTarget(imgs, state.quickReplyAttachments, true, (msg) => showActionToast(msg));
                renderQuickReplyAttachments();
                showActionToast("Đã dán ảnh vào trả lời nhanh!");
            }
        });
        dom.quickReplyInput.addEventListener("keydown", (e) => {
            if (e.key === "Enter" && (e.ctrlKey || e.metaKey)) {
                e.preventDefault();
                dom.quickReplyForm.requestSubmit();
            }
        });
        dom.quickReplyForm.addEventListener("submit", async (e) => {
            e.preventDefault();
            const body = dom.quickReplyInput.value.trim();
            if (!body && state.quickReplyAttachments.length === 0) return;

            const latest = state.currentThread[state.currentThread.length - 1]
                || state.emails.find((m) => m.id === state.selectedEmailId);
            if (!latest) return;

            // Xác định người nhận trả lời (ưu tiên người gửi khác mình trong chuỗi)
            let replyTo = latest.senderEmail;
            if (latest.senderId === state.user.id) {
                const other = [...state.currentThread].reverse().find((m) => m.senderId !== state.user.id);
                if (other) replyTo = other.senderEmail;
                else {
                    const selected = state.emails.find((m) => m.id === state.selectedEmailId);
                    if (selected && selected.senderEmail) replyTo = selected.senderEmail;
                }
            }
            const rawSubj = latest.subject || "";
            const subject = rawSubj.toLowerCase().startsWith("re:") ? rawSubj : `Re: ${rawSubj}`;

            dom.quickReplySendBtn.disabled = true;
            try {
                const res = await window.WebmailAPI.sendEmail(
                    replyTo,
                    subject,
                    body || "(Đính kèm tệp)",
                    state.quickReplyAttachments,
                    latest.id
                );
                if (res && res.status === "success") {
                    dom.quickReplyInput.value = "";
                    clearQuickReplyAttachments();
                    showActionToast("Đã gửi trả lời!");
                    const updatedThread = await window.WebmailAPI.getThread(latest.id);
                    const selected = state.emails.find((m) => m.id === state.selectedEmailId) || latest;
                    renderEmailDetail(selected, updatedThread);
                }
            } catch (err) {
                showActionToast(err.message || "Không thể gửi trả lời.");
            } finally {
                dom.quickReplySendBtn.disabled = false;
            }
        });

        // Compose Modal (Autocomplete + Ctrl+V + Multi-To + Attachments)
        dom.composeModalEl.addEventListener("show.bs.modal", () => {
            setAlert(dom.composeAlert, "", "");
            loadContacts();
        });
        dom.recipientEmail.addEventListener("focus", renderRecipientSuggestions);
        dom.recipientEmail.addEventListener("input", renderRecipientSuggestions);
        dom.recipientSuggestions.addEventListener("mousedown", (e) => {
            const item = e.target.closest("[data-pick-email]");
            if (!item) return;
            e.preventDefault();
            const picked = item.dataset.pickEmail;
            const parts = dom.recipientEmail.value.split(",").map((s) => s.trim());
            parts[parts.length - 1] = picked;
            dom.recipientEmail.value = parts.filter(Boolean).join(", ") + ", ";
            dom.recipientSuggestions.classList.add("d-none");
            dom.recipientEmail.focus();
        });
        dom.recipientEmail.addEventListener("blur", () => {
            setTimeout(() => dom.recipientSuggestions.classList.add("d-none"), 150);
        });
        dom.emailBody.addEventListener("paste", (e) => {
            const imgs = extractPastedImages(e);
            if (imgs.length > 0) {
                addFilesToTarget(imgs, state.composeAttachments, true, (msg, type) => setAlert(dom.composeAlert, msg, type));
                renderComposeAttachments();
                showActionToast("Đã dán ảnh vào thư!");
            }
        });

        dom.attachFileBtn.addEventListener("click", () => dom.attachFileInput.click());
        dom.attachImageBtn.addEventListener("click", () => dom.attachImageInput.click());
        dom.attachFileInput.addEventListener("change", (e) => {
            setAlert(dom.composeAlert, "", "");
            addFilesToTarget(e.target.files, state.composeAttachments, false, (msg, type) => setAlert(dom.composeAlert, msg, type));
            renderComposeAttachments();
            dom.attachFileInput.value = "";
        });
        dom.attachImageInput.addEventListener("change", (e) => {
            setAlert(dom.composeAlert, "", "");
            addFilesToTarget(e.target.files, state.composeAttachments, true, (msg, type) => setAlert(dom.composeAlert, msg, type));
            renderComposeAttachments();
            dom.attachImageInput.value = "";
        });
        dom.composeAttachmentPreview.addEventListener("click", (e) => {
            const removeBtn = e.target.closest("[data-remove-att]");
            if (!removeBtn) return;
            const idx = state.composeAttachments.findIndex((item) => item.uid === removeBtn.dataset.removeAtt);
            if (idx !== -1) {
                const [removed] = state.composeAttachments.splice(idx, 1);
                if (removed && removed.previewUrl) URL.revokeObjectURL(removed.previewUrl);
                renderComposeAttachments();
            }
        });

        dom.composeForm.addEventListener("submit", async (e) => {
            e.preventDefault();
            setAlert(dom.composeAlert, "", "");

            const recipientEmail = dom.recipientEmail.value.replace(/,\s*$/, "").trim();
            const subject = dom.emailSubject.value.trim();
            const body = dom.emailBody.value.trim();
            if (!recipientEmail || !subject || !body) {
                setAlert(dom.composeAlert, "Vui lòng nhập đầy đủ người nhận, tiêu đề và nội dung thư.", "warning");
                return;
            }

            dom.sendEmailBtn.disabled = true;
            dom.sendEmailBtn.innerHTML = '<span class="spinner-border spinner-border-sm me-1"></span>Đang gửi...';
            try {
                const res = await window.WebmailAPI.sendEmail(recipientEmail, subject, body, state.composeAttachments, null);
                if (res && res.status === "success") {
                    bootstrap.Modal.getOrCreateInstance(dom.composeModalEl).hide();
                    dom.composeForm.reset();
                    clearComposeAttachments();
                    showActionToast(res.message || "Đã gửi thư thành công!");
                    if (state.viewMode === "mail" && state.currentFolder === "sent") {
                        loadFolder("sent", false);
                    }
                } else {
                    setAlert(dom.composeAlert, (res && res.message) || "Gửi thư thất bại.", "danger");
                }
            } catch (err) {
                setAlert(dom.composeAlert, err.message || "Không thể kết nối máy chủ để gửi thư.", "danger");
            } finally {
                dom.sendEmailBtn.disabled = false;
                dom.sendEmailBtn.innerHTML = '<i class="bi bi-send-fill me-1"></i>Gửi thư';
            }
        });

        // Delete Group (Owner / ADMIN) & Leave Group (Member)
        dom.deleteGroupBtn.addEventListener("click", async () => {
            if (state.activeGroupId == null) return;
            const group = state.groups.find((g) => g.id === state.activeGroupId);
            const name = group ? group.name : `#${state.activeGroupId}`;
            if (!window.confirm(`Bạn chắc chắn muốn xóa vĩnh viễn nhóm "${name}" và toàn bộ tin nhắn trong nhóm?`)) {
                return;
            }
            dom.deleteGroupBtn.disabled = true;
            try {
                const res = await window.WebmailAPI.deleteGroup(state.activeGroupId);
                if (res && res.status === "success") {
                    showActionToast(res.message || "Đã xóa nhóm chat.");
                    const deletedId = state.activeGroupId;
                    state.groups = state.groups.filter((g) => g.id !== deletedId);
                    renderSidebarGroups();
                    loadFolder("inbox", false);
                }
            } catch (err) {
                showActionToast(err.message || "Không thể xóa nhóm.");
            } finally {
                dom.deleteGroupBtn.disabled = false;
            }
        });

        dom.leaveGroupBtn.addEventListener("click", async () => {
            if (state.activeGroupId == null) return;
            const group = state.groups.find((g) => g.id === state.activeGroupId);
            const name = group ? group.name : `#${state.activeGroupId}`;
            if (!window.confirm(`Bạn có chắc muốn rời khỏi nhóm "${name}"?`)) {
                return;
            }
            dom.leaveGroupBtn.disabled = true;
            try {
                const res = await window.WebmailAPI.leaveGroup(state.activeGroupId);
                if (res && res.status === "success") {
                    showActionToast(res.message || "Đã rời khỏi nhóm chat.");
                    const leftId = state.activeGroupId;
                    state.groups = state.groups.filter((g) => g.id !== leftId);
                    renderSidebarGroups();
                    loadFolder("inbox", false);
                }
            } catch (err) {
                showActionToast(err.message || "Không thể rời nhóm.");
            } finally {
                dom.leaveGroupBtn.disabled = false;
            }
        });

        // Group Chat Form
        dom.chatFileBtn.addEventListener("click", () => dom.chatFileInput.click());
        dom.chatFileInput.addEventListener("change", (e) => {
            if (e.target.files && e.target.files[0]) {
                setChatPendingFile(e.target.files[0]);
            }
        });
        dom.chatAttachmentPreview.addEventListener("click", (e) => {
            if (e.target.closest("#clearChatFileBtn")) setChatPendingFile(null);
        });
        dom.chatInput.addEventListener("paste", (e) => {
            const imgs = extractPastedImages(e);
            if (imgs.length > 0) {
                setChatPendingFile(imgs[0]);
            }
        });
        dom.chatInput.addEventListener("input", () => {
            const now = Date.now();
            if (wsClient && state.activeGroupId != null && now - state.lastTypingSentAt > 2000) {
                state.lastTypingSentAt = now;
                wsClient.sendTyping(state.activeGroupId);
            }
        });
        dom.chatForm.addEventListener("submit", async (e) => {
            e.preventDefault();
            if (state.activeGroupId == null) return;
            const content = dom.chatInput.value.trim();
            if (!content && !state.chatPendingFile) return;

            dom.chatSendBtn.disabled = true;
            try {
                const res = await window.WebmailAPI.sendGroupChatMessage(state.activeGroupId, content, state.chatPendingFile);
                if (res && res.status === "success") {
                    dom.chatInput.value = "";
                    setChatPendingFile(null);
                    if (res.message && !state.groupMessages.some((m) => m.id === res.message.id)) {
                        state.groupMessages.push(res.message);
                        renderGroupMessages();
                    }
                }
            } catch (err) {
                showActionToast(err.message || "Gửi tin nhắn nhóm thất bại.");
            } finally {
                dom.chatSendBtn.disabled = false;
                dom.chatInput.focus();
            }
        });

        // User Create Group Modal (All Users)
        dom.createGroupModalEl.addEventListener("show.bs.modal", () => {
            populateUserCheckboxes(dom.userMemberCheckboxList, dom.userCreateGroupAlert);
        });
        dom.userSelectAllMembersBtn.addEventListener("click", () => {
            const cbs = Array.from(dom.userMemberCheckboxList.querySelectorAll(".group-member-checkbox:not(:disabled)"));
            const allChecked = cbs.every((cb) => cb.checked);
            cbs.forEach((cb) => { cb.checked = !allChecked; });
            dom.userSelectAllMembersBtn.textContent = allChecked ? "Chọn tất cả" : "Bỏ chọn tất cả";
        });
        dom.userCreateGroupForm.addEventListener("submit", async (e) => {
            e.preventDefault();
            setAlert(dom.userCreateGroupAlert, "", "");
            const name = dom.userNewGroupName.value.trim();
            const desc = dom.userNewGroupDesc.value.trim();
            const memberIds = Array.from(dom.userMemberCheckboxList.querySelectorAll(".group-member-checkbox:checked"))
                .map((cb) => Number(cb.value));

            if (!name) {
                setAlert(dom.userCreateGroupAlert, "Vui lòng nhập tên nhóm chat.", "warning");
                return;
            }

            dom.userCreateGroupBtn.disabled = true;
            try {
                const res = await window.WebmailAPI.createGroup(name, desc, memberIds);
                if (res && res.status === "success") {
                    bootstrap.Modal.getOrCreateInstance(dom.createGroupModalEl).hide();
                    dom.userCreateGroupForm.reset();
                    showActionToast(res.message || "Đã tạo nhóm chat mới!");
                    await loadSidebarGroups();
                    if (res.groupId) switchToChatMode(res.groupId);
                } else {
                    setAlert(dom.userCreateGroupAlert, (res && res.message) || "Tạo nhóm thất bại.", "danger");
                }
            } catch (err) {
                setAlert(dom.userCreateGroupAlert, err.message || "Không thể tạo nhóm.", "danger");
            } finally {
                dom.userCreateGroupBtn.disabled = false;
            }
        });

        // Admin Official Announcement Modal
        dom.groupModalEl.addEventListener("show.bs.modal", () => {
            loadGroupsForAdminModal();
            populateUserCheckboxes(dom.memberCheckboxList, dom.createGroupAlert);
        });
        dom.selectAllMembersBtn.addEventListener("click", () => {
            const cbs = Array.from(dom.memberCheckboxList.querySelectorAll(".group-member-checkbox:not(:disabled)"));
            const allChecked = cbs.every((cb) => cb.checked);
            cbs.forEach((cb) => { cb.checked = !allChecked; });
            dom.selectAllMembersBtn.textContent = allChecked ? "Chọn tất cả" : "Bỏ chọn tất cả";
        });
        dom.createGroupForm.addEventListener("submit", async (e) => {
            e.preventDefault();
            setAlert(dom.createGroupAlert, "", "");
            const name = dom.newGroupName.value.trim();
            const desc = dom.newGroupDesc.value.trim();
            const memberIds = Array.from(dom.memberCheckboxList.querySelectorAll(".group-member-checkbox:checked"))
                .map((cb) => Number(cb.value));

            if (!name) {
                setAlert(dom.createGroupAlert, "Vui lòng nhập tên nhóm.", "warning");
                return;
            }

            dom.createGroupBtn.disabled = true;
            try {
                const res = await window.WebmailAPI.createGroup(name, desc, memberIds);
                if (res && res.status === "success") {
                    dom.createGroupForm.reset();
                    showActionToast(res.message || "Đã tạo nhóm mới!");
                    await loadGroupsForAdminModal(res.groupId);
                    bootstrap.Tab.getOrCreateInstance(dom.tabSendGroup).show();
                } else {
                    setAlert(dom.createGroupAlert, (res && res.message) || "Tạo nhóm thất bại.", "danger");
                }
            } catch (err) {
                setAlert(dom.createGroupAlert, err.message || "Không thể tạo nhóm.", "danger");
            } finally {
                dom.createGroupBtn.disabled = false;
            }
        });
        dom.groupForm.addEventListener("submit", async (e) => {
            e.preventDefault();
            setAlert(dom.groupAlert, "", "");
            const groupId = dom.groupSelect.value;
            const subject = dom.groupSubject.value.trim();
            const body = dom.groupBody.value.trim();
            if (!groupId || !subject || !body) {
                setAlert(dom.groupAlert, "Vui lòng chọn nhóm, nhập tiêu đề và nội dung.", "warning");
                return;
            }

            dom.sendGroupBtn.disabled = true;
            try {
                const res = await window.WebmailAPI.sendGroupEmail(groupId, subject, body);
                if (res && res.status === "success") {
                    bootstrap.Modal.getOrCreateInstance(dom.groupModalEl).hide();
                    dom.groupForm.reset();
                    showActionToast(res.message || "Đã gửi thông báo nhóm thành công!");
                    if (state.viewMode === "mail" && state.currentFolder === "sent") {
                        loadFolder("sent", false);
                    }
                } else {
                    setAlert(dom.groupAlert, (res && res.message) || "Gửi thông báo nhóm thất bại.", "danger");
                }
            } catch (err) {
                setAlert(dom.groupAlert, err.message || "Không thể gửi thông báo nhóm.", "danger");
            } finally {
                dom.sendGroupBtn.disabled = false;
            }
        });

        // Notification Bell Center Events
        dom.notifBellBtn.addEventListener("click", () => {
            loadNotifications();
        });
        dom.markAllNotifReadBtn.addEventListener("click", async () => {
            await window.WebmailAPI.markNotificationsRead("read_all", null);
            state.notifUnreadCount = 0;
            state.notifications.forEach((n) => { n.isRead = true; });
            renderNotificationCenter();
        });
        dom.notifListContainer.addEventListener("click", async (e) => {
            const item = e.target.closest(".notif-item");
            if (!item) return;
            const notifId = Number(item.dataset.notifId);
            const type = item.dataset.notifType;
            const refId = item.dataset.notifRef ? Number(item.dataset.notifRef) : null;

            const found = state.notifications.find((n) => n.id === notifId);
            if (found && !found.isRead) {
                found.isRead = true;
                state.notifUnreadCount = Math.max(0, state.notifUnreadCount - 1);
                renderNotificationCenter();
                window.WebmailAPI.markNotificationsRead("read", notifId).catch(() => {});
            }

            bootstrap.Dropdown.getOrCreateInstance(dom.notifBellBtn).hide();
            if (type === "NEW_EMAIL") {
                await loadFolder("inbox", false);
                if (refId != null) selectEmail(refId);
            } else if ((type === "GROUP_MESSAGE" || type === "GROUP_CREATED") && refId != null) {
                switchToChatMode(refId);
            }
        });

        // Toast click -> jump to Inbox email OR Group Chat room
        dom.toastClickTarget.addEventListener("click", async () => {
            bootstrap.Toast.getOrCreateInstance(dom.notificationToastEl).hide();
            if (state.lastToastGroupId != null) {
                switchToChatMode(state.lastToastGroupId);
                return;
            }
            const targetId = state.lastToastEmailId;
            if (state.viewMode !== "mail" || state.currentFolder !== "inbox") {
                await loadFolder("inbox", false);
            }
            if (targetId != null) {
                selectEmail(targetId);
            }
        });

        // Logout
        dom.logoutBtn.addEventListener("click", async () => {
            if (wsClient) wsClient.disconnect();
            await window.WebmailAPI.logout();
            window.location.href = "login.html";
        });
    }

    // =========================================================================
    // BOOTSTRAP APPLICATION
    // =========================================================================
    function init() {
        try {
            const raw = sessionStorage.getItem("webmail_user");
            state.user = raw ? JSON.parse(raw) : null;
        } catch (e) {
            state.user = null;
        }

        if (!state.user) {
            window.location.href = "login.html";
            return;
        }

        const name = state.user.fullName || state.user.email || "Người dùng";
        dom.currentUserName.textContent = name;
        dom.currentUserEmail.textContent = state.user.email || "";
        dom.currentUserAvatar.textContent = getInitials(name);

        const isAdmin = String(state.user.role || "").toUpperCase() === "ADMIN";
        dom.currentUserRoleBadge.classList.toggle("d-none", !isAdmin);
        dom.groupBroadcastBtn.classList.toggle("d-none", !isAdmin);

        dom.modeIndicator.innerHTML = window.WebmailAPI.USE_MOCK
            ? '<i class="bi bi-cpu text-primary"></i><span>Chế độ: Mock Data</span>'
            : '<i class="bi bi-hdd-network text-success"></i><span>Chế độ: Live API</span>';

        bindEvents();
        loadFolder("inbox", false);
        loadSidebarGroups();
        loadContacts();
        loadNotifications();

        wsClient = new window.WebmailSocketClient({
            onNewEmail: handleNewEmailNotification,
            onGroupMessage: handleGroupMessageEvent,
            onGroupTyping: handleGroupTypingEvent,
            onGroupCreated: handleGroupCreatedEvent,
            onGroupDeleted: handleGroupDeletedEvent,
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
