package com.highway.tolling.controller;

import org.springframework.security.access.prepost.PreAuthorize;
import com.highway.tolling.model.WalletRechargeRequest;
import com.highway.tolling.service.WalletRechargeService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;

/**
 * Wallet Recharge Controller
 * Recharge requests from users, and approvals and top-ups by admins
 */
@RestController
@RequestMapping("/api")
public class WalletRechargeController {

    private final WalletRechargeService rechargeService;

    public WalletRechargeController(WalletRechargeService rechargeService) {
        this.rechargeService = rechargeService;
    }

    /**
     * Submit a simulated UPI recharge request
     * POST /api/wallets/user/{userId}/recharge-request
     */
    @PostMapping("/wallets/user/{userId}/recharge-request")
    @PreAuthorize("@access.isSelf(#userId)")
    public Map<String, Object> requestRecharge(@PathVariable Long userId, @RequestBody Map<String, Object> payload) {
        WalletRechargeRequest request = rechargeService.requestRecharge(userId, payload.get("amount"));
        return Map.of(
                "success", true,
                "message", "Recharge request submitted to admin for approval.",
                "upiReference", request.getUpiReference());
    }

    /**
     * Get all recharge requests for a user
     * GET /api/wallets/user/{userId}/recharge-requests
     */
    @GetMapping("/wallets/user/{userId}/recharge-requests")
    @PreAuthorize("@access.isSelf(#userId)")
    public List<WalletRechargeRequest> getUserRequests(@PathVariable Long userId) {
        return rechargeService.getUserRequests(userId);
    }

    /**
     * Get all pending recharge requests
     * GET /api/admin/wallets/recharge-requests
     */
    @GetMapping("/admin/wallets/recharge-requests")
    public List<WalletRechargeRequest> getPendingRequests() {
        return rechargeService.getPendingRequests();
    }

    /**
     * Approve or decline a recharge request
     * POST /api/admin/wallets/recharge-requests/{id}/{action}
     * action: approve or decline
     */
    @PostMapping("/admin/wallets/recharge-requests/{id}/{action}")
    public Map<String, Object> handleRequest(@PathVariable Long id, @PathVariable String action) {
        if ("approve".equalsIgnoreCase(action)) {
            rechargeService.approve(id);
            return Map.of("success", true, "message", "Request approved and wallet updated.");
        }
        if ("decline".equalsIgnoreCase(action)) {
            rechargeService.decline(id);
            return Map.of("success", true, "message", "Request declined.");
        }
        throw new IllegalArgumentException("Invalid action.");
    }

    /**
     * Manually Top-Up User Wallet (Admin Override)
     * POST /api/admin/wallets/user/{userId}/topup
     */
    @PostMapping("/admin/wallets/user/{userId}/topup")
    public Map<String, Object> topUp(@PathVariable Long userId, @RequestBody Map<String, Object> payload) {
        BigDecimal amount = rechargeService.topUp(userId, payload.get("amount"));
        return Map.of("success", true, "message", "₹" + amount + " added to user wallet successfully.");
    }

    @ExceptionHandler(NoSuchElementException.class)
    public ResponseEntity<Map<String, Object>> notFound(NoSuchElementException e) {
        return failure(HttpStatus.NOT_FOUND, e.getMessage());
    }

    @ExceptionHandler({ IllegalArgumentException.class, IllegalStateException.class })
    public ResponseEntity<Map<String, Object>> badRequest(RuntimeException e) {
        return failure(HttpStatus.BAD_REQUEST, e.getMessage());
    }

    private static ResponseEntity<Map<String, Object>> failure(HttpStatus status, String message) {
        return ResponseEntity.status(status).body(Map.of("success", false, "message", message));
    }
}
