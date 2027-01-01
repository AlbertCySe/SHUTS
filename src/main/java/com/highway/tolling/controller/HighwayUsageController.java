package com.highway.tolling.controller;

import org.springframework.security.access.prepost.PreAuthorize;
import com.highway.tolling.model.HighwayUsage;
import com.highway.tolling.repository.HighwayUsageRepository;
import com.highway.tolling.service.HighwayUsageAggregationService;
import com.highway.tolling.service.TripService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.YearMonth;
import java.util.List;
import java.util.Map;

/**
 * Highway Usage Controller
 * REST endpoints for querying aggregated highway usage data
 */
@RestController
@RequestMapping("/api/highway-usage")
public class HighwayUsageController {

    private final HighwayUsageAggregationService aggregationService;
    private final HighwayUsageRepository highwayUsageRepository;
    private final TripService tripService;

    public HighwayUsageController(HighwayUsageAggregationService aggregationService,
            HighwayUsageRepository highwayUsageRepository, TripService tripService) {
        this.aggregationService = aggregationService;
        this.highwayUsageRepository = highwayUsageRepository;
        this.tripService = tripService;
    }

    /**
     * Get all usage records (Diagnostic View)
     * GET /api/highway-usage
     */
    @GetMapping
    public ResponseEntity<List<HighwayUsage>> getAllUsage() {
        return ResponseEntity.ok(highwayUsageRepository.findAll());
    }



    /**
     * Get complete usage summary for a vehicle
     * GET /api/highway-usage/summary/{vehicleId}
     * 
     * Example: GET /api/highway-usage/summary/1
     * Response: {
     * "vehicleId": 1,
     * "totalDistance": 45.67,
     * "distanceByHighway": { "NH-44": 25.5, "NH-75": 20.17 },
     * "totalSessions": 8
     * }
     */
    @GetMapping("/summary/{vehicleId}")
    @PreAuthorize("@access.ownsVehicle(#vehicleId)")
    public ResponseEntity<?> getUsageSummary(@PathVariable Long vehicleId) {
        try {
            HighwayUsageAggregationService.VehicleUsageSummary summary = aggregationService
                    .getVehicleUsageSummary(vehicleId);
            return ResponseEntity.ok(summary);
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body("Error retrieving usage summary: " + e.getMessage());
        }
    }

    /**
     * Get a user's toll so far this month
     * GET /api/highway-usage/user/{userId}/current-month
     */
    @GetMapping("/user/{userId}/current-month")
    @PreAuthorize("@access.isSelf(#userId)")
    public ResponseEntity<Map<String, Object>> getCurrentMonthToll(@PathVariable Long userId) {
        return ResponseEntity.ok(aggregationService.getCurrentMonthToll(userId));
    }

    /**
     * Get a user's trips, with their place on the road and their price
     * GET /api/highway-usage/user/{userId}/trips?month=2026-12 — all trips of a month
     * GET /api/highway-usage/user/{userId}/trips?limit=10 — trips in progress, then the latest
     */
    @GetMapping("/user/{userId}/trips")
    @PreAuthorize("@access.isSelf(#userId)")
    public List<TripService.Trip> getTrips(@PathVariable Long userId,
            @RequestParam(required = false) YearMonth month, @RequestParam(defaultValue = "10") int limit) {
        return month != null ? tripService.ofMonth(userId, month) : tripService.latest(userId, limit);
    }

    /**
     * Get the months in which a user has trips, newest first
     * GET /api/highway-usage/user/{userId}/trips/months
     */
    @GetMapping("/user/{userId}/trips/months")
    @PreAuthorize("@access.isSelf(#userId)")
    public List<YearMonth> getTripMonths(@PathVariable Long userId) {
        return tripService.months(userId);
    }
}
