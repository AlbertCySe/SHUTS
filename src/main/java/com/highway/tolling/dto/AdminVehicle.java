package com.highway.tolling.dto;

import com.highway.tolling.model.AnomalyType;
import com.highway.tolling.model.VehicleRequest;
import com.highway.tolling.model.VehicleType;

import java.time.LocalDateTime;
import java.util.List;

/**
 * A vehicle on the admin's Vehicles page. A new one that waits for approval is listed too: it has no `vehicleId` and
 * `status` yet. `place` is where it is or last was on a highway, and empty if that is unknown.
 */
public record AdminVehicle(Long vehicleId, String vehicleNumber, VehicleType vehicleType, String status,
        String ownerName, String ownerEmail, boolean driving, LocalDateTime lastSeen, double kmThisMonth,
        Place place, List<Alert> alerts, Request request) {

    /** `km` counts from the end of the road where the vehicle's direction begins. */
    public record Place(String highwayName, double km, double roadKm) {
    }

    /** Open alerts, the latest first */
    public record Alert(Long id, AnomalyType type, String description) {
    }

    /** What the owner asked for and an admin has not answered yet. `newOwner` is only there for a sale. */
    public record Request(Long id, VehicleRequest.RequestType type, LocalDateTime since, String newOwner) {
    }
}
