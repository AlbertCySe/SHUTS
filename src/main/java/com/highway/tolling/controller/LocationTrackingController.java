package com.highway.tolling.controller;

import com.highway.tolling.model.LocationTracking;
import com.highway.tolling.repository.LocationTrackingRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Location Tracking Controller
 * Provides endpoints for location history retrieval
 */
@RestController
@RequestMapping("/api/locations")
public class LocationTrackingController {

    private final LocationTrackingRepository locationTrackingRepository;

    @Autowired
    public LocationTrackingController(LocationTrackingRepository locationTrackingRepository) {
        this.locationTrackingRepository = locationTrackingRepository;
    }

    /**
     * Get recent location records (Diagnostic View)
     * GET /api/locations
     * Limited to 200 records for performance
     */
    @GetMapping
    public ResponseEntity<List<LocationTracking>> getRecentLocations() {
        return ResponseEntity.ok(locationTrackingRepository.findAll(
                PageRequest.of(0, 200, Sort.by(Sort.Direction.DESC, "id"))).getContent());
    }
}
