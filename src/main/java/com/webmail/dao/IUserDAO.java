package com.webmail.dao;

import com.webmail.model.User;

public interface IUserDAO {
    User findByEmail(String email);
    User findById(int id);
    boolean createUser(User user);
}
