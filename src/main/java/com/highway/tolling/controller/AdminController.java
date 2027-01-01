package com.highway.tolling.controller;

import java.util.NoSuchElementException;
import com.highway.tolling.security.PasswordService;
import com.highway.tolling.service.AdminService;
import com.highway.tolling.service.WalletService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.Map;

/**
 * Admin Controller
 * REST API endpoints for administrative operations
 */
@RestController
@RequestMapping("/api/admin")
public class AdminController {

    private final AdminService adminService;
    private final WalletService walletService;
    private final PasswordService passwordService;

    @Autowired
    public AdminController(AdminService adminService, WalletService walletService, PasswordService passwordService) {
        this.adminService = adminService;
        this.walletService = walletService;
        this.passwordService = passwordService;
    }

    /**
     * Seed random wallet balances for all users with ₹0 or no wallet.
     * POST /api/admin/seed-wallets
     */
    @PostMapping("/seed-wallets")
    public ResponseEntity<Map<String, Object>> seedWallets() {
        int count = walletService.seedWallets();
        Map<String, Object> response = new HashMap<>();
        response.put("message", "Wallet seeding complete!");
        response.put("walletsUpdated", count);
        return ResponseEntity.ok(response);
    }

    /**
     * Populate sample highway usage records for testing
     * POST /api/admin/populate-usage
     */
    @PostMapping("/populate-usage")
    public ResponseEntity<Map<String, Object>> populateUsage() {
        int count = adminService.populateSampleUsage();
        Map<String, Object> response = new HashMap<>();
        response.put("message", "Usage data population complete!");
        response.put("recordsCreated", count);
        return ResponseEntity.ok(response);
    }

    /**
     * Create a one-time link that lets a user set their password. Valid for 24 hours.
     * POST /api/admin/users/{userId}/password-link
     */
    @PostMapping("/users/{userId}/password-link")
    public ResponseEntity<Map<String, Object>> createPasswordLink(@PathVariable Long userId) {
        try {
            return ResponseEntity.ok(Map.of("success", true, "link", passwordService.createLinkFor(userId)));
        } catch (NoSuchElementException e) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("success", false, "message", e.getMessage()));
        }
    }
}
