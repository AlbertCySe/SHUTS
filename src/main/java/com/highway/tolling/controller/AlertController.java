package com.highway.tolling.controller;

import com.highway.tolling.model.DataAnomaly;
import com.highway.tolling.service.AlertService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;

/**
 * Alert Controller
 * GPS problems for an admin to review
 */
@RestController
@RequestMapping("/api/admin/alerts")
public class AlertController {

    private final AlertService alertService;

    public AlertController(AlertService alertService) {
        this.alertService = alertService;
    }

    /** GET /api/admin/alerts — open alerts, latest first */
    @GetMapping
    public List<DataAnomaly> getOpen() {
        return alertService.getOpen();
    }

    /** POST /api/admin/alerts/{id}/review — close one */
    @PostMapping("/{id}/review")
    public Map<String, Object> review(@PathVariable Long id) {
        alertService.review(id);
        return Map.of("success", true, "message", "Alert closed.");
    }

    /** POST /api/admin/alerts/review-all */
    @PostMapping("/review-all")
    public Map<String, Object> reviewAll() {
        return Map.of("success", true, "message", alertService.reviewAll() + " alerts closed.");
    }

    @ExceptionHandler(NoSuchElementException.class)
    public ResponseEntity<Map<String, Object>> notFound(NoSuchElementException e) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("success", false, "message", e.getMessage()));
    }
}
