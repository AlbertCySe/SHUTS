package com.highway.tolling.controller;

import com.highway.tolling.model.Bill;
import com.highway.tolling.repository.BillRepository;
import com.highway.tolling.service.BillService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;

/**
 * Bill Controller
 * Handles bill lookup, payment and duplicates
 */
@RestController
@RequestMapping("/api")
public class BillController {

    private final BillRepository billRepository;
    private final BillService billService;

    public BillController(BillRepository billRepository, BillService billService) {
        this.billRepository = billRepository;
        this.billService = billService;
    }

    /** GET /api/bills — every bill (admin) */
    @GetMapping("/bills")
    public List<Bill> getAllBills() {
        return billRepository.findAll();
    }

    /** GET /api/bills/user/{userId} */
    @GetMapping("/bills/user/{userId}")
    @PreAuthorize("@access.isSelf(#userId)")
    public List<Bill> getBillsByUserId(@PathVariable Long userId) {
        return billRepository.findByUserId(userId);
    }

    /** POST /api/bills/{billId}/pay — pay from the wallet */
    @PostMapping("/bills/{billId}/pay")
    @PreAuthorize("@access.ownsBill(#billId)")
    public Map<String, Object> payBill(@PathVariable Long billId) {
        billService.pay(billId);
        return Map.of("success", true, "message", "Bill paid successfully!");
    }

    /** GET /api/admin/bills/duplicates — unpaid bills that repeat trips from another bill */
    @GetMapping("/admin/bills/duplicates")
    public List<Bill> getDuplicates() {
        return billService.getDuplicates();
    }

    /** POST /api/admin/bills/{billId}/remind — ask the user to pay */
    @PostMapping("/admin/bills/{billId}/remind")
    public Map<String, Object> remind(@PathVariable Long billId) {
        billService.remind(billId);
        return Map.of("success", true, "message", "The user was reminded.");
    }

    /** POST /api/admin/bills/{billId}/void — cancel one of those */
    @PostMapping("/admin/bills/{billId}/void")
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
