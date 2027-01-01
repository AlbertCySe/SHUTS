package com.highway.tolling.controller;

import com.highway.tolling.dto.AdminUser;
import com.highway.tolling.service.AdminUserService;
import com.highway.tolling.service.UserService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;

@RestController
public class AdminUserController {

    private final AdminUserService adminUserService;
    private final UserService userService;

    public AdminUserController(AdminUserService adminUserService, UserService userService) {
        this.adminUserService = adminUserService;
        this.userService = userService;
    }

    /** GET /api/admin/users — all users with wallet balance, vehicles and unpaid bills */
    @GetMapping("/api/admin/users")
    public List<AdminUser> getAll() {
        return adminUserService.getAll();
    }

    /** POST /api/admin/users/{userId}/block — ends the user's session; they cannot log in until unblocked */
    @PostMapping("/api/admin/users/{userId}/block")
    public Map<String, Object> block(@PathVariable Long userId) {
        userService.setBlocked(userId, true);
        return Map.of("success", true, "message", "The account is blocked.");
    }

    /** POST /api/admin/users/{userId}/unblock */
    @PostMapping("/api/admin/users/{userId}/unblock")
    public Map<String, Object> unblock(@PathVariable Long userId) {
        userService.setBlocked(userId, false);
        return Map.of("success", true, "message", "The user can log in again.");
    }

    @ExceptionHandler(NoSuchElementException.class)
    public ResponseEntity<Map<String, Object>> notFound(NoSuchElementException e) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("success", false, "message", e.getMessage()));
    }
}
