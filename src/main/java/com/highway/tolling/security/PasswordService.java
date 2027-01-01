package com.highway.tolling.security;

import com.highway.tolling.model.PasswordToken;
import com.highway.tolling.model.User;
import com.highway.tolling.repository.PasswordTokenRepository;
import com.highway.tolling.repository.UserRepository;
import com.highway.tolling.service.EmailService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.HexFormat;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;

/** Checks passwords, and lets people set one through a one-time link. */
@Service
public class PasswordService {

    private static final Duration EMAIL_LINK_LIFETIME = Duration.ofHours(1);
    private static final Duration ADMIN_LINK_LIFETIME = Duration.ofHours(24);
    private static final SecureRandom RANDOM = new SecureRandom();

    private final UserRepository users;
    private final PasswordTokenRepository tokens;
    private final PasswordEncoder encoder;
    private final EmailService emailService;
    private final String frontendUrl;
    private final String unknownUserHash;

    public PasswordService(UserRepository users, PasswordTokenRepository tokens, PasswordEncoder encoder,
            EmailService emailService, @Value("${app.frontend-url}") String frontendUrl) {
        this.users = users;
        this.tokens = tokens;
        this.encoder = encoder;
        this.emailService = emailService;
        this.frontendUrl = frontendUrl;
        this.unknownUserHash = encoder.encode(randomText());
    }

    /** Does the same work whether or not the account exists, so timing does not reveal which emails are registered. */
    public Optional<User> check(String email, String password) {
        User user = users.findByEmailIgnoreCase(email.trim()).orElse(null);
        String hash = user != null && user.getPasswordHash() != null ? user.getPasswordHash() : unknownUserHash;
        return encoder.matches(password, hash) ? Optional.ofNullable(user) : Optional.empty();
    }

    public String hash(String password) {
        if (password == null || password.length() < 8) {
            throw new IllegalArgumentException("Password must be at least 8 characters.");
        }
        if (password.getBytes(StandardCharsets.UTF_8).length > 72) { // BCrypt ignores anything longer
            throw new IllegalArgumentException("Password is too long.");
        }
        return encoder.encode(password);
    }

    /** Emails a link if the address is registered. Never says whether it was. */
    @Transactional
    public void emailLink(String email) {
        users.findByEmailIgnoreCase(email.trim()).ifPresent(user -> {
            if (emailService.isEnabled()) {
                String link = createLink(user, EMAIL_LINK_LIFETIME);
                CompletableFuture.runAsync(() -> emailService.sendPasswordEmail(user, link));
            }
        });
    }

    /** For someone who is logged in, so unlike {@link #emailLink} it says when no email could be sent. */
    @Transactional
    public void emailLinkTo(User user) {
        if (!emailService.isEnabled()) {
            throw new IllegalStateException("SHUTS cannot send emails here. Ask an admin for a password link.");
        }
        if (!emailService.sendPasswordEmail(user, createLink(user, EMAIL_LINK_LIFETIME))) {
            throw new IllegalStateException("The email could not be sent. Try again later, or ask an admin for a password link.");
        }
    }

    /** For an admin to pass on when email is not set up. */
    @Transactional
    public String createLinkFor(Long userId) {
        User user = users.findById(userId).orElseThrow(() -> new NoSuchElementException("User not found."));
        return createLink(user, ADMIN_LINK_LIFETIME);
    }

    @Transactional
    public void setPassword(String token, String newPassword) {
        String hash = hash(newPassword);
        PasswordToken found = tokens.findByTokenHash(sha256(token == null ? "" : token))
                .filter(t -> t.getExpiresAt().isAfter(LocalDateTime.now()))
                .orElseThrow(PasswordService::badLink);
        if (tokens.deleteAllForUser(found.getUserId()) == 0) {
            throw badLink();
        }
        User user = users.findById(found.getUserId()).orElseThrow(PasswordService::badLink);
        user.setPasswordHash(hash);
        users.save(user);
    }

    private String createLink(User user, Duration lifetime) {
        tokens.deleteAllForUser(user.getUserId());
        String token = randomText();
        tokens.save(new PasswordToken(user.getUserId(), sha256(token), LocalDateTime.now().plus(lifetime)));
        // After the #, so the token is not sent to servers or written to their logs
        return frontendUrl + "/set-password#" + token;
    }

    private static IllegalArgumentException badLink() {
        return new IllegalArgumentException("This link has expired or was already used. Ask for a new one.");
    }

    static String randomText() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static String sha256(String text) {
        try {
            return HexFormat.of().formatHex(
                    MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
