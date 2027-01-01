package com.highway.tolling.dto;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import jakarta.validation.ReportAsSingleViolation;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.math.BigDecimal;

/** What an admin enters about a highway. The names are those of the Highway entity. */
public final class HighwayForms {

    private HighwayForms() {
    }

    /** A price per kilometre */
    @NotNull
    @DecimalMin("0.01")
    @DecimalMax("1000")
    @Digits(integer = 4, fraction = 2)
    @ReportAsSingleViolation
    @Constraint(validatedBy = {})
    @Retention(RetentionPolicy.RUNTIME)
    public @interface Price {
        String message() default "Enter every price as a number from 0.01 to 1000, like 2.50.";

        Class<?>[] groups() default {};

        Class<? extends Payload>[] payload() default {};
    }

    /** The service checks the two points. */
    public record NewHighway(
            @NotBlank(message = "Enter the name of the highway.")
            @Size(max = 100, message = "The name can have up to 100 characters.") String highwayName,
            Double startLatitude, Double startLongitude, Double endLatitude, Double endLongitude,
            @Price BigDecimal ratePerKmForCar, @Price BigDecimal ratePerKmForBike,
            @Price BigDecimal ratePerKmForTruck, @Price BigDecimal ratePerKmForBus) {

        public Prices prices() {
            return new Prices(ratePerKmForCar, ratePerKmForBike, ratePerKmForTruck, ratePerKmForBus);
        }
    }

    public record Prices(@Price BigDecimal ratePerKmForCar, @Price BigDecimal ratePerKmForBike,
            @Price BigDecimal ratePerKmForTruck, @Price BigDecimal ratePerKmForBus) {
    }
}
