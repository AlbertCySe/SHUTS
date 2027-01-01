package com.highway.tolling.dto;

import com.highway.tolling.model.VehicleType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/** What an admin enters to add a vehicle for a user */
public record NewVehicle(@NotBlank(message = "Enter the vehicle number.") String vehicleNumber,
        @NotNull(message = "Choose the type of the vehicle.") VehicleType vehicleType) {
}
