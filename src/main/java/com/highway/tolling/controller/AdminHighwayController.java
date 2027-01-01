package com.highway.tolling.controller;

import com.highway.tolling.dto.AdminHighway;
import com.highway.tolling.service.AdminHighwayService;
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

/** Adding and deleting highways and their prices are in HighwayController. */
@RestController
public class AdminHighwayController {

    private final AdminHighwayService adminHighwayService;

    public AdminHighwayController(AdminHighwayService adminHighwayService) {
        this.adminHighwayService = adminHighwayService;
    }

    /** GET /api/admin/highways — all highways with prices, this month's kilometres and tolls, and the vehicles there now */
    @GetMapping("/api/admin/highways")
    public List<AdminHighway> getAll() {
        return adminHighwayService.getAll();
    }

    /** POST /api/admin/highways/{highwayId}/start — vehicles pay there from now on */
    @PostMapping("/api/admin/highways/{highwayId}/start")
    public Map<String, Object> start(@PathVariable Long highwayId) {
        adminHighwayService.startCharging(highwayId);
        return Map.of("success", true, "message", "The highway charges tolls from now on.");
    }

    /** POST /api/admin/highways/{highwayId}/stop — driving there is free until charging is started again */
    @PostMapping("/api/admin/highways/{highwayId}/stop")
    public Map<String, Object> stop(@PathVariable Long highwayId) {
        adminHighwayService.stopCharging(highwayId);
        return Map.of("success", true, "message", "The highway no longer charges tolls.");
    }

    @ExceptionHandler(NoSuchElementException.class)
    public ResponseEntity<Map<String, Object>> notFound(NoSuchElementException e) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("success", false, "message", e.getMessage()));
    }
}
