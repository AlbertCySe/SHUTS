package com.highway.tolling.controller;

import com.highway.tolling.dto.AdminBill;
import com.highway.tolling.scheduler.MonthlyBillingScheduler;
import com.highway.tolling.service.AdminBillService;
import com.highway.tolling.service.BillService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;

/** Everything an admin does with bills. What users do with their own is in BillController. */
@RestController
public class AdminBillController {

    private final AdminBillService adminBillService;
    private final BillService billService;
    private final MonthlyBillingScheduler billing;

    public AdminBillController(AdminBillService adminBillService, BillService billService, MonthlyBillingScheduler billing) {
        this.adminBillService = adminBillService;
        this.billService = billService;
        this.billing = billing;
    }

    public record NewBills(@NotNull(message = "Choose a month.") YearMonth month, boolean perVehicle) {
    }

    /** GET /api/admin/bills?month=2026-12 — the bills of a month; without one, of the last month */
    @GetMapping("/api/admin/bills")
    public AdminBill.OfMonth getMonth(@RequestParam(required = false) YearMonth month) {
        return adminBillService.getMonth(month);
    }

    /** GET /api/admin/users/{userId}/bills — all bills of one user */
    @GetMapping("/api/admin/users/{userId}/bills")
    public AdminBill.OfUser getOfUser(@PathVariable Long userId) {
        return adminBillService.getOfUser(userId);
    }

    /** GET /api/admin/bills/unbilled?month=2026-12 — who would get a bill, and how much */
    @GetMapping("/api/admin/bills/unbilled")
    public List<AdminBill.Unbilled> getUnbilled(@RequestParam YearMonth month) {
        return adminBillService.getUnbilled(month);
    }

    /** POST /api/admin/bills — bills all trips of a month that are not on a bill yet */
    @PostMapping("/api/admin/bills")
    public MonthlyBillingScheduler.Result create(@Valid @RequestBody NewBills form) {
        if (!form.month().isBefore(YearMonth.now())) {
            throw new IllegalStateException("A month can be billed when it is over.");
        }
        return form.perVehicle() ? billing.generateBillsForAllVehicles(form.month()) : billing.generateBillsForAllUsers(form.month());
    }

    /** POST /api/admin/bills/{billId}/collect — take the money from the wallet now */
    @PostMapping("/api/admin/bills/{billId}/collect")
    public Map<String, Object> collect(@PathVariable Long billId) {
        billService.collect(billId);
        return Map.of("success", true, "message", "The bill was paid from the wallet.");
    }

    /** POST /api/admin/bills/{billId}/remind — ask the user to pay */
    @PostMapping("/api/admin/bills/{billId}/remind")
    public Map<String, Object> remind(@PathVariable Long billId) {
        billService.remind(billId);
        return Map.of("success", true, "message", "The user was reminded.");
    }

    /** POST /api/admin/bills/{billId}/void — cancel an unpaid bill that repeats trips from another one */
    @PostMapping("/api/admin/bills/{billId}/void")
    public Map<String, Object> voidDuplicate(@PathVariable Long billId) {
        billService.voidDuplicate(billId);
        return Map.of("success", true, "message", "Bill #" + billId + " was cancelled.");
    }

    @ExceptionHandler(NoSuchElementException.class)
    public ResponseEntity<Map<String, Object>> notFound(NoSuchElementException e) {
        return failure(HttpStatus.NOT_FOUND, e);
    }

    @ExceptionHandler(IllegalStateException.class)
    public ResponseEntity<Map<String, Object>> refused(IllegalStateException e) {
        return failure(HttpStatus.BAD_REQUEST, e);
    }

    private static ResponseEntity<Map<String, Object>> failure(HttpStatus status, RuntimeException e) {
        return ResponseEntity.status(status).body(Map.of("success", false, "message", e.getMessage()));
    }
}
