package com.webmail.controller;

import com.google.gson.JsonObject;
import com.webmail.service.AuthService;
import com.webmail.util.JsonUtil;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

@WebServlet(name = "RegisterServlet", urlPatterns = {"/api/register"})
public class RegisterServlet extends HttpServlet {
    private final AuthService authService = new AuthService();

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        try {
            JsonObject payload = JsonUtil.readJsonObject(req);
            String fullName = JsonUtil.getString(payload, "fullName");
            String email = JsonUtil.getString(payload, "email");
            String password = JsonUtil.getString(payload, "password");

            String error = authService.register(fullName, email, password);
            if (error != null) {
                JsonUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST, error);
                return;
            }

            Map<String, Object> result = new LinkedHashMap<>();
            result.put("status", "success");
            result.put("message", "Đăng ký tài khoản thành công! Vui lòng đăng nhập.");
            JsonUtil.sendJson(resp, HttpServletResponse.SC_CREATED, result);
        } catch (Exception e) {
            JsonUtil.sendError(resp, HttpServletResponse.SC_INTERNAL_SERVER_ERROR, "Lỗi đăng ký: " + e.getMessage());
        }
    }
}
