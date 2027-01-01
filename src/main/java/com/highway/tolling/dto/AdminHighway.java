package com.highway.tolling.dto;

import com.highway.tolling.model.VehicleType;

import java.math.BigDecimal;
import java.util.List;

/**
 * A highway on the admin's Highways page. Without `roadKnown`, the length is that of a straight line between its ends.
 * `used` means that it has trips, so it cannot be deleted.
 */
public record AdminHighway(Long highwayId, String highwayName, double lengthKm, boolean roadKnown, boolean charging,
        double ratePerKmForCar, double ratePerKmForBike, double ratePerKmForTruck, double ratePerKmForBus,
        double kmThisMonth, BigDecimal tollsThisMonth, boolean used, List<OnIt> vehicles) {

    /** A vehicle on a trip there now. `km` counts from the start of the road, and `back` means it drives towards the start. */
    public record OnIt(Long vehicleId, VehicleType vehicleType, double km, boolean back) {
    }
}
