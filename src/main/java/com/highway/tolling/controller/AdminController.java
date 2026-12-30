package com.highway.tolling.controller;

import java.util.NoSuchElementException;
import com.highway.tolling.security.PasswordService;
import com.highway.tolling.model.Bill;
import com.highway.tolling.model.Wallet;
import com.highway.tolling.scheduler.MonthlyBillingScheduler;
import com.highway.tolling.service.AdminService;
import com.highway.tolling.service.WalletService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.YearMonth;
import java.util.HashMap;
import java.util.List;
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
    private final MonthlyBillingScheduler monthlyBillingScheduler;
    private final PasswordService passwordService;

    @Autowired
    public AdminController(AdminService adminService, WalletService walletService,
            MonthlyBillingScheduler monthlyBillingScheduler, PasswordService passwordService) {
        this.adminService = adminService;
        this.walletService = walletService;
        this.monthlyBillingScheduler = monthlyBillingScheduler;
        this.passwordService = passwordService;
    }

    /**
     * Get all vehicles in the system
     * GET /api/admin/vehicles
     */
    @GetMapping("/vehicles")
    public ResponseEntity<List<java.util.Map<String, Object>>> getAllVehicles() {
        List<java.util.Map<String, Object>> vehicles = adminService.getAllVehicles();
        return new ResponseEntity<>(vehicles, HttpStatus.OK);
    }

    /**
     * Get all users with negative wallet balance
     * GET /api/admin/wallets/negative
     */
    @GetMapping("/wallets/negative")
    public ResponseEntity<List<Wallet>> getWalletsWithNegativeBalance() {
        List<Wallet> wallets = adminService.getWalletsWithNegativeBalance();
        return new ResponseEntity<>(wallets, HttpStatus.OK);
    }



    /**
     * Get system statistics dashboard
     * GET /api/admin/stats
     */
    @GetMapping("/stats")
    public ResponseEntity<AdminService.AdminStats> getSystemStats() {
        AdminService.AdminStats stats = adminService.getSystemStats();
        return new ResponseEntity<>(stats, HttpStatus.OK);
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
     * Manually trigger monthly bill generation (Consolidated)
     * POST /api/admin/generate-bills
     */
    @PostMapping("/generate-bills")
    public ResponseEntity<Map<String, Object>> generateBills() {
        int count = monthlyBillingScheduler.triggerBillGeneration();
        Map<String, Object> response = new HashMap<>();
        response.put("success", true);
        response.put("message", bulkMessage(count));
        response.put("billsGenerated", count);
        return ResponseEntity.ok(response);
    }

    /**
     * Generate bill for a specific user
     * POST /api/admin/generate-bill/user/{userId}
     */
    @PostMapping("/generate-bill/user/{userId}")
    public ResponseEntity<Map<String, Object>> generateUserBill(@PathVariable Long userId) {
        YearMonth previousMonth = YearMonth.now().minusMonths(1);
        Bill bill = monthlyBillingScheduler.generateBillForUser(userId, previousMonth);
        
        Map<String, Object> response = new HashMap<>();
        if (bill != null) {
            response.put("success", true);
            response.put("message", "Bill generated successfully for User " + userId);
            response.put("billId", bill.getBillId());
            return ResponseEntity.ok(response);
        } else {
            response.put("success", false);
            response.put("message", "No bill created for User " + userId + ": no usage last month, or already billed.");
            return ResponseEntity.ok(response);
        }
    }

    /**
     * Generate bill for a specific vehicle
     * POST /api/admin/generate-bill/vehicle/{vehicleId}
     */
    @PostMapping("/generate-bill/vehicle/{vehicleId}")
    public ResponseEntity<Map<String, Object>> generateVehicleBill(@PathVariable Long vehicleId) {
        YearMonth previousMonth = YearMonth.now().minusMonths(1);
        Bill bill = monthlyBillingScheduler.generateBillForVehicle(vehicleId, previousMonth);
        
        Map<String, Object> response = new HashMap<>();
        if (bill != null) {
            response.put("success", true);
            response.put("message", "Bill generated successfully for Vehicle " + vehicleId);
            response.put("billId", bill.getBillId());
            return ResponseEntity.ok(response);
        } else {
            response.put("success", false);
            response.put("message", "No bill created for Vehicle " + vehicleId + ": no usage last month, or already billed.");
            return ResponseEntity.ok(response);
        }
    }

    /**
     * Generate individual bills for all vehicles with usage
     * POST /api/admin/generate-all-vehicle-bills
     */
    @PostMapping("/generate-all-vehicle-bills")
    public ResponseEntity<Map<String, Object>> generateAllVehicleBills() {
        int count = monthlyBillingScheduler.generateBillsForAllVehicles();
        Map<String, Object> response = new HashMap<>();
        response.put("success", true);
        response.put("message", bulkMessage(count));
        response.put("billsGenerated", count);
        return ResponseEntity.ok(response);
    }

    /**
     * Get recent bills generated in the system
     * GET /api/admin/bills/recent
     */
    @GetMapping("/bills/recent")
    public ResponseEntity<List<Bill>> getRecentBills() {
        List<Bill> recentBills = adminService.getRecentBills();
        return ResponseEntity.ok(recentBills);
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

    private static String bulkMessage(int count) {
        return count == 0
                ? "No new bills: there was no usage last month, or it is already billed."
                : count + (count == 1 ? " bill" : " bills") + " created for last month.";
    }
}
