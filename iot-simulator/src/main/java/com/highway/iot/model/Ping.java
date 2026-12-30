package com.highway.iot.model;

/** One GPS message, as the main backend expects it. */
public record Ping(long vehicleId, double latitude, double longitude, String timestamp, double speedKmH,
        String status, String routeName) {
}
