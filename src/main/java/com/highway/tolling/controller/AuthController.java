package com.highway.tolling.controller;

import com.highway.tolling.demo.DemoData;
import com.highway.tolling.dto.UserForms;
import com.highway.tolling.model.User;
import com.highway.tolling.security.AuthenticatedUser;
import com.highway.tolling.security.LoginSession;
import com.highway.tolling.security.PasswordService;
import com.highway.tolling.service.UserService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Authentication Controller
 * Login, registration and passwords. POST /api/auth/logout is handled by SecurityConfig.
 */
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final UserService userService;
    private final PasswordService passwordService;
    private final LoginSession loginSession;
    private final boolean demo;

    public AuthController(UserService userService, PasswordService passwordService, LoginSession loginSession,
            Optional<DemoData> demo) {
        this.demo = demo.isPresent();
        this.userService = userService;
        this.passwordService = passwordService;
        this.loginSession = loginSession;
    }

    /** POST /api/auth/login — users and admins alike */
    @PostMapping("/login")
    public ResponseEntity<Map<String, Object>> login(@Valid @RequestBody UserForms.Login form,
            HttpServletRequest request, HttpServletResponse response) {
        User user = passwordService.check(form.email(), form.password()).orElse(null);
        if (user == null) {
            return failure(HttpStatus.UNAUTHORIZED, "Email or password is incorrect.");
        }
        if (user.isBlocked()) { // said only to someone who knows the password
            return failure(HttpStatus.FORBIDDEN, "Your account is blocked. Please ask an admin.");
        }
        loginSession.start(user, request, response);
        return ResponseEntity.ok(describe(user));
    }

    /** GET /api/auth/me — who is logged in, or 204 if nobody is */
    @GetMapping("/me")
    public ResponseEntity<Map<String, Object>> me(@AuthenticationPrincipal Object principal) {
        if (principal instanceof AuthenticatedUser current) {
            return userService.getUserById(current.userId())
                    .map(user -> ResponseEntity.ok(describe(user)))
                    .orElse(ResponseEntity.noContent().build());
        }
        return ResponseEntity.noContent().build();
    }

    /** GET /api/auth/demo — the public logins of demo mode, or 204 outside it */
    @GetMapping("/demo")
    public ResponseEntity<List<DemoData.Account>> demoLogins() {
        return demo ? ResponseEntity.ok(List.of(DemoData.USER, DemoData.ADMIN)) : ResponseEntity.noContent().build();
    }

    /** POST /api/auth/register */
    @PostMapping("/register")
    public ResponseEntity<Map<String, Object>> register(@Valid @RequestBody UserForms.Register form) {
        try {
            User user = userService.createUser(form.name(), form.email(), form.phoneNumber(),
                    passwordService.hash(form.password()));
            return ResponseEntity.status(HttpStatus.CREATED).body(describe(user));
        } catch (IllegalArgumentException e) {
            return failure(HttpStatus.BAD_REQUEST, e.getMessage());
        }
    }

    /** POST /api/auth/forgot-password — the answer is the same whether or not the email is registered */
    @PostMapping("/forgot-password")
    public Map<String, Object> forgotPassword(@Valid @RequestBody UserForms.EmailOnly form) {
        passwordService.emailLink(form.email());
        return Map.of("success", true, "message",
                "If that email is registered, a link is on its way. If nothing arrives, ask an admin for a password link.");
    }

    /** POST /api/auth/set-password — uses up a one-time link */
    @PostMapping("/set-password")
    public ResponseEntity<Map<String, Object>> setPassword(@Valid @RequestBody UserForms.SetPassword form) {
        try {
            passwordService.setPassword(form.token(), form.password());
            return ResponseEntity.ok(Map.of("success", true, "message", "Password saved. You can log in now."));
        } catch (IllegalArgumentException e) {
            return failure(HttpStatus.BAD_REQUEST, e.getMessage());
        }
    }

    private static Map<String, Object> describe(User user) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("role", user.getRole().name().toLowerCase());
        body.put("userId", user.getUserId());
        body.put("name", user.getName());
        body.put("email", user.getEmail());
        body.put("phoneNumber", user.getPhoneNumber());
        return body;
    }

    private static ResponseEntity<Map<String, Object>> failure(HttpStatus status, String message) {
        return ResponseEntity.status(status).body(Map.of("success", false, "message", message));
    }
}
