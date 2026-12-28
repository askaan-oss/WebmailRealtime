package com.webmail.model;

import java.sql.Timestamp;

public class User {
    private int id;
    private String email;
    private String passwordHash;
    private String fullName;
    private String role = "USER";
    private Timestamp createdAt;

    public User() {}

    public User(int id, String email, String passwordHash, String fullName, Timestamp createdAt) {
        this(id, email, passwordHash, fullName, "USER", createdAt);
    }

    public User(int id, String email, String passwordHash, String fullName, String role, Timestamp createdAt) {
        this.id = id;
        this.email = email;
        this.passwordHash = passwordHash;
        this.fullName = fullName;
        this.role = (role != null && !role.isBlank()) ? role : "USER";
        this.createdAt = createdAt;
    }

    public int getId() { return id; }
    public void setId(int id) { this.id = id; }
    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }
    public String getPasswordHash() { return passwordHash; }
    public void setPasswordHash(String passwordHash) { this.passwordHash = passwordHash; }
    public String getFullName() { return fullName; }
    public void setFullName(String fullName) { this.fullName = fullName; }
    public String getRole() { return role; }
    public void setRole(String role) { this.role = (role != null && !role.isBlank()) ? role : "USER"; }
    public Timestamp getCreatedAt() { return createdAt; }
    public void setCreatedAt(Timestamp createdAt) { this.createdAt = createdAt; }
}
