package com.highway.tolling.service;

import com.highway.tolling.model.HighwayUsage;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.YearMonth;
import java.util.List;
import java.util.Map;

/**
 * Highway Usage Aggregation Service
 * Provides methods to aggregate highway usage data for statistics and billing
 */
@Service
public class HighwayUsageAggregationService {

    private final HighwayUsageService highwayUsageService;

    @Autowired
    public HighwayUsageAggregationService(HighwayUsageService highwayUsageService) {
        this.highwayUsageService = highwayUsageService;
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
}
