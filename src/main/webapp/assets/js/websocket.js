/**
 * websocket.js — Quản lý kết nối WebSocket Real-time (/ws)
 * Tính năng:
 *  - Tự động dựng URL ws://localhost:8080/WebmailRealtime/ws (hoặc wss:// theo host hiện tại)
 *  - Auto-Reconnect với độ trễ tăng dần (3s -> 30s)
 *  - Ping/Pong Heartbeat mỗi 30 giây để giữ kết nối sống
 */
(function (global) {
    "use strict";

    const PING_INTERVAL_MS = 30000;
    const BASE_RECONNECT_DELAY_MS = 3000;
    const MAX_RECONNECT_DELAY_MS = 30000;

    function resolveWebSocketUrl() {
        if (window.location.protocol === "file:") {
            return "ws://localhost:8080/WebmailRealtime/ws";
        }
        const protocol = window.location.protocol === "https:" ? "wss:" : "ws:";
        const pathParts = window.location.pathname.split("/").filter(Boolean);
        const contextPath = (pathParts.length > 0 && pathParts[0].toLowerCase() === "webmailrealtime")
            ? "/" + pathParts[0]
            : "";
        return `${protocol}//${window.location.host}${contextPath}/ws`;
    }

    class WebmailSocketClient {
        constructor(options) {
            const opts = options || {};
            this.url = opts.url || resolveWebSocketUrl();
            this.onNewEmail = typeof opts.onNewEmail === "function" ? opts.onNewEmail : function () {};
            this.onGroupMessage = typeof opts.onGroupMessage === "function" ? opts.onGroupMessage : function () {};
            this.onGroupTyping = typeof opts.onGroupTyping === "function" ? opts.onGroupTyping : function () {};
            this.onGroupCreated = typeof opts.onGroupCreated === "function" ? opts.onGroupCreated : function () {};
            this.onGroupDeleted = typeof opts.onGroupDeleted === "function" ? opts.onGroupDeleted : function () {};
            this.onStatusChange = typeof opts.onStatusChange === "function" ? opts.onStatusChange : function () {};

            this.socket = null;
            this.pingTimer = null;
            this.reconnectTimer = null;
            this.reconnectAttempts = 0;
            this.manualClose = false;
        }

        connect() {
            this.manualClose = false;
            this._clearReconnectTimer();

            if (this.socket && (this.socket.readyState === WebSocket.OPEN || this.socket.readyState === WebSocket.CONNECTING)) {
                return;
            }

            this.onStatusChange("reconnecting");

            try {
                this.socket = new WebSocket(this.url);
            } catch (err) {
                console.warn("[WebSocket] Không thể khởi tạo kết nối:", err);
                this._scheduleReconnect();
                return;
            }

            this.socket.addEventListener("open", () => {
                this.reconnectAttempts = 0;
                this.onStatusChange("connected");
                this._startPing();
                console.info("[WebSocket] Đã kết nối:", this.url);
            });

            this.socket.addEventListener("message", (event) => {
                this._handleMessage(event.data);
            });

            this.socket.addEventListener("error", (err) => {
                console.warn("[WebSocket] Lỗi kết nối:", err);
            });

            this.socket.addEventListener("close", () => {
                this._stopPing();
                if (this.manualClose) {
                    this.onStatusChange("disconnected");
                    return;
                }
                this.onStatusChange("reconnecting");
                this._scheduleReconnect();
            });
        }

        disconnect() {
            this.manualClose = true;
            this._stopPing();
            this._clearReconnectTimer();
            if (this.socket) {
                try {
                    this.socket.close();
                } catch (e) {
                    // ignore
                }
                this.socket = null;
            }
            this.onStatusChange("disconnected");
        }

        sendTyping(groupId) {
            if (this.socket && this.socket.readyState === WebSocket.OPEN && groupId != null) {
                try {
                    this.socket.send(JSON.stringify({ type: "TYPING", groupId: Number(groupId) }));
                } catch (err) {
                    // ignore
                }
            }
        }

        _handleMessage(rawData) {
            if (!rawData) return;
            if (rawData === "PONG" || rawData === "pong") {
                return;
            }

            let payload = null;
            try {
                payload = JSON.parse(rawData);
            } catch (err) {
                console.debug("[WebSocket] Nhận tin nhắn không phải JSON:", rawData);
                return;
            }

            if (payload && payload.type === "PONG") {
                return;
            }

            if (payload && payload.type === "NEW_EMAIL") {
                this.onNewEmail(payload);
            } else if (payload && payload.type === "GROUP_MESSAGE") {
                this.onGroupMessage(payload);
            } else if (payload && payload.type === "GROUP_TYPING") {
                this.onGroupTyping(payload);
            } else if (payload && payload.type === "GROUP_CREATED") {
                this.onGroupCreated(payload);
            } else if (payload && payload.type === "GROUP_DELETED") {
                this.onGroupDeleted(payload);
            }
        }

        _startPing() {
            this._stopPing();
            this.pingTimer = setInterval(() => {
                if (this.socket && this.socket.readyState === WebSocket.OPEN) {
                    try {
                        this.socket.send(JSON.stringify({ type: "PING" }));
                    } catch (err) {
                        console.warn("[WebSocket] Gửi PING thất bại:", err);
                    }
                }
            }, PING_INTERVAL_MS);
        }

        _stopPing() {
            if (this.pingTimer) {
                clearInterval(this.pingTimer);
                this.pingTimer = null;
            }
        }

        _scheduleReconnect() {
            this._clearReconnectTimer();
            const delay = Math.min(
                BASE_RECONNECT_DELAY_MS * Math.pow(2, this.reconnectAttempts),
                MAX_RECONNECT_DELAY_MS
            );
            this.reconnectAttempts += 1;
            this.reconnectTimer = setTimeout(() => {
                this.connect();
            }, delay);
        }

        _clearReconnectTimer() {
            if (this.reconnectTimer) {
                clearTimeout(this.reconnectTimer);
                this.reconnectTimer = null;
            }
        }
    }

    global.WebmailSocketClient = WebmailSocketClient;
})(window);
