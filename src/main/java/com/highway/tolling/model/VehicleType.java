package com.highway.tolling.model;

import java.util.Optional;
import java.util.stream.Stream;

/**
 * Vehicle Type Enum
 * Represents different types of vehicles in the tolling system
 */
public enum VehicleType {
    CAR,
    BIKE,
    BUS,
    TRUCK;

    /** Requests hold the type as text, and old ones were not checked. */
    public static Optional<VehicleType> find(String text) {
        return Stream.of(values()).filter(type -> text != null && type.name().equalsIgnoreCase(text.trim())).findFirst();
    }
}
