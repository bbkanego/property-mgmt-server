package com.propertymanagement.server.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;

/**
 * A registered account. Rows are created by db/data.sql (staff accounts) or
 * POST /api/auth/register (self-service applicant accounts); the login
 * endpoint only verifies against them.
 *
 * passwordHash stores a BCrypt hash (see support/PasswordHashGenerator) —
 * never the plaintext password. role decides what the account may do
 * (see Role); audit columns (id, createdAt, updatedAt) come from BaseEntity.
 */
@Entity
@Table(name = "users")
public class User extends BaseEntity {

    @Column(name = "username", nullable = false, unique = true, length = 64)
    private String username;

    @Column(name = "email", unique = true)
    private String email;

    @Column(name = "password_hash", nullable = false, length = 100)
    private String passwordHash;

    @Enumerated(EnumType.STRING)
    @Column(name = "role", nullable = false, length = 16)
    private Role role = Role.VIEWER;

    protected User() {
        // JPA.
    }

    public User(String username, String email, String passwordHash) {
        this(username, email, passwordHash, Role.VIEWER);
    }

    public User(String username, String email, String passwordHash, Role role) {
        this.username = username;
        this.email = email;
        this.passwordHash = passwordHash;
        this.role = role;
    }

    public Role getRole() {
        return role;
    }

    public void setRole(Role role) {
        this.role = role;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public void setPasswordHash(String passwordHash) {
        this.passwordHash = passwordHash;
    }

    @Override
    public String toString() {
        // Deliberately excludes passwordHash.
        return "User{id=" + getId() + ", username='" + username + "', email='" + email
                + "', role=" + role + "}";
    }
}
