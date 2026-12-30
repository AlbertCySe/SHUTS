package com.highway.tolling.service;

import com.highway.tolling.model.HighwayUsage;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.YearMonth;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Highway Usage Aggregation Service
 * Provides methods to aggregate highway usage data for statistics and billing
 */
@Service
public class HighwayUsageAggregationService {

    private final HighwayUsageService highwayUsageService;
    private final HighwayService highwayService;

    @Autowired
    public HighwayUsageAggregationService(HighwayUsageService highwayUsageService,
            HighwayService highwayService) {
        this.highwayUsageService = highwayUsageService;
        this.highwayService = highwayService;
    }

    /**
     * Get complete usage summary for a vehicle.
     * Used by HighwayUsageController.
     */
    public VehicleUsageSummary getVehicleUsageSummary(Long vehicleId) {
        List<HighwayUsage> usageList = highwayUsageService.getVehicleHighwayUsage(vehicleId);
        double totalDistance = 0.0;
        Map<String, Double> distanceByHighway = new HashMap<>();

        for (HighwayUsage usage : usageList) {
            totalDistance += usage.getDistanceTraveled();
            final Double dist = usage.getDistanceTraveled();
            highwayService.getHighwayById(usage.getHighwayId()).ifPresent(h -> {
                distanceByHighway.merge(h.getHighwayName(), dist, Double::sum);
            });
        }

        return new VehicleUsageSummary(vehicleId, totalDistance, distanceByHighway, usageList.size());
    }

    /**
     * This month's trips so far. They are billed next month.
     */
    public Map<String, Object> getCurrentMonthToll(Long userId) {
        YearMonth month = YearMonth.now();
        List<HighwayUsage> trips = highwayUsageService.getMonthlyUsageForUser(userId, month);
        return Map.of(
                "month", month.toString(),
                "totalDistance", trips.stream().mapToDouble(HighwayUsage::getDistanceTraveled).sum(),
                "totalAmount", BillService.totalToll(trips));
    }

    /**
     * Inner class for vehicle usage summary response (used by HighwayUsageController).
     */
    public static class VehicleUsageSummary {
        private Long vehicleId;
        private double totalDistance;
        private Map<String, Double> distanceByHighway;
        private int totalSessions;

        public VehicleUsageSummary(Long vehicleId, double totalDistance,
                Map<String, Double> distanceByHighway, int totalSessions) {
            this.vehicleId = vehicleId;
            this.totalDistance = totalDistance;
            this.distanceByHighway = distanceByHighway;
            this.totalSessions = totalSessions;
        }

        public Long getVehicleId() { return vehicleId; }
        public double getTotalDistance() { return totalDistance; }
        public Map<String, Double> getDistanceByHighway() { return distanceByHighway; }
        public int getTotalSessions() { return totalSessions; }
    }
}
