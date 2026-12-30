package com.highway.tolling.model;

/**
 * Anomaly Type Enum
 * Types of anomalies that can be detected in IoT data
 */
public enum AnomalyType {
    INACTIVITY_ON_HIGHWAY, // Not moving on a highway for a long time
    SUDDEN_DISCONNECTION, // No more data in the middle of a trip
    SUSPICIOUS_DISTANCE, // Moved faster than any vehicle can
    INACTIVE_VEHICLE, // Deactivated or scrapped, but driving on a highway
    MISSING_DATA, // No longer raised; older rows use it
    REPEATED_PATTERN, // No longer raised; alerts count repeats themselves
    GPS_TAMPERING // Never raised so far
}
