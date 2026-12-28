package com.webmail.service;

import com.webmail.dao.IUserDAO;
import com.webmail.dao.UserDAOImpl;
import com.webmail.model.User;
import com.webmail.util.PasswordUtil;

public class AuthService {
    private final IUserDAO userDAO;

    public AuthService() {
        this(new UserDAOImpl());
    }

    public AuthService(IUserDAO userDAO) {
        this.userDAO = userDAO;
    }

    public User login(String email, String password) {
        if (email == null || email.isBlank() || password == null || password.isEmpty()) {
            return null;
        }
        User user = userDAO.findByEmail(email.trim());
        if (user == null) {
            return null;
        }
        if (!PasswordUtil.verifyPassword(password, user.getPasswordHash())) {
            return null;
        }
        return user;
    }

    public String register(String fullName, String email, String password) {
        if (fullName == null || fullName.isBlank() || email == null || email.isBlank() || password == null || password.length() < 6) {
            return "Vui lòng nhập đầy đủ họ tên, email và mật khẩu (tối thiểu 6 ký tự).";
        }
        String cleanEmail = email.trim().toLowerCase();
        if (userDAO.findByEmail(cleanEmail) != null) {
            return "Email này đã tồn tại trong hệ thống.";
        }

        User newUser = new User();
        newUser.setFullName(fullName.trim());
        newUser.setEmail(cleanEmail);
        newUser.setPasswordHash(PasswordUtil.hashPassword(password));
        newUser.setRole("USER");

        boolean created = userDAO.createUser(newUser);
        return created ? null : "Không thể tạo tài khoản. Vui lòng thử lại.";
    }
}
