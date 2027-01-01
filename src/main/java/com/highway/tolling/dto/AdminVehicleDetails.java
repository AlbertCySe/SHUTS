package com.highway.tolling.dto;

import com.highway.tolling.service.TripService;

import java.math.BigDecimal;
import java.util.List;

/**
 * The admin's page about one vehicle. `trips` holds the newest ones; `highways` counts all trips, most kilometres first.
 * `speedKmH` is only known while the vehicle is driving. `lastTrip` is empty if there are no trips.
 */
public record AdminVehicleDetails(AdminVehicle vehicle, Double speedKmH, BigDecimal tollThisMonth,
        List<TripService.Trip> trips, List<OnHighway> highways, TripService.Route lastTrip) {

    public record OnHighway(String highwayName, double km, long trips) {
    }
}
