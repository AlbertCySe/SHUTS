package com.highway.tolling.service;

import org.springframework.stereotype.Service;

/**
 * Distance Calculator Service
 * Straight-line distance between two GPS points, using the Haversine formula
 */
@Service
public class DistanceCalculatorService {

    private static final double EARTH_RADIUS_KM = 6371.0;

    public double calculateDistance(double lat1, double lon1, double lat2, double lon2) {
        return haversineKm(lat1, lon1, lat2, lon2);
    }

    static double haversineKm(double lat1, double lon1, double lat2, double lon2) {
        double halfLat = Math.toRadians(lat2 - lat1) / 2;
        double halfLon = Math.toRadians(lon2 - lon1) / 2;
        // Square of half the chord length
        double a = Math.sin(halfLat) * Math.sin(halfLat)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                        * Math.sin(halfLon) * Math.sin(halfLon);
        return EARTH_RADIUS_KM * 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
    }
}
