package com.highway.tolling.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.highway.tolling.model.AnomalyType;
import com.highway.tolling.model.VehicleRequest;
import com.highway.tolling.model.VehicleType;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Something that waits for an admin. `id` is the one the endpoints for this kind expect, `userName` is the person
 * it is about (empty if the account is gone), and the fields of `details` depend on the kind.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record AdminRequest(Kind kind, Long id, LocalDateTime since, String userName, Object details) {

    /** The details of a PROFILE are the ProfileUpdateRequest itself. */
    public enum Kind { RECHARGE, VEHICLE, PROFILE, ALERT, PAYMENT }

    public record Recharge(BigDecimal amount, String upiReference, BigDecimal balance) {
    }

    /** `notBilled` is what the seller still has to pay. `vehicles` is how many the person has when adding one. */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record VehicleChange(VehicleRequest.RequestType type, String vehicleNumber, VehicleType vehicleType,
            String newNumber, String newType, String reason, Long vehicles, String newOwner, BigDecimal notBilled) {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Alert(AnomalyType type, String vehicleNumber, String description, int occurrences,
            LocalDateTime firstSeen) {
    }

    /** A bill the wallet could not pay, or that is overdue */
    public record Payment(BigDecimal amount, String month, LocalDate dueDate, boolean overdue, BigDecimal balance) {
    }
}
