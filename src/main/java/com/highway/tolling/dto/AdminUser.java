package com.highway.tolling.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.highway.tolling.model.VehicleRequest;
import com.highway.tolling.model.VehicleType;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/** One user on the admin's Users page. `unpaid` are the bills still to pay, oldest month first. */
public record AdminUser(Long userId, String name, String email, String phoneNumber, LocalDateTime createdAt,
        boolean blocked, boolean hasPassword, BigDecimal balance, List<OwnVehicle> vehicles, List<UnpaidBill> unpaid) {

    /** `requested` is the change that waits for an admin. A new vehicle that waits (ADD) has no id and status yet. */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record OwnVehicle(Long vehicleId, String number, VehicleType type, String status, boolean driving,
            boolean gpsProblem, VehicleRequest.RequestType requested) {
    }

    public record UnpaidBill(String month, BigDecimal amount, boolean overdue) {
    }
}
