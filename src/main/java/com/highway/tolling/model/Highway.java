package com.highway.tolling.model;

import java.time.LocalDateTime;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.math.BigDecimal;
import jakarta.persistence.*;
import org.hibernate.annotations.DynamicUpdate;

/**
 * Highway Entity
 * Represents a national highway with toll rate details.
 * Only changed columns are saved: looking up a road takes a while, and must not undo a new price made meanwhile.
 */
@Entity
@DynamicUpdate
@Table(name = "highways")
public class Highway {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long highwayId;

    @Column(nullable = false, length = 100)
    private String highwayName;

    @Column(nullable = false)
    private Double startLatitude;

    @Column(nullable = false)
    private Double startLongitude;

    @Column(nullable = false)
    private Double endLatitude;

    @Column(nullable = false)
    private Double endLongitude;

    @Column(nullable = false)
    private Double ratePerKmForCar;

    @Column(nullable = false)
    private Double ratePerKmForBike;

    @Column(nullable = false)
    private Double ratePerKmForTruck;

    /** Empty in highways from before January 2027, which charged buses like trucks. */
    @Column
    private Double ratePerKmForBus;

    /** While this is set, nobody pays for driving here. */
    @Column
    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private LocalDateTime chargingStoppedAt;

    /** When the shape of the road was stored in HighwayPath. Empty means a straight line between both ends is used. */
    @Column
    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private LocalDateTime roadUpdatedAt;

    @Column
    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private Double roadLengthKm;

    // Constructors
    public Highway() {
    }

    public Highway(String highwayName, Double startLatitude, Double startLongitude,
            Double endLatitude, Double endLongitude, Double ratePerKmForCar,
            Double ratePerKmForBike, Double ratePerKmForTruck) {
        this.highwayName = highwayName;
        this.startLatitude = startLatitude;
        this.startLongitude = startLongitude;
        this.endLatitude = endLatitude;
        this.endLongitude = endLongitude;
        this.ratePerKmForCar = ratePerKmForCar;
        this.ratePerKmForBike = ratePerKmForBike;
        this.ratePerKmForTruck = ratePerKmForTruck;
    }

    // Getters and Setters
    public Long getHighwayId() {
        return highwayId;
    }

    public void setHighwayId(Long highwayId) {
        this.highwayId = highwayId;
    }

    public String getHighwayName() {
        return highwayName;
    }

    public void setHighwayName(String highwayName) {
        this.highwayName = highwayName;
    }

    public Double getStartLatitude() {
        return startLatitude;
    }

    public void setStartLatitude(Double startLatitude) {
        this.startLatitude = startLatitude;
    }

    public Double getStartLongitude() {
        return startLongitude;
    }

    public void setStartLongitude(Double startLongitude) {
        this.startLongitude = startLongitude;
    }

    public Double getEndLatitude() {
        return endLatitude;
    }

    public void setEndLatitude(Double endLatitude) {
        this.endLatitude = endLatitude;
    }

    public Double getEndLongitude() {
        return endLongitude;
    }

    public void setEndLongitude(Double endLongitude) {
        this.endLongitude = endLongitude;
    }

    public Double getRatePerKmForCar() {
        return ratePerKmForCar;
    }

    public void setRatePerKmForCar(Double ratePerKmForCar) {
        this.ratePerKmForCar = ratePerKmForCar;
    }

    public Double getRatePerKmForBike() {
        return ratePerKmForBike;
    }

    public void setRatePerKmForBike(Double ratePerKmForBike) {
        this.ratePerKmForBike = ratePerKmForBike;
    }

    public Double getRatePerKmForTruck() {
        return ratePerKmForTruck;
    }

    public void setRatePerKmForTruck(Double ratePerKmForTruck) {
        this.ratePerKmForTruck = ratePerKmForTruck;
    }

    /** The truck rate if buses have no price of their own yet */
    public Double getRatePerKmForBus() {
        return ratePerKmForBus == null ? ratePerKmForTruck : ratePerKmForBus;
    }

    public void setRatePerKmForBus(Double ratePerKmForBus) {
        this.ratePerKmForBus = ratePerKmForBus;
    }

    public LocalDateTime getChargingStoppedAt() {
        return chargingStoppedAt;
    }

    public void setChargingStoppedAt(LocalDateTime chargingStoppedAt) {
        this.chargingStoppedAt = chargingStoppedAt;
    }

    public LocalDateTime getRoadUpdatedAt() {
        return roadUpdatedAt;
    }

    public Double getRoadLengthKm() {
        return roadLengthKm;
    }

    /** Both empty when there is no known road. */
    public void setRoad(LocalDateTime updatedAt, Double lengthKm) {
        this.roadUpdatedAt = updatedAt;
        this.roadLengthKm = lengthKm;
    }

    @Override
    public String toString() {
        return "Highway{" +
                "highwayId=" + highwayId +
                ", highwayName='" + highwayName + '\'' +
                ", startLatitude=" + startLatitude +
                ", startLongitude=" + startLongitude +
                ", endLatitude=" + endLatitude +
                ", endLongitude=" + endLongitude +
                ", ratePerKmForCar=" + ratePerKmForCar +
                ", ratePerKmForBike=" + ratePerKmForBike +
                ", ratePerKmForTruck=" + ratePerKmForTruck +
                ", ratePerKmForBus=" + getRatePerKmForBus() +
                '}';
    }

    public BigDecimal rateFor(VehicleType type) {
        return BigDecimal.valueOf(switch (type) {
            case CAR -> ratePerKmForCar;
            case BIKE -> ratePerKmForBike;
            case TRUCK -> ratePerKmForTruck;
            case BUS -> getRatePerKmForBus();
        });
    }
}
