package com.highway.tolling.controller;

import com.highway.tolling.dto.AdminVehicle;
import com.highway.tolling.dto.AdminVehicleDetails;
import com.highway.tolling.service.AdminVehicleService;
import com.highway.tolling.service.VehicleService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;

@RestController
public class AdminVehicleController {

    private final AdminVehicleService adminVehicleService;
    private final VehicleService vehicleService;

    public AdminVehicleController(AdminVehicleService adminVehicleService, VehicleService vehicleService) {
        this.adminVehicleService = adminVehicleService;
        this.vehicleService = vehicleService;
    }

    /** GET /api/admin/vehicles — all vehicles with owner, place, alerts and requests, also new ones that wait */
    @GetMapping("/api/admin/vehicles")
    public List<AdminVehicle> getAll() {
        return adminVehicleService.getAll();
    }

    /** GET /api/admin/vehicles/{vehicleId}?trips=50 — one vehicle, with its newest trips and its kilometres by highway */
    @GetMapping("/api/admin/vehicles/{vehicleId}")
    public AdminVehicleDetails get(@PathVariable Long vehicleId, @RequestParam(defaultValue = "50") int trips) {
        return adminVehicleService.get(vehicleId, trips);
    }

    /** POST /api/admin/vehicles/{vehicleId}/pause — its trips are not charged until it is resumed */
    @PostMapping("/api/admin/vehicles/{vehicleId}/pause")
    public Map<String, Object> pause(@PathVariable Long vehicleId) {
        vehicleService.setPaused(vehicleId, true);
        return Map.of("success", true, "message", "The vehicle is paused.");
    }

    /** POST /api/admin/vehicles/{vehicleId}/resume */
    @PostMapping("/api/admin/vehicles/{vehicleId}/resume")
    public Map<String, Object> resume(@PathVariable Long vehicleId) {
        vehicleService.setPaused(vehicleId, false);
        return Map.of("success", true, "message", "The vehicle is in use again.");
    }

    @ExceptionHandler(NoSuchElementException.class)
    public ResponseEntity<Map<String, Object>> notFound(NoSuchElementException e) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("success", false, "message", e.getMessage()));
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, Object>> refused(IllegalArgumentException e) {
        return ResponseEntity.badRequest().body(Map.of("success", false, "message", e.getMessage()));
    }
}
