package com.webmail.controller;

import com.google.gson.JsonObject;
import com.webmail.model.User;
import com.webmail.service.AuthService;
import com.webmail.util.JsonUtil;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;

@WebServlet(name = "LoginServlet", urlPatterns = {"/api/login"})
public class LoginServlet extends HttpServlet {
    private final AuthService authService = new AuthService();

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        try {
            JsonObject payload = JsonUtil.readJsonObject(req);
            String email = JsonUtil.getString(payload, "email");
            String password = JsonUtil.getString(payload, "password");

            if (email == null || email.isBlank() || password == null || password.isEmpty()) {
                JsonUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST, "Vui lòng nhập đầy đủ email và mật khẩu.");
                return;
            }

            User user = authService.login(email, password);
            if (user == null) {
                JsonUtil.sendError(resp, HttpServletResponse.SC_UNAUTHORIZED, "Email hoặc mật khẩu không chính xác.");
                return;
            }

            HttpSession session = req.getSession(true);
            session.setAttribute("user", user);
            session.setAttribute(WebSocketConfigurator.USER_ID_KEY, user.getId());

            Map<String, Object> safeUser = new LinkedHashMap<>();
            safeUser.put("id", user.getId());
            safeUser.put("fullName", user.getFullName());
            safeUser.put("email", user.getEmail());
            safeUser.put("role", user.getRole());

            Map<String, Object> result = new LinkedHashMap<>();
            result.put("status", "success");
            result.put("user", safeUser);
            JsonUtil.sendJson(resp, HttpServletResponse.SC_OK, result);
        } catch (Exception e) {
            JsonUtil.sendError(resp, HttpServletResponse.SC_INTERNAL_SERVER_ERROR, "Lỗi đăng nhập: " + e.getMessage());
        }
    }
}
