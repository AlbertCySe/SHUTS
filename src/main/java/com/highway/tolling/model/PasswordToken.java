package com.highway.tolling.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/** A one-time link for setting a password. Only a hash is stored, so the table cannot be used to log in. */
@Entity
@Table(name = "password_tokens")
public class PasswordToken {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long userId;

    @Column(nullable = false, unique = true, length = 64)
    private String tokenHash;

    @Column(nullable = false)
    private LocalDateTime expiresAt;

    protected PasswordToken() {
    }

    public PasswordToken(Long userId, String tokenHash, LocalDateTime expiresAt) {
        this.userId = userId;
        this.tokenHash = tokenHash;
        this.expiresAt = expiresAt;
    }

    public Long getUserId() { return userId; }
    public LocalDateTime getExpiresAt() { return expiresAt; }
}
