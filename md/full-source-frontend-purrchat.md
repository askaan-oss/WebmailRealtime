# FULL SOURCE CODE & LUỒNG XỬ LÝ FRONTEND — PURRCHAT (WEBMAILREALTIME)

Tài liệu này tổng hợp đầy đủ **luồng hoạt động, cơ chế xử lý phía trình duyệt** và **toàn bộ mã nguồn Frontend** (`src/main/webapp/`) của dự án **PurrChat (WebmailRealtime)** (HTML5, CSS3, Bootstrap 5, Vanilla ES6 JavaScript, Fetch API & Native WebSocket).

---

## PHẦN 1: LUỒNG HOẠT ĐỘNG & XỬ LÝ PHÍA FRONTEND

### 1.1. Luồng Đăng nhập & Đăng ký (`login.html` + `api.js`)
1. Người dùng chuyển đổi linh hoạt giữa tab **Đăng nhập** và **Đăng ký**; có sẵn hộp **Tài khoản mẫu** (`user1@webmail.com` — ADMIN, `user2@webmail.com` — USER, mật khẩu `123456`) kèm nút **Điền nhanh**.
2. Khi submit **Đăng nhập**: gọi `WebmailAPI.login(email, password)` (`POST /api/login`, kèm `credentials: "include"` để trình duyệt lưu cookie `JSESSIONID`). Thành công -> lưu object `user` (gồm `id`, `fullName`, `email`, `role`) vào `sessionStorage` và chuyển hướng sang `index.html`.
3. Khi submit **Đăng ký**: kiểm tra độ dài mật khẩu (>= 6) và khớp xác nhận mật khẩu -> gọi `WebmailAPI.register(fullName, email, password)` -> chuyển về tab Đăng nhập và điền sẵn email vừa tạo.

### 1.2. Luồng Khởi tạo Hộp thư 3 cột & Phân quyền giao diện (`index.html` + `app.js`)
1. Khi tải `index.html`, `init()` kiểm tra `sessionStorage.getItem("webmail_user")`; nếu chưa đăng nhập tự chuyển về `login.html`.
2. Hiển thị tên, email, avatar chữ cái đầu trên Header. Nếu `user.role === "ADMIN"`, hiển thị thêm huy hiệu **`ADMIN`** và nút **Thông báo nhóm** ở cột trái (ẩn hoàn toàn với `USER`).
3. Tải thư mục mặc định `inbox` qua `GET /api/emails?type=inbox`, render ra cột giữa:
   - Thư chưa đọc (`!email.isRead`) có class `.unread` (in đậm tiêu đề/người gửi + chấm xanh + viền trái xanh) và cập nhật badge đếm số thư chưa đọc.
   - Thư có đính kèm hiển thị icon kẹp giấy (`bi-paperclip`).
   - Hỗ trợ lọc tìm kiếm tức thì phía client theo người gửi, tiêu đề và nội dung.
4. Click một thư -> hiển thị nội dung đầy đủ sang cột phải; nếu thư đang chưa đọc sẽ tự gọi `POST /api/read` (`action: "read"`), bỏ in đậm và giảm badge chưa đọc ngay lập tức. Hỗ trợ gắn sao (`star`), trả lời nhanh (`Re: ...`) và xóa (`delete`).

### 1.3. Luồng Soạn thư, Kiểm tra giới hạn Tệp/Ảnh (25MB/60MB) & Xem ảnh Lightbox
1. Trong Modal **Soạn thư** (`#composeModal`), người dùng bấm **Thêm tệp** hoặc **Thêm ảnh** (chấp nhận `image/*`).
2. `addComposeFiles()` kiểm tra ngay trên trình duyệt trước khi upload:
   - Tối đa **5 mục** mỗi thư.
   - Mỗi tệp/ảnh tối đa **25 MB**, không chấp nhận tệp rỗng.
   - Tổng dung lượng đính kèm tối đa **60 MB**.
3. Ảnh được tạo thumbnail xem trước qua `URL.createObjectURL(file)` (và thu hồi bộ nhớ bằng `URL.revokeObjectURL` khi gỡ hoặc gửi xong); tệp thường hiển thị chip tên + dung lượng + nút gỡ (`×`).
4. Khi bấm **Gửi thư**: `WebmailAPI.sendEmail()` tự động chọn `FormData` (`multipart/form-data`) nếu có tệp/ảnh, hoặc `application/json` nếu chỉ có chữ.
5. Ở khung đọc thư (`renderDetailAttachments`), ảnh đính kèm hiển thị thành lưới ảnh trực tiếp qua `GET /api/attachment?id=...`; click vào ảnh mở Modal **Lightbox** phóng to kèm nút tải xuống; tệp thường hiển thị thẻ kèm dung lượng và nút **Tải**.

### 1.4. Luồng WebSocket Real-time, Heartbeat 30s & Popup Toast (`websocket.js` + `app.js`)
1. `WebmailSocketClient` tự nhận diện giao thức (`http:` -> `ws:`, `https:` -> `wss:`) và context path (`/WebmailRealtime/ws` ở local, `/ws` trên Railway `ROOT.war`).
2. Khi kết nối thành công (`open`), cập nhật trạng thái header thành **`Real-time: Online`** và khởi chạy bộ đếm gửi `{"type":"PING"}` mỗi **30 giây**.
3. Nếu mất kết nối bất ngờ (`close`), chuyển trạng thái **`Đang kết nối lại...`** và tự động **Auto-Reconnect** theo độ trễ tăng dần (3s -> 6s -> 12s -> tối đa 30s).
4. Khi nhận JSON `{"type":"NEW_EMAIL", ...}`:
   - Bật **Popup Toast** ở góc dưới-phải hiển thị người gửi, tiêu đề, trích đoạn, thời gian.
   - Nếu đang ở Hộp thư đến, tự động gọi `loadFolder("inbox", true)` để cập nhật danh sách (bao gồm cả tệp/ảnh đính kèm mới) không cần F5; nếu đang ở thư mục khác thì tự tăng badge chưa đọc.
   - Click vào Toast sẽ chuyển thẳng về `inbox` và mở bức thư mới đến.

### 1.5. Luồng Modal Quản trị Nhóm cho ADMIN (2 Tab)
1. Khi ADMIN mở Modal **Kênh & Nhóm thông báo** (`#groupModal`), giao diện gọi song song `GET /api/groups` (nạp dropdown nhóm) và `GET /api/users` (nạp danh sách checkbox thành viên).
2. **Tab 1 — Phát thông báo:** Chọn nhóm, nhập tiêu đề + nội dung -> gọi `POST /api/send-group` để phát Real-time tới toàn bộ thành viên nhóm.
3. **Tab 2 — Tạo nhóm mới:** Nhập tên nhóm, mô tả, tick chọn thành viên (có nút *Chọn tất cả*) -> gọi `POST /api/groups` -> tự nạp lại dropdown, chuyển sang Tab 1 và chọn sẵn nhóm vừa tạo.

---

## PHẦN 2: FULL SOURCE CODE FRONTEND

### `src/main/webapp/login.html`
```html
<!DOCTYPE html>
<html lang="vi">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1.0">
    <title>Đăng nhập — PurrChat</title>
    <link rel="preconnect" href="https://fonts.googleapis.com">
    <link rel="preconnect" href="https://fonts.gstatic.com" crossorigin>
    <link href="https://fonts.googleapis.com/css2?family=Inter:wght@400;500;600;700&display=swap" rel="stylesheet">
    <link href="https://cdn.jsdelivr.net/npm/bootstrap@5.3.3/dist/css/bootstrap.min.css" rel="stylesheet">
    <link href="https://cdn.jsdelivr.net/npm/bootstrap-icons@1.11.3/font/bootstrap-icons.min.css" rel="stylesheet">
    <link rel="stylesheet" href="assets/css/style.css">
</head>
<body class="auth-body">
    <main class="auth-wrapper">
        <div class="auth-card card border-0 shadow-lg">
            <div class="card-body p-4 p-md-5">
                <!-- Brand -->
                <div class="text-center mb-4">
                    <div class="brand-badge mx-auto mb-3">
                        <i class="bi bi-envelope-paper-fill"></i>
                    </div>
                    <h1 class="h4 fw-bold mb-1">PurrChat</h1>
                    <p class="text-muted small mb-0">Hệ thống thư điện tử thời gian thực</p>
                </div>

                <!-- Mode Switch Tabs -->
                <ul class="nav nav-pills nav-fill auth-tabs mb-4" id="authTab" role="tablist">
                    <li class="nav-item" role="presentation">
                        <button class="nav-link active" id="tab-login" data-bs-toggle="pill" data-bs-target="#pane-login" type="button" role="tab">
                            <i class="bi bi-box-arrow-in-right me-1"></i>Đăng nhập
                        </button>
                    </li>
                    <li class="nav-item" role="presentation">
                        <button class="nav-link" id="tab-register" data-bs-toggle="pill" data-bs-target="#pane-register" type="button" role="tab">
                            <i class="bi bi-person-plus me-1"></i>Đăng ký
                        </button>
                    </li>
                </ul>

                <!-- Alert Box -->
                <div id="authAlert" class="alert d-none py-2 px-3 small" role="alert"></div>

                <div class="tab-content">
                    <!-- Login Form -->
                    <div class="tab-pane fade show active" id="pane-login" role="tabpanel">
                        <form id="loginForm" novalidate>
                            <div class="mb-3">
                                <label for="loginEmail" class="form-label small fw-medium">Địa chỉ Email</label>
                                <div class="input-group">
                                    <span class="input-group-text bg-light"><i class="bi bi-envelope text-muted"></i></span>
                                    <input type="email" class="form-control" id="loginEmail" placeholder="user1@webmail.com" required autocomplete="username">
                                </div>
                            </div>
                            <div class="mb-4">
                                <label for="loginPassword" class="form-label small fw-medium">Mật khẩu</label>
                                <div class="input-group">
                                    <span class="input-group-text bg-light"><i class="bi bi-lock text-muted"></i></span>
                                    <input type="password" class="form-control" id="loginPassword" placeholder="Nhập mật khẩu" required autocomplete="current-password">
                                </div>
                            </div>
                            <button type="submit" id="loginSubmitBtn" class="btn btn-primary w-100 py-2 fw-semibold">
                                <span class="btn-label">Đăng nhập</span>
                            </button>
                        </form>
                    </div>

                    <!-- Register Form -->
                    <div class="tab-pane fade" id="pane-register" role="tabpanel">
                        <form id="registerForm" novalidate>
                            <div class="mb-3">
                                <label for="regFullName" class="form-label small fw-medium">Họ và tên</label>
                                <div class="input-group">
                                    <span class="input-group-text bg-light"><i class="bi bi-person text-muted"></i></span>
                                    <input type="text" class="form-control" id="regFullName" placeholder="Nguyễn Văn C" required>
                                </div>
                            </div>
                            <div class="mb-3">
                                <label for="regEmail" class="form-label small fw-medium">Địa chỉ Email</label>
                                <div class="input-group">
                                    <span class="input-group-text bg-light"><i class="bi bi-envelope text-muted"></i></span>
                                    <input type="email" class="form-control" id="regEmail" placeholder="user3@webmail.com" required>
                                </div>
                            </div>
                            <div class="mb-3">
                                <label for="regPassword" class="form-label small fw-medium">Mật khẩu</label>
                                <div class="input-group">
                                    <span class="input-group-text bg-light"><i class="bi bi-lock text-muted"></i></span>
                                    <input type="password" class="form-control" id="regPassword" placeholder="Tối thiểu 6 ký tự" minlength="6" required>
                                </div>
                            </div>
                            <div class="mb-4">
                                <label for="regConfirmPassword" class="form-label small fw-medium">Xác nhận mật khẩu</label>
                                <div class="input-group">
                                    <span class="input-group-text bg-light"><i class="bi bi-shield-lock text-muted"></i></span>
                                    <input type="password" class="form-control" id="regConfirmPassword" placeholder="Nhập lại mật khẩu" required>
                                </div>
                            </div>
                            <button type="submit" id="registerSubmitBtn" class="btn btn-primary w-100 py-2 fw-semibold">
                                <span class="btn-label">Tạo tài khoản</span>
                            </button>
                        </form>
                    </div>
                </div>

                <!-- Demo Accounts Box -->
                <div class="demo-accounts mt-4 pt-3 border-top">
                    <div class="d-flex align-items-center justify-content-between mb-2">
                        <span class="small fw-semibold text-secondary">
                            <i class="bi bi-info-circle me-1"></i>Tài khoản mẫu kiểm thử
                        </span>
                        <span class="badge text-bg-light border small">Mật khẩu: 123456</span>
                    </div>
                    <div class="d-flex flex-column gap-2">
                        <div class="demo-account-row">
                            <div>
                                <div class="small fw-medium">Nguyễn Văn A</div>
                                <div class="text-muted x-small">user1@webmail.com</div>
                            </div>
                            <button type="button" class="btn btn-sm btn-outline-primary quick-fill-btn" data-email="user1@webmail.com" data-pass="123456">
                                Điền nhanh
                            </button>
                        </div>
                        <div class="demo-account-row">
                            <div>
                                <div class="small fw-medium">Trần Thị B</div>
                                <div class="text-muted x-small">user2@webmail.com</div>
                            </div>
                            <button type="button" class="btn btn-sm btn-outline-primary quick-fill-btn" data-email="user2@webmail.com" data-pass="123456">
                                Điền nhanh
                            </button>
                        </div>
                    </div>
                </div>
            </div>
        </div>
    </main>

    <script src="https://cdn.jsdelivr.net/npm/bootstrap@5.3.3/dist/js/bootstrap.bundle.min.js"></script>
    <script src="assets/js/api.js"></script>
    <script>
        (function () {
            const alertBox = document.getElementById("authAlert");
            const loginForm = document.getElementById("loginForm");
            const registerForm = document.getElementById("registerForm");
            const loginEmail = document.getElementById("loginEmail");
            const loginPassword = document.getElementById("loginPassword");
            const loginTabBtn = document.getElementById("tab-login");

            function showAlert(message, type) {
                alertBox.className = `alert alert-${type} py-2 px-3 small`;
                alertBox.textContent = message;
            }

            function hideAlert() {
                alertBox.className = "alert d-none py-2 px-3 small";
                alertBox.textContent = "";
            }

            // Clear alert when switching tabs
            document.querySelectorAll('#authTab button[data-bs-toggle="pill"]').forEach((tab) => {
                tab.addEventListener("shown.bs.tab", hideAlert);
            });

            // Quick-fill sample accounts
            document.querySelectorAll(".quick-fill-btn").forEach((btn) => {
                btn.addEventListener("click", () => {
                    bootstrap.Tab.getOrCreateInstance(loginTabBtn).show();
                    loginEmail.value = btn.dataset.email;
                    loginPassword.value = btn.dataset.pass;
                    hideAlert();
                    loginEmail.focus();
                });
            });

            // Login submit
            loginForm.addEventListener("submit", async (e) => {
                e.preventDefault();
                hideAlert();

                const email = loginEmail.value.trim();
                const password = loginPassword.value;
                if (!email || !password) {
                    showAlert("Vui lòng nhập đầy đủ email và mật khẩu.", "warning");
                    return;
                }

                const submitBtn = document.getElementById("loginSubmitBtn");
                submitBtn.disabled = true;
                submitBtn.innerHTML = '<span class="spinner-border spinner-border-sm me-2"></span>Đang đăng nhập...';

                try {
                    const result = await window.WebmailAPI.login(email, password);
                    if (result && result.status === "success" && result.user) {
                        sessionStorage.setItem("webmail_user", JSON.stringify(result.user));
                        window.location.href = "index.html";
                    } else {
                        showAlert((result && result.message) || "Email hoặc mật khẩu không chính xác.", "danger");
                    }
                } catch (err) {
                    showAlert(err.message || "Không thể kết nối tới máy chủ.", "danger");
                } finally {
                    submitBtn.disabled = false;
                    submitBtn.innerHTML = '<span class="btn-label">Đăng nhập</span>';
                }
            });

            // Register submit
            registerForm.addEventListener("submit", async (e) => {
                e.preventDefault();
                hideAlert();

                const fullName = document.getElementById("regFullName").value.trim();
                const email = document.getElementById("regEmail").value.trim();
                const password = document.getElementById("regPassword").value;
                const confirmPassword = document.getElementById("regConfirmPassword").value;

                if (!fullName || !email || !password) {
                    showAlert("Vui lòng điền đầy đủ thông tin đăng ký.", "warning");
                    return;
                }
                if (password.length < 6) {
                    showAlert("Mật khẩu phải có ít nhất 6 ký tự.", "warning");
                    return;
                }
                if (password !== confirmPassword) {
                    showAlert("Mật khẩu xác nhận không khớp.", "danger");
                    return;
                }

                const submitBtn = document.getElementById("registerSubmitBtn");
                submitBtn.disabled = true;
                submitBtn.innerHTML = '<span class="spinner-border spinner-border-sm me-2"></span>Đang tạo tài khoản...';

                try {
                    const result = await window.WebmailAPI.register(fullName, email, password);
                    if (result && result.status === "success") {
                        registerForm.reset();
                        bootstrap.Tab.getOrCreateInstance(loginTabBtn).show();
                        loginEmail.value = email;
                        loginPassword.value = "";
                        showAlert(result.message || "Đăng ký thành công! Vui lòng đăng nhập.", "success");
                    } else {
                        showAlert((result && result.message) || "Đăng ký thất bại.", "danger");
                    }
                } catch (err) {
                    showAlert(err.message || "Không thể kết nối tới máy chủ.", "danger");
                } finally {
                    submitBtn.disabled = false;
                    submitBtn.innerHTML = '<span class="btn-label">Tạo tài khoản</span>';
                }
            });
        })();
    </script>
</body>
</html>

```

### `src/main/webapp/index.html`
```html
<!DOCTYPE html>
<html lang="vi">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1.0">
    <title>PurrChat — Hộp thư</title>
    <link rel="preconnect" href="https://fonts.googleapis.com">
    <link rel="preconnect" href="https://fonts.gstatic.com" crossorigin>
    <link href="https://fonts.googleapis.com/css2?family=Inter:wght@400;500;600;700&display=swap" rel="stylesheet">
    <link href="https://cdn.jsdelivr.net/npm/bootstrap@5.3.3/dist/css/bootstrap.min.css" rel="stylesheet">
    <link href="https://cdn.jsdelivr.net/npm/bootstrap-icons@1.11.3/font/bootstrap-icons.min.css" rel="stylesheet">
    <link rel="stylesheet" href="assets/css/style.css">
</head>
<body class="mail-app-body">
    <div class="app-shell">
        <!-- Top Header -->
        <header class="app-header">
            <div class="header-brand">
                <span class="brand-icon-sm">
                    <i class="bi bi-envelope-paper-fill"></i>
                </span>
                <span class="fw-bold fs-6 tracking-tight">PurrChat</span>
            </div>

            <div class="header-search">
                <div class="input-group input-group-sm">
                    <span class="input-group-text bg-white border-end-0 text-muted">
                        <i class="bi bi-search"></i>
                    </span>
                    <input type="search" id="searchInput" class="form-control border-start-0 ps-0" placeholder="Tìm kiếm theo tiêu đề, người gửi hoặc nội dung...">
                </div>
            </div>

            <div class="header-actions">
                <span id="wsStatusBadge" class="ws-status-pill ws-disconnected" title="Trạng thái kết nối WebSocket">
                    <span class="ws-dot"></span>
                    <span id="wsStatusText">Đang kết nối...</span>
                </span>

                <div class="user-chip">
                    <div id="currentUserAvatar" class="avatar-circle avatar-sm">U</div>
                    <div class="d-none d-md-block lh-sm">
                        <div class="d-flex align-items-center gap-1">
                            <span id="currentUserName" class="small fw-semibold">Người dùng</span>
                            <span id="currentUserRoleBadge" class="badge text-bg-danger x-small d-none">ADMIN</span>
                        </div>
                        <div id="currentUserEmail" class="x-small text-muted">user@webmail.com</div>
                    </div>
                </div>

                <button type="button" id="logoutBtn" class="btn btn-sm btn-outline-secondary" title="Đăng xuất">
                    <i class="bi bi-box-arrow-right"></i>
                    <span class="d-none d-lg-inline ms-1">Đăng xuất</span>
                </button>
            </div>
        </header>

        <!-- Main 3-Column Workspace -->
        <main class="mail-workspace">
            <!-- Column 1: Navigation Sidebar -->
            <aside class="mail-sidebar">
                <button type="button" id="composeBtn" class="btn btn-primary compose-btn w-100 mb-2 shadow-sm" data-bs-toggle="modal" data-bs-target="#composeModal">
                    <i class="bi bi-pencil-square me-2"></i>Soạn thư
                </button>

                <button type="button" id="groupBroadcastBtn" class="btn btn-outline-danger btn-sm w-100 mb-3 fw-semibold d-none" data-bs-toggle="modal" data-bs-target="#groupModal">
                    <i class="bi bi-megaphone-fill me-1"></i>Thông báo nhóm
                </button>

                <nav class="folder-nav" aria-label="Thư mục email">
                    <button type="button" class="folder-btn active" data-folder="inbox">
                        <span class="d-flex align-items-center gap-2">
                            <i class="bi bi-inbox-fill"></i>
                            <span>Hộp thư đến</span>
                        </span>
                        <span id="inboxUnreadBadge" class="badge rounded-pill text-bg-primary d-none">0</span>
                    </button>

                    <button type="button" class="folder-btn" data-folder="sent">
                        <span class="d-flex align-items-center gap-2">
                            <i class="bi bi-send-fill"></i>
                            <span>Đã gửi</span>
                        </span>
                    </button>

                    <button type="button" class="folder-btn" data-folder="trash">
                        <span class="d-flex align-items-center gap-2">
                            <i class="bi bi-trash3-fill"></i>
                            <span>Thùng rác</span>
                        </span>
                    </button>
                </nav>

                <div class="sidebar-footer mt-auto pt-3 border-top">
                    <div id="modeIndicator" class="x-small text-muted d-flex align-items-center gap-1">
                        <i class="bi bi-cpu"></i>
                        <span>Chế độ: Đang tải...</span>
                    </div>
                </div>
            </aside>

            <!-- Column 2: Email List -->
            <section class="mail-list-pane" aria-label="Danh sách thư">
                <div class="pane-toolbar">
                    <div class="d-flex align-items-center gap-2">
                        <h2 id="folderTitle" class="h6 fw-bold mb-0">Hộp thư đến</h2>
                        <span id="folderCount" class="badge rounded-pill text-bg-light border text-secondary">0</span>
                    </div>
                    <button type="button" id="refreshBtn" class="btn btn-sm btn-light border" title="Tải lại danh sách">
                        <i class="bi bi-arrow-clockwise"></i>
                    </button>
                </div>

                <div id="emailListContainer" class="email-list-scroll">
                    <!-- Rendered dynamically by app.js -->
                </div>
            </section>

            <!-- Column 3: Email Reading Pane -->
            <section class="mail-detail-pane" aria-label="Nội dung chi tiết thư">
                <!-- Empty State -->
                <div id="detailEmptyState" class="detail-empty-state">
                    <div class="empty-illustration mb-3">
                        <i class="bi bi-envelope-open"></i>
                    </div>
                    <h3 class="h6 fw-semibold text-secondary mb-1">Chọn một thư để đọc</h3>
                    <p class="small text-muted mb-0">Nội dung chi tiết và các thao tác nhanh sẽ hiển thị tại đây.</p>
                </div>

                <!-- Email Detail Content -->
                <article id="detailContent" class="detail-content d-none">
                    <div class="detail-toolbar">
                        <div class="d-flex align-items-center gap-2 flex-wrap">
                            <button type="button" id="detailReplyBtn" class="btn btn-sm btn-outline-primary">
                                <i class="bi bi-reply-fill me-1"></i>Trả lời
                            </button>
                            <button type="button" id="detailStarBtn" class="btn btn-sm btn-outline-warning" title="Gắn sao">
                                <i class="bi bi-star me-1"></i><span>Gắn sao</span>
                            </button>
                            <button type="button" id="detailDeleteBtn" class="btn btn-sm btn-outline-danger" title="Xóa thư">
                                <i class="bi bi-trash3 me-1"></i>Xóa
                            </button>
                        </div>
                        <span id="detailReadStatus" class="badge text-bg-light border text-secondary">Đã đọc</span>
                    </div>

                    <div class="detail-scroll">
                        <h1 id="detailSubject" class="h5 fw-bold mb-3"></h1>

                        <div class="detail-meta mb-4 pb-3 border-bottom">
                            <div id="detailAvatar" class="avatar-circle">A</div>
                            <div class="flex-grow-1 min-w-0">
                                <div class="d-flex align-items-baseline justify-content-between gap-2 flex-wrap">
                                    <div>
                                        <span id="detailSenderName" class="fw-semibold"></span>
                                        <span id="detailSenderEmail" class="small text-muted ms-1"></span>
                                    </div>
                                    <time id="detailSentAt" class="x-small text-muted"></time>
                                </div>
                            </div>
                        </div>

                        <div id="detailBody" class="detail-body"></div>

                        <!-- Attachments & Inline Images -->
                        <div id="detailAttachments" class="detail-attachments d-none mt-4 pt-3 border-top"></div>
                    </div>
                </article>
            </section>
        </main>
    </div>

    <!-- Compose Email Modal -->
    <div class="modal fade" id="composeModal" tabindex="-1" aria-labelledby="composeModalLabel" aria-hidden="true">
        <div class="modal-dialog modal-dialog-centered modal-lg">
            <div class="modal-content border-0 shadow-lg">
                <div class="modal-header bg-light">
                    <h5 class="modal-title fs-6 fw-bold" id="composeModalLabel">
                        <i class="bi bi-pencil-square me-2 text-primary"></i>Soạn thư mới
                    </h5>
                    <button type="button" class="btn-close" data-bs-dismiss="modal" aria-label="Đóng"></button>
                </div>
                <form id="composeForm" novalidate>
                    <div class="modal-body">
                        <div id="composeAlert" class="alert d-none py-2 px-3 small" role="alert"></div>

                        <div class="mb-3">
                            <label for="recipientEmail" class="form-label small fw-medium">Người nhận (Email)</label>
                            <input type="email" class="form-control" id="recipientEmail" name="recipientEmail" placeholder="user2@webmail.com" required>
                        </div>

                        <div class="mb-3">
                            <label for="emailSubject" class="form-label small fw-medium">Tiêu đề</label>
                            <input type="text" class="form-control" id="emailSubject" name="subject" placeholder="Nhập tiêu đề thư..." required>
                        </div>

                        <div class="mb-3">
                            <label for="emailBody" class="form-label small fw-medium">Nội dung</label>
                            <textarea class="form-control" id="emailBody" name="body" rows="6" placeholder="Viết nội dung thư tại đây..." required></textarea>
                        </div>

                        <!-- Attachment Toolbar (Files & Images) -->
                        <div class="attachment-toolbar">
                            <div class="d-flex align-items-center gap-2 flex-wrap">
                                <input type="file" id="attachFileInput" class="d-none" multiple>
                                <input type="file" id="attachImageInput" class="d-none" accept="image/jpeg,image/png,image/gif,image/webp" multiple>

                                <button type="button" id="attachFileBtn" class="btn btn-sm btn-outline-secondary">
                                    <i class="bi bi-paperclip me-1"></i>Thêm tệp
                                </button>
                                <button type="button" id="attachImageBtn" class="btn btn-sm btn-outline-primary">
                                    <i class="bi bi-image me-1"></i>Thêm ảnh
                                </button>
                            </div>
                            <span id="attachmentSizeSummary" class="x-small text-muted">Tối đa 25 MB/tệp · Tổng 60 MB · Tối đa 5 mục</span>
                        </div>

                        <!-- Selected Attachments Preview -->
                        <div id="composeAttachmentPreview" class="compose-attachment-preview d-none mt-2"></div>
                    </div>
                    <div class="modal-footer bg-light">
                        <button type="button" class="btn btn-sm btn-outline-secondary" data-bs-dismiss="modal">Hủy</button>
                        <button type="submit" id="sendEmailBtn" class="btn btn-sm btn-primary px-4 fw-semibold">
                            <i class="bi bi-send-fill me-1"></i>Gửi thư
                        </button>
                    </div>
                </form>
            </div>
        </div>
    </div>

    <!-- Group Notification & Management Modal (ADMIN - Đề tài 9) -->
    <div class="modal fade" id="groupModal" tabindex="-1" aria-labelledby="groupModalLabel" aria-hidden="true">
        <div class="modal-dialog modal-dialog-centered modal-lg">
            <div class="modal-content border-0 shadow-lg">
                <div class="modal-header bg-danger-subtle">
                    <h5 class="modal-title fs-6 fw-bold text-danger-emphasis" id="groupModalLabel">
                        <i class="bi bi-megaphone-fill me-2"></i>Kênh &amp; Nhóm thông báo (ADMIN)
                    </h5>
                    <button type="button" class="btn-close" data-bs-dismiss="modal" aria-label="Đóng"></button>
                </div>
                <div class="modal-body pb-2">
                    <ul class="nav nav-tabs mb-3" id="groupModalTabs" role="tablist">
                        <li class="nav-item" role="presentation">
                            <button class="nav-link active small fw-semibold" id="tab-send-group" data-bs-toggle="tab" data-bs-target="#pane-send-group" type="button" role="tab">
                                <i class="bi bi-broadcast me-1"></i>Phát thông báo
                            </button>
                        </li>
                        <li class="nav-item" role="presentation">
                            <button class="nav-link small fw-semibold" id="tab-create-group" data-bs-toggle="tab" data-bs-target="#pane-create-group" type="button" role="tab">
                                <i class="bi bi-people-fill me-1"></i>Tạo nhóm mới
                            </button>
                        </li>
                    </ul>

                    <div class="tab-content">
                        <!-- Tab 1: Phát thông báo nhóm -->
                        <div class="tab-pane fade show active" id="pane-send-group" role="tabpanel">
                            <form id="groupForm" novalidate>
                                <div id="groupAlert" class="alert d-none py-2 px-3 small" role="alert"></div>

                                <div class="mb-3">
                                    <label for="groupSelect" class="form-label small fw-medium">Chọn kênh / nhóm nhận</label>
                                    <select class="form-select" id="groupSelect" name="groupId" required>
                                        <option value="">Đang tải danh sách nhóm...</option>
                                    </select>
                                </div>

                                <div class="mb-3">
                                    <label for="groupSubject" class="form-label small fw-medium">Tiêu đề thông báo</label>
                                    <input type="text" class="form-control" id="groupSubject" name="subject" placeholder="Nhập tiêu đề thông báo nhóm..." required>
                                </div>

                                <div class="mb-3">
                                    <label for="groupBody" class="form-label small fw-medium">Nội dung</label>
                                    <textarea class="form-control" id="groupBody" name="body" rows="5" placeholder="Nhập nội dung gửi tới tất cả thành viên trong nhóm..." required></textarea>
                                </div>

                                <div class="d-flex justify-content-end gap-2 pt-2 border-top">
                                    <button type="button" class="btn btn-sm btn-outline-secondary" data-bs-dismiss="modal">Hủy</button>
                                    <button type="submit" id="sendGroupBtn" class="btn btn-sm btn-danger px-4 fw-semibold">
                                        <i class="bi bi-broadcast me-1"></i>Phát thông báo nhóm
                                    </button>
                                </div>
                            </form>
                        </div>

                        <!-- Tab 2: Tạo nhóm mới & Chọn thành viên -->
                        <div class="tab-pane fade" id="pane-create-group" role="tabpanel">
                            <form id="createGroupForm" novalidate>
                                <div id="createGroupAlert" class="alert d-none py-2 px-3 small" role="alert"></div>

                                <div class="mb-3">
                                    <label for="newGroupName" class="form-label small fw-medium">Tên nhóm</label>
                                    <input type="text" class="form-control" id="newGroupName" placeholder="Ví dụ: Phong_IT, Nhom_Du_An..." required>
                                </div>

                                <div class="mb-3">
                                    <label for="newGroupDesc" class="form-label small fw-medium">Mô tả (tùy chọn)</label>
                                    <input type="text" class="form-control" id="newGroupDesc" placeholder="Kênh thông báo cho bộ phận...">
                                </div>

                                <div class="mb-3">
                                    <div class="d-flex align-items-center justify-content-between mb-1">
                                        <label class="form-label small fw-medium mb-0">Chọn thành viên vào nhóm</label>
                                        <button type="button" id="selectAllMembersBtn" class="btn btn-link btn-sm p-0 text-decoration-none">Chọn tất cả</button>
                                    </div>
                                    <div id="memberCheckboxList" class="border rounded p-2 bg-light" style="max-height: 180px; overflow-y: auto;">
                                        <div class="text-muted small">Đang tải danh sách thành viên...</div>
                                    </div>
                                </div>

                                <div class="d-flex justify-content-end gap-2 pt-2 border-top">
                                    <button type="button" class="btn btn-sm btn-outline-secondary" data-bs-dismiss="modal">Hủy</button>
                                    <button type="submit" id="createGroupBtn" class="btn btn-sm btn-primary px-4 fw-semibold">
                                        <i class="bi bi-plus-circle me-1"></i>Tạo nhóm
                                    </button>
                                </div>
                            </form>
                        </div>
                    </div>
                </div>
            </div>
        </div>
    </div>

    <!-- Image Lightbox Modal -->
    <div class="modal fade" id="imagePreviewModal" tabindex="-1" aria-hidden="true">
        <div class="modal-dialog modal-dialog-centered modal-xl">
            <div class="modal-content bg-dark border-0">
                <div class="modal-header border-secondary py-2">
                    <h6 id="imagePreviewTitle" class="modal-title text-white small text-truncate mb-0">Xem ảnh</h6>
                    <div class="d-flex align-items-center gap-2">
                        <a id="imagePreviewDownloadBtn" href="#" class="btn btn-sm btn-outline-light" download>
                            <i class="bi bi-download me-1"></i>Tải xuống
                        </a>
                        <button type="button" class="btn-close btn-close-white" data-bs-dismiss="modal" aria-label="Đóng"></button>
                    </div>
                </div>
                <div class="modal-body text-center p-3">
                    <img id="imagePreviewImg" src="" alt="Preview" class="img-fluid rounded" style="max-height: 78vh;">
                </div>
            </div>
        </div>
    </div>

    <!-- Real-time Notification & Feedback Toast Container -->
    <div class="toast-container position-fixed bottom-0 end-0 p-3">
        <!-- New Email Push Notification Toast -->
        <div id="notificationToast" class="toast mail-toast border-0 shadow-lg" role="alert" aria-live="assertive" aria-atomic="true" data-bs-delay="6000">
            <div class="toast-header bg-primary text-white">
                <i class="bi bi-bell-fill me-2"></i>
                <strong class="me-auto small">Thư mới đến</strong>
                <small id="toastTime" class="text-white-50">Vừa xong</small>
                <button type="button" class="btn-close btn-close-white ms-2" data-bs-dismiss="toast" aria-label="Đóng"></button>
            </div>
            <div class="toast-body mail-toast-body" id="toastClickTarget">
                <div class="fw-semibold small text-dark" id="toastSender"></div>
                <div class="fw-bold small text-primary text-truncate" id="toastSubject"></div>
                <div class="x-small text-muted text-truncate mt-1" id="toastPreview"></div>
            </div>
        </div>

        <!-- Action Feedback Toast -->
        <div id="actionToast" class="toast align-items-center text-bg-dark border-0" role="status" aria-live="polite" aria-atomic="true" data-bs-delay="3000">
            <div class="d-flex">
                <div id="actionToastMessage" class="toast-body small"></div>
                <button type="button" class="btn-close btn-close-white me-2 m-auto" data-bs-dismiss="toast" aria-label="Đóng"></button>
            </div>
        </div>
    </div>

    <script src="https://cdn.jsdelivr.net/npm/bootstrap@5.3.3/dist/js/bootstrap.bundle.min.js"></script>
    <script src="assets/js/api.js"></script>
    <script src="assets/js/websocket.js"></script>
    <script src="assets/js/app.js"></script>
</body>
</html>

```

### `src/main/webapp/assets/css/style.css`
```css
:root {
    --wm-primary: #2563eb;
    --wm-primary-hover: #1d4ed8;
    --wm-primary-soft: #eff6ff;
    --wm-bg: #f8fafc;
    --wm-surface: #ffffff;
    --wm-border: #e2e8f0;
    --wm-text: #0f172a;
    --wm-muted: #64748b;
    --wm-star: #f59e0b;
    --wm-header-height: 58px;
    --wm-sidebar-width: 230px;
    --wm-list-width: 360px;
}

* {
    box-sizing: border-box;
}

body {
    font-family: 'Inter', -apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, sans-serif;
    color: var(--wm-text);
    background-color: var(--wm-bg);
    margin: 0;
}

.x-small {
    font-size: 0.78rem;
}

.tracking-tight {
    letter-spacing: -0.02em;
}

/* =========================================================
   AUTH PAGE (login.html)
   ========================================================= */
.auth-body {
    min-height: 100vh;
    display: flex;
    align-items: center;
    justify-content: center;
    background: linear-gradient(135deg, #eff6ff 0%, #f8fafc 50%, #e0e7ff 100%);
    padding: 1.5rem;
}

.auth-wrapper {
    width: 100%;
    max-width: 440px;
}

.auth-card {
    border-radius: 1rem;
    background: var(--wm-surface);
}

.brand-badge {
    width: 52px;
    height: 52px;
    border-radius: 14px;
    background: linear-gradient(135deg, #2563eb, #3b82f6);
    color: #fff;
    display: flex;
    align-items: center;
    justify-content: center;
    font-size: 1.4rem;
    box-shadow: 0 8px 20px rgba(37, 99, 235, 0.25);
}

.auth-tabs {
    background: #f1f5f9;
    padding: 4px;
    border-radius: 0.65rem;
}

.auth-tabs .nav-link {
    color: var(--wm-muted);
    font-weight: 500;
    font-size: 0.9rem;
    border-radius: 0.5rem;
    padding: 0.5rem 0.75rem;
}

.auth-tabs .nav-link.active {
    background: var(--wm-surface);
    color: var(--wm-primary);
    box-shadow: 0 1px 3px rgba(15, 23, 42, 0.08);
}

.demo-account-row {
    display: flex;
    align-items: center;
    justify-content: space-between;
    padding: 0.5rem 0.75rem;
    background: #f8fafc;
    border: 1px solid var(--wm-border);
    border-radius: 0.5rem;
}

/* =========================================================
   MAIN WEBMAIL SHELL (index.html — 100vh 3-Column Layout)
   ========================================================= */
.mail-app-body {
    height: 100vh;
    overflow: hidden;
}

.app-shell {
    display: flex;
    flex-direction: column;
    height: 100vh;
    width: 100%;
    overflow: hidden;
}

/* Header */
.app-header {
    height: var(--wm-header-height);
    flex-shrink: 0;
    display: flex;
    align-items: center;
    justify-content: space-between;
    gap: 1rem;
    padding: 0 1rem;
    background: var(--wm-surface);
    border-bottom: 1px solid var(--wm-border);
}

.header-brand {
    display: flex;
    align-items: center;
    gap: 0.6rem;
    min-width: calc(var(--wm-sidebar-width) - 1rem);
}

.brand-icon-sm {
    width: 34px;
    height: 34px;
    border-radius: 9px;
    background: linear-gradient(135deg, #2563eb, #3b82f6);
    color: #fff;
    display: inline-flex;
    align-items: center;
    justify-content: center;
    font-size: 1rem;
}

.header-search {
    flex: 1;
    max-width: 480px;
}

.header-search .form-control:focus {
    box-shadow: none;
    border-color: var(--wm-border);
}

.header-actions {
    display: flex;
    align-items: center;
    gap: 0.75rem;
}

/* WebSocket Status Pill */
.ws-status-pill {
    display: inline-flex;
    align-items: center;
    gap: 0.4rem;
    padding: 0.25rem 0.65rem;
    border-radius: 999px;
    font-size: 0.75rem;
    font-weight: 500;
    border: 1px solid transparent;
    white-space: nowrap;
}

.ws-dot {
    width: 8px;
    height: 8px;
    border-radius: 50%;
}

.ws-connected {
    background: #ecfdf5;
    color: #047857;
    border-color: #a7f3d0;
}
.ws-connected .ws-dot {
    background: #10b981;
}

.ws-reconnecting {
    background: #fffbeb;
    color: #b45309;
    border-color: #fde68a;
}
.ws-reconnecting .ws-dot {
    background: #f59e0b;
    animation: pulse-dot 1.2s infinite;
}

.ws-disconnected {
    background: #f1f5f9;
    color: #475569;
    border-color: #cbd5e1;
}
.ws-disconnected .ws-dot {
    background: #94a3b8;
}

@keyframes pulse-dot {
    0%, 100% { opacity: 1; }
    50% { opacity: 0.35; }
}

.user-chip {
    display: flex;
    align-items: center;
    gap: 0.5rem;
}

.avatar-circle {
    width: 40px;
    height: 40px;
    border-radius: 50%;
    background: #dbeafe;
    color: #1d4ed8;
    font-weight: 700;
    display: inline-flex;
    align-items: center;
    justify-content: center;
    flex-shrink: 0;
    text-transform: uppercase;
}

.avatar-sm {
    width: 32px;
    height: 32px;
    font-size: 0.85rem;
}

/* 3-Column Workspace */
.mail-workspace {
    flex: 1;
    display: grid;
    grid-template-columns: var(--wm-sidebar-width) var(--wm-list-width) 1fr;
    min-height: 0;
    overflow: hidden;
}

/* Column 1: Sidebar */
.mail-sidebar {
    display: flex;
    flex-direction: column;
    padding: 1rem 0.75rem;
    background: #f8fafc;
    border-right: 1px solid var(--wm-border);
    overflow-y: auto;
}

.compose-btn {
    border-radius: 0.65rem;
    padding: 0.625rem 1rem;
    font-weight: 600;
    font-size: 0.92rem;
}

.folder-nav {
    display: flex;
    flex-direction: column;
    gap: 0.25rem;
}

.folder-btn {
    width: 100%;
    display: flex;
    align-items: center;
    justify-content: space-between;
    padding: 0.6rem 0.85rem;
    border: none;
    border-radius: 0.55rem;
    background: transparent;
    color: #334155;
    font-size: 0.9rem;
    font-weight: 500;
    text-align: left;
    transition: background-color 0.15s ease, color 0.15s ease;
    cursor: pointer;
}

.folder-btn:hover {
    background: #e2e8f0;
    color: var(--wm-text);
}

.folder-btn.active {
    background: var(--wm-primary-soft);
    color: var(--wm-primary);
    font-weight: 600;
}

/* Column 2: Email List */
.mail-list-pane {
    display: flex;
    flex-direction: column;
    min-height: 0;
    background: var(--wm-surface);
    border-right: 1px solid var(--wm-border);
}

.pane-toolbar {
    height: 48px;
    flex-shrink: 0;
    display: flex;
    align-items: center;
    justify-content: space-between;
    padding: 0 1rem;
    border-bottom: 1px solid var(--wm-border);
    background: var(--wm-surface);
}

.email-list-scroll {
    flex: 1;
    overflow-y: auto;
}

.email-item {
    position: relative;
    display: flex;
    align-items: flex-start;
    gap: 0.65rem;
    padding: 0.85rem 1rem;
    border-bottom: 1px solid #f1f5f9;
    border-left: 3px solid transparent;
    background: #f8fafc;
    cursor: pointer;
    transition: background-color 0.15s ease;
}

.email-item:hover {
    background: #f1f5f9;
}

/* Unread email: bold sender & subject, crisp white background + blue indicator */
.email-item.unread {
    background: #ffffff;
    border-left-color: var(--wm-primary);
}

.email-item.unread .email-sender,
.email-item.unread .email-subject,
.email-item.unread .email-time {
    font-weight: 700;
    color: var(--wm-text);
}

.email-item.active {
    background: var(--wm-primary-soft);
    border-left-color: var(--wm-primary-hover);
}

.unread-dot {
    width: 8px;
    height: 8px;
    border-radius: 50%;
    background: var(--wm-primary);
    display: inline-block;
    margin-right: 6px;
    flex-shrink: 0;
}

.email-item-main {
    flex: 1;
    min-width: 0;
}

.email-item-top {
    display: flex;
    align-items: center;
    justify-content: space-between;
    gap: 0.5rem;
    margin-bottom: 0.15rem;
}

.email-sender {
    font-size: 0.88rem;
    font-weight: 500;
    color: #334155;
    white-space: nowrap;
    overflow: hidden;
    text-overflow: ellipsis;
}

.email-time {
    font-size: 0.74rem;
    color: var(--wm-muted);
    white-space: nowrap;
    flex-shrink: 0;
}

.email-subject {
    font-size: 0.86rem;
    font-weight: 500;
    color: #1e293b;
    white-space: nowrap;
    overflow: hidden;
    text-overflow: ellipsis;
    margin-bottom: 0.15rem;
}

.email-preview {
    font-size: 0.8rem;
    color: var(--wm-muted);
    white-space: nowrap;
    overflow: hidden;
    text-overflow: ellipsis;
}

.star-btn {
    border: none;
    background: transparent;
    padding: 0.15rem;
    color: #cbd5e1;
    cursor: pointer;
    font-size: 1rem;
    line-height: 1;
    transition: color 0.15s ease, transform 0.15s ease;
}

.star-btn:hover {
    color: var(--wm-star);
    transform: scale(1.1);
}

.star-btn.starred {
    color: var(--wm-star);
}

/* Column 3: Detail Pane */
.mail-detail-pane {
    display: flex;
    flex-direction: column;
    min-height: 0;
    background: var(--wm-surface);
}

.detail-empty-state {
    flex: 1;
    display: flex;
    flex-direction: column;
    align-items: center;
    justify-content: center;
    text-align: center;
    padding: 2rem;
    color: var(--wm-muted);
}

.empty-illustration {
    width: 68px;
    height: 68px;
    border-radius: 50%;
    background: #f1f5f9;
    color: #94a3b8;
    display: flex;
    align-items: center;
    justify-content: center;
    font-size: 1.9rem;
}

.detail-content {
    display: flex;
    flex-direction: column;
    height: 100%;
    min-height: 0;
}

.detail-toolbar {
    height: 48px;
    flex-shrink: 0;
    display: flex;
    align-items: center;
    justify-content: space-between;
    padding: 0 1.25rem;
    border-bottom: 1px solid var(--wm-border);
    background: #fcfdff;
}

.detail-scroll {
    flex: 1;
    overflow-y: auto;
    padding: 1.5rem 1.75rem;
}

.detail-meta {
    display: flex;
    align-items: center;
    gap: 0.85rem;
}

.detail-body {
    font-size: 0.94rem;
    line-height: 1.7;
    color: #1e293b;
    white-space: pre-wrap;
    word-break: break-word;
}

/* =========================================================
   ATTACHMENTS & IMAGES (Compose + Reading Pane)
   ========================================================= */
.attachment-toolbar {
    display: flex;
    align-items: center;
    justify-content: space-between;
    gap: 0.75rem;
    flex-wrap: wrap;
    padding: 0.55rem 0.75rem;
    background: #f8fafc;
    border: 1px dashed #cbd5e1;
    border-radius: 0.5rem;
}

.compose-attachment-preview {
    display: flex;
    flex-wrap: wrap;
    gap: 0.6rem;
    max-height: 170px;
    overflow-y: auto;
    padding-top: 0.25rem;
}

.att-thumb-card {
    position: relative;
    width: 112px;
    border: 1px solid var(--wm-border);
    border-radius: 0.5rem;
    overflow: hidden;
    background: #fff;
}

.att-thumb-card img {
    width: 100%;
    height: 72px;
    object-fit: cover;
    display: block;
}

.att-thumb-caption {
    padding: 0.25rem 0.4rem;
    font-size: 0.7rem;
    color: var(--wm-muted);
    white-space: nowrap;
    overflow: hidden;
    text-overflow: ellipsis;
}

.att-chip {
    display: inline-flex;
    align-items: center;
    gap: 0.45rem;
    padding: 0.35rem 0.6rem;
    background: #f1f5f9;
    border: 1px solid var(--wm-border);
    border-radius: 0.5rem;
    font-size: 0.78rem;
    max-width: 240px;
}

.att-chip-name {
    white-space: nowrap;
    overflow: hidden;
    text-overflow: ellipsis;
    font-weight: 500;
}

.att-remove-btn {
    border: none;
    background: rgba(15, 23, 42, 0.7);
    color: #fff;
    width: 20px;
    height: 20px;
    border-radius: 50%;
    display: inline-flex;
    align-items: center;
    justify-content: center;
    font-size: 0.75rem;
    line-height: 1;
    cursor: pointer;
    padding: 0;
}

.att-thumb-card .att-remove-btn {
    position: absolute;
    top: 4px;
    right: 4px;
}

.att-chip .att-remove-btn {
    background: transparent;
    color: #64748b;
}

.att-chip .att-remove-btn:hover {
    color: #dc2626;
}

.detail-image-grid {
    display: grid;
    grid-template-columns: repeat(auto-fill, minmax(170px, 1fr));
    gap: 0.75rem;
}

.detail-image-card {
    border: 1px solid var(--wm-border);
    border-radius: 0.6rem;
    overflow: hidden;
    background: #f8fafc;
    transition: transform 0.15s ease, box-shadow 0.15s ease;
}

.detail-image-card:hover {
    transform: translateY(-2px);
    box-shadow: 0 6px 16px rgba(15, 23, 42, 0.08);
}

.detail-image-card img {
    width: 100%;
    height: 130px;
    object-fit: cover;
    cursor: pointer;
    display: block;
}

.detail-image-footer {
    display: flex;
    align-items: center;
    justify-content: space-between;
    gap: 0.4rem;
    padding: 0.35rem 0.5rem;
    font-size: 0.75rem;
    background: #fff;
}

.detail-file-list {
    display: flex;
    flex-wrap: wrap;
    gap: 0.6rem;
}

.detail-file-card {
    display: flex;
    align-items: center;
    gap: 0.65rem;
    padding: 0.55rem 0.85rem;
    border: 1px solid var(--wm-border);
    border-radius: 0.6rem;
    background: #f8fafc;
    min-width: 220px;
    max-width: 320px;
}

.detail-file-card:hover {
    background: #f1f5f9;
}

/* Toast Notification */
.mail-toast {
    width: 340px;
    border-radius: 0.75rem;
    overflow: hidden;
}

.mail-toast-body {
    background: #ffffff;
    cursor: pointer;
    transition: background-color 0.15s ease;
}

.mail-toast-body:hover {
    background: #f8fafc;
}

/* Custom thin scrollbars */
.email-list-scroll::-webkit-scrollbar,
.detail-scroll::-webkit-scrollbar,
.mail-sidebar::-webkit-scrollbar {
    width: 6px;
}

.email-list-scroll::-webkit-scrollbar-thumb,
.detail-scroll::-webkit-scrollbar-thumb,
.mail-sidebar::-webkit-scrollbar-thumb {
    background: #cbd5e1;
    border-radius: 3px;
}

/* Responsive fallback for narrow screens */
@media (max-width: 992px) {
    :root {
        --wm-sidebar-width: 190px;
        --wm-list-width: 280px;
    }
}

@media (max-width: 768px) {
    .mail-app-body {
        height: auto;
        overflow: auto;
    }

    .app-shell {
        height: auto;
        min-height: 100vh;
    }

    .mail-workspace {
        grid-template-columns: 1fr;
    }

    .mail-sidebar,
    .mail-list-pane {
        border-right: none;
        border-bottom: 1px solid var(--wm-border);
    }

    .header-brand {
        min-width: auto;
    }
}

```

### `src/main/webapp/assets/js/api.js`
```javascript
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
         * 3. Gửi thư mới: POST /api/send (hỗ trợ đính kèm tệp & ảnh qua multipart/form-data)
         */
        async sendEmail(recipientEmail, subject, body, attachments) {
            const items = Array.isArray(attachments) ? attachments : [];
            if (USE_MOCK) {
                await delay(200);
                const user = getCurrentSessionUser() || { fullName: "Nguyễn Văn A", email: "user1@webmail.com" };
                const created = {
                    id: ++nextMockId,
                    folder: "sent",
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

            return requestJson("/send", {
                method: "POST",
                body: JSON.stringify({ recipientEmail, subject, body })
            });
        },

        getAttachmentUrl(attachmentId, forceDownload) {
            return `${API_BASE}/attachment?id=${encodeURIComponent(attachmentId)}${forceDownload ? "&download=1" : ""}`;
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

```

### `src/main/webapp/assets/js/websocket.js`
```javascript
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

```

### `src/main/webapp/assets/js/app.js`
```javascript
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

    const MAX_FILE_SIZE = 25 * 1024 * 1024;  // 25 MB / tệp
    const MAX_TOTAL_SIZE = 60 * 1024 * 1024; // 60 MB / thư
    const MAX_FILE_COUNT = 5;

    const state = {
        user: null,
        currentFolder: "inbox",
        emails: [],
        selectedEmailId: null,
        searchQuery: "",
        inboxUnreadCount: 0,
        lastToastEmailId: null,
        composeAttachments: []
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
        detailAttachments: document.getElementById("detailAttachments"),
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
        attachFileBtn: document.getElementById("attachFileBtn"),
        attachImageBtn: document.getElementById("attachImageBtn"),
        attachFileInput: document.getElementById("attachFileInput"),
        attachImageInput: document.getElementById("attachImageInput"),
        attachmentSizeSummary: document.getElementById("attachmentSizeSummary"),
        composeAttachmentPreview: document.getElementById("composeAttachmentPreview"),

        imagePreviewModalEl: document.getElementById("imagePreviewModal"),
        imagePreviewTitle: document.getElementById("imagePreviewTitle"),
        imagePreviewImg: document.getElementById("imagePreviewImg"),
        imagePreviewDownloadBtn: document.getElementById("imagePreviewDownloadBtn"),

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

    function formatFileSize(bytes) {
        if (!bytes || bytes < 1024) return `${bytes || 0} B`;
        if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KB`;
        return `${(bytes / (1024 * 1024)).toFixed(2)} MB`;
    }

    function clearComposeAttachments() {
        state.composeAttachments.forEach((item) => {
            if (item.previewUrl) {
                URL.revokeObjectURL(item.previewUrl);
            }
        });
        state.composeAttachments = [];
        dom.attachFileInput.value = "";
        dom.attachImageInput.value = "";
        renderComposeAttachments();
    }

    function addComposeFiles(fileList, isImageMode) {
        setComposeAlert("", "");
        const files = Array.from(fileList || []);
        if (files.length === 0) return;

        let currentTotal = state.composeAttachments.reduce((sum, item) => sum + item.file.size, 0);

        for (const file of files) {
            if (state.composeAttachments.length >= MAX_FILE_COUNT) {
                setComposeAlert(`Chỉ được đính kèm tối đa ${MAX_FILE_COUNT} tệp/ảnh mỗi thư.`, "warning");
                break;
            }
            if (file.size <= 0) {
                setComposeAlert(`Tệp "${file.name}" rỗng và không thể đính kèm.`, "warning");
                continue;
            }
            if (file.size > MAX_FILE_SIZE) {
                setComposeAlert(`Tệp "${file.name}" (${formatFileSize(file.size)}) vượt quá giới hạn 25 MB.`, "danger");
                continue;
            }
            if (currentTotal + file.size > MAX_TOTAL_SIZE) {
                setComposeAlert(`Tổng dung lượng đính kèm vượt quá giới hạn 60 MB.`, "danger");
                break;
            }
            const detectedImage = Boolean(file.type && file.type.startsWith("image/"));
            if (isImageMode && !detectedImage) {
                setComposeAlert(`"${file.name}" không phải định dạng ảnh hợp lệ.`, "warning");
                continue;
            }

            currentTotal += file.size;
            state.composeAttachments.push({
                uid: `${Date.now()}_${Math.random().toString(36).slice(2, 7)}`,
                file,
                isImage: isImageMode || detectedImage,
                previewUrl: (isImageMode || detectedImage) ? URL.createObjectURL(file) : null
            });
        }

        renderComposeAttachments();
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
                    <div class="att-thumb-card" title="${escapeHtml(item.file.name)} (${formatFileSize(item.file.size)})">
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
            const hasAttachments = Array.isArray(email.attachments) && email.attachments.length > 0;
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

        renderDetailAttachments(email.attachments);

        dom.detailReadStatus.textContent = email.isRead ? "Đã đọc" : "Chưa đọc";
        if (email.isStarred) {
            dom.detailStarBtn.className = "btn btn-sm btn-warning text-dark";
            dom.detailStarBtn.innerHTML = '<i class="bi bi-star-fill me-1"></i><span>Đã gắn sao</span>';
        } else {
            dom.detailStarBtn.className = "btn btn-sm btn-outline-warning";
            dom.detailStarBtn.innerHTML = '<i class="bi bi-star me-1"></i><span>Gắn sao</span>';
        }
    }

    function renderDetailAttachments(attachments) {
        const list = Array.isArray(attachments) ? attachments : [];
        if (list.length === 0) {
            dom.detailAttachments.classList.add("d-none");
            dom.detailAttachments.innerHTML = "";
            return;
        }

        const images = list.filter((a) => a.isImage);
        const files = list.filter((a) => !a.isImage);

        let html = `<div class="small fw-semibold text-secondary mb-2"><i class="bi bi-paperclip me-1"></i>Đính kèm (${list.length})</div>`;

        if (images.length > 0) {
            html += `<div class="detail-image-grid mb-3">` + images.map((img) => {
                const viewUrl = img.previewUrl || window.WebmailAPI.getAttachmentUrl(img.id, false);
                const dlUrl = img.previewUrl || window.WebmailAPI.getAttachmentUrl(img.id, true);
                return `
                    <div class="detail-image-card">
                        <img src="${viewUrl}" alt="${escapeHtml(img.fileName)}" data-preview-src="${viewUrl}" data-preview-name="${escapeHtml(img.fileName)}" data-preview-dl="${dlUrl}">
                        <div class="detail-image-footer">
                            <span class="text-truncate" title="${escapeHtml(img.fileName)}">${escapeHtml(img.fileName)}</span>
                            <a href="${dlUrl}" class="text-primary flex-shrink-0" title="Tải ảnh" download="${escapeHtml(img.fileName)}">
                                <i class="bi bi-download"></i>
                            </a>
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
                        <i class="bi bi-file-earmark-arrow-down fs-4 text-primary flex-shrink-0"></i>
                        <div class="flex-grow-1 min-w-0">
                            <div class="small fw-semibold text-truncate" title="${escapeHtml(file.fileName)}">${escapeHtml(file.fileName)}</div>
                            <div class="x-small text-muted">${formatFileSize(file.fileSize)}</div>
                        </div>
                        <a href="${dlUrl}" class="btn btn-sm btn-outline-primary flex-shrink-0" download="${escapeHtml(file.fileName)}">Tải</a>
                    </div>
                `;
            }).join("") + `</div>`;
        }

        dom.detailAttachments.innerHTML = html;
        dom.detailAttachments.classList.remove("d-none");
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
            if (!window.WebmailAPI.USE_MOCK) {
                // Tải lại inbox từ server để lấy đủ nội dung & tệp đính kèm của thư mới
                loadFolder("inbox", true);
            } else {
                const exists = state.emails.some((m) => m.id === incoming.id);
                if (!exists) {
                    state.emails.unshift(incoming);
                    renderEmailList();
                }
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

        // Attachment file & image buttons
        dom.attachFileBtn.addEventListener("click", () => dom.attachFileInput.click());
        dom.attachImageBtn.addEventListener("click", () => dom.attachImageInput.click());

        dom.attachFileInput.addEventListener("change", (e) => {
            addComposeFiles(e.target.files, false);
            dom.attachFileInput.value = "";
        });

        dom.attachImageInput.addEventListener("change", (e) => {
            addComposeFiles(e.target.files, true);
            dom.attachImageInput.value = "";
        });

        dom.composeAttachmentPreview.addEventListener("click", (e) => {
            const removeBtn = e.target.closest("[data-remove-att]");
            if (!removeBtn) return;
            const uid = removeBtn.dataset.removeAtt;
            const idx = state.composeAttachments.findIndex((item) => item.uid === uid);
            if (idx !== -1) {
                const [removed] = state.composeAttachments.splice(idx, 1);
                if (removed && removed.previewUrl) {
                    URL.revokeObjectURL(removed.previewUrl);
                }
                renderComposeAttachments();
            }
        });

        // Image Lightbox click in reading pane
        dom.detailAttachments.addEventListener("click", (e) => {
            const img = e.target.closest("img[data-preview-src]");
            if (!img) return;
            dom.imagePreviewTitle.textContent = img.dataset.previewName || "Xem ảnh";
            dom.imagePreviewImg.src = img.dataset.previewSrc;
            dom.imagePreviewDownloadBtn.href = img.dataset.previewDl || img.dataset.previewSrc;
            dom.imagePreviewDownloadBtn.setAttribute("download", img.dataset.previewName || "image");
            bootstrap.Modal.getOrCreateInstance(dom.imagePreviewModalEl).show();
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
                const res = await window.WebmailAPI.sendEmail(recipientEmail, subject, body, state.composeAttachments);
                if (res && res.status === "success") {
                    bootstrap.Modal.getOrCreateInstance(dom.composeModalEl).hide();
                    dom.composeForm.reset();
                    clearComposeAttachments();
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

        // Group Notification & Creation Modal (ADMIN)
        dom.groupModalEl.addEventListener("show.bs.modal", () => {
            loadGroupsForModal();
            loadUsersForGroupModal();
        });

        dom.selectAllMembersBtn.addEventListener("click", () => {
            const checkboxes = dom.memberCheckboxList.querySelectorAll(".group-member-checkbox");
            const allChecked = Array.from(checkboxes).every((cb) => cb.checked);
            checkboxes.forEach((cb) => { cb.checked = !allChecked; });
            dom.selectAllMembersBtn.textContent = allChecked ? "Chọn tất cả" : "Bỏ chọn tất cả";
        });

        dom.createGroupForm.addEventListener("submit", async (e) => {
            e.preventDefault();
            setCreateGroupAlert("", "");

            const name = dom.newGroupName.value.trim();
            const description = dom.newGroupDesc.value.trim();
            const memberIds = Array.from(dom.memberCheckboxList.querySelectorAll(".group-member-checkbox:checked"))
                .map((cb) => Number(cb.value));

            if (!name) {
                setCreateGroupAlert("Vui lòng nhập tên nhóm.", "warning");
                return;
            }
            if (memberIds.length === 0) {
                setCreateGroupAlert("Vui lòng chọn ít nhất 1 thành viên.", "warning");
                return;
            }

            dom.createGroupBtn.disabled = true;
            dom.createGroupBtn.innerHTML = '<span class="spinner-border spinner-border-sm me-1"></span>Đang tạo...';

            try {
                const res = await window.WebmailAPI.createGroup(name, description, memberIds);
                if (res && res.status === "success") {
                    dom.createGroupForm.reset();
                    showActionToast(res.message || "Đã tạo nhóm mới thành công!");
                    await loadGroupsForModal(res.groupId);
                    bootstrap.Tab.getOrCreateInstance(dom.tabSendGroup).show();
                } else {
                    setCreateGroupAlert((res && res.message) || "Tạo nhóm thất bại.", "danger");
                }
            } catch (err) {
                setCreateGroupAlert(err.message || "Không thể tạo nhóm.", "danger");
            } finally {
                dom.createGroupBtn.disabled = false;
                dom.createGroupBtn.innerHTML = '<i class="bi bi-plus-circle me-1"></i>Tạo nhóm';
            }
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

    function setCreateGroupAlert(message, type) {
        if (!message) {
            dom.createGroupAlert.className = "alert d-none py-2 px-3 small";
            dom.createGroupAlert.textContent = "";
            return;
        }
        dom.createGroupAlert.className = `alert alert-${type || "danger"} py-2 px-3 small`;
        dom.createGroupAlert.textContent = message;
    }

    async function loadGroupsForModal(preselectGroupId) {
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
            if (preselectGroupId != null) {
                dom.groupSelect.value = String(preselectGroupId);
            }
        } catch (err) {
            dom.groupSelect.innerHTML = '<option value="">Lỗi tải danh sách nhóm</option>';
            setGroupAlert(err.message || "Không thể tải danh sách nhóm.", "danger");
        }
    }

    async function loadUsersForGroupModal() {
        setCreateGroupAlert("", "");
        dom.memberCheckboxList.innerHTML = '<div class="text-muted small">Đang tải danh sách thành viên...</div>';
        try {
            const users = await window.WebmailAPI.getUsers();
            if (!Array.isArray(users) || users.length === 0) {
                dom.memberCheckboxList.innerHTML = '<div class="text-muted small">Chưa có người dùng nào.</div>';
                return;
            }
            dom.memberCheckboxList.innerHTML = users.map((u) => {
                const roleBadge = String(u.role || "").toUpperCase() === "ADMIN"
                    ? '<span class="badge text-bg-danger ms-1">ADMIN</span>'
                    : "";
                return `
                    <div class="form-check py-1">
                        <input class="form-check-input group-member-checkbox" type="checkbox" value="${u.id}" id="memberCheck_${u.id}" checked>
                        <label class="form-check-label small" for="memberCheck_${u.id}">
                            <span class="fw-medium">${escapeHtml(u.fullName)}</span>
                            <span class="text-muted">(${escapeHtml(u.email)})</span>
                            ${roleBadge}
                        </label>
                    </div>
                `;
            }).join("");
        } catch (err) {
            dom.memberCheckboxList.innerHTML = '<div class="text-danger small">Không thể tải danh sách thành viên.</div>';
            setCreateGroupAlert(err.message || "Không thể tải danh sách thành viên.", "danger");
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

```

