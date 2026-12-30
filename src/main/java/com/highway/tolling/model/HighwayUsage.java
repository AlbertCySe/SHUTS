package com.highway.tolling.model;

import java.math.BigDecimal;
import jakarta.persistence.*;
import java.time.LocalDateTime;

/**
 * HighwayUsage Entity
 * Tracks individual highway usage sessions for vehicles
 * Records entry/exit points and accumulated distance
 */
@Entity
@Table(name = "highway_usage", indexes = {
        @Index(name = "idx_usage_user", columnList = "userId, entryTimestamp"),
        @Index(name = "idx_usage_vehicle", columnList = "vehicleId, entryTimestamp"),
        @Index(name = "idx_usage_bill", columnList = "billId") })
public class HighwayUsage {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long vehicleId;

    @Column(nullable = false)
    private Long highwayId;

    @Column(nullable = false)
    private Double distanceTraveled; // in kilometers

    @Column(nullable = false)
    private LocalDateTime entryTimestamp;

    @Column
    private LocalDateTime exitTimestamp; // null if session is active

    @Column(nullable = false)
    private Double entryLatitude;

    @Column(nullable = false)
    private Double entryLongitude;

    @Column
    private Double exitLatitude;

    @Column
    private Double exitLongitude;

    /** Who owned the vehicle at the time, and so who pays. */
    @Column
    private Long userId;

    /** Price when the trip began. Later price changes do not affect it. */
    @Column(precision = 10, scale = 4)
    private BigDecimal ratePerKm;

    /** The bill that charged this trip. Set only by the claim queries, so saving a trip cannot undo it. */
    @Column(updatable = false)
    private Long billId;

    // Constructors
    public HighwayUsage() {
        this.distanceTraveled = 0.0;
    }

    public HighwayUsage(Vehicle vehicle, Highway highway, LocalDateTime entryTimestamp,
            Double entryLatitude, Double entryLongitude) {
        this.vehicleId = vehicle.getVehicleId();
        this.userId = vehicle.getOwnerId();
        this.highwayId = highway.getHighwayId();
        this.ratePerKm = highway.rateFor(vehicle.getVehicleType());
        this.entryTimestamp = entryTimestamp;
        this.entryLatitude = entryLatitude;
        this.entryLongitude = entryLongitude;
        this.distanceTraveled = 0.0;
    }

    // Getters and Setters
    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getVehicleId() {
        return vehicleId;
    }

    public void setVehicleId(Long vehicleId) {
        this.vehicleId = vehicleId;
    }

    public Long getHighwayId() {
        return highwayId;
    }

    public void setHighwayId(Long highwayId) {
        this.highwayId = highwayId;
    }

    public Double getDistanceTraveled() {
        return distanceTraveled;
    }

    public void setDistanceTraveled(Double distanceTraveled) {
        this.distanceTraveled = distanceTraveled;
    }

    public LocalDateTime getEntryTimestamp() {
        return entryTimestamp;
    }

    public void setEntryTimestamp(LocalDateTime entryTimestamp) {
        this.entryTimestamp = entryTimestamp;
    }

    public LocalDateTime getExitTimestamp() {
        return exitTimestamp;
    }

    public void setExitTimestamp(LocalDateTime exitTimestamp) {
        this.exitTimestamp = exitTimestamp;
    }

    public Double getEntryLatitude() {
        return entryLatitude;
    }

    public void setEntryLatitude(Double entryLatitude) {
        this.entryLatitude = entryLatitude;
    }

    public Double getEntryLongitude() {
        return entryLongitude;
    }

    public void setEntryLongitude(Double entryLongitude) {
        this.entryLongitude = entryLongitude;
    }

    public Double getExitLatitude() {
        return exitLatitude;
    }

    public void setExitLatitude(Double exitLatitude) {
        this.exitLatitude = exitLatitude;
    }

    public Double getExitLongitude() {
        return exitLongitude;
    }

    public void setExitLongitude(Double exitLongitude) {
        this.exitLongitude = exitLongitude;
    }

    /**
     * Check if this highway session is still active (no exit timestamp)
     */
    public boolean isActive() {
        return exitTimestamp == null;
    }

    /**
     * Add distance to the current session
     */
    public Long getUserId() {
        return userId;
    }

    public BigDecimal getRatePerKm() {
        return ratePerKm;
    }

    public Long getBillId() {
        return billId;
    }

    /** Not rounded. Round the total of a bill, not each trip. */
    public BigDecimal toll() {
        return ratePerKm == null ? BigDecimal.ZERO : ratePerKm.multiply(BigDecimal.valueOf(distanceTraveled));
    }

    @Override
    public String toString() {
        return "HighwayUsage{" +
                "id=" + id +
                ", vehicleId=" + vehicleId +
                ", highwayId=" + highwayId +
                ", distanceTraveled=" + distanceTraveled + " km" +
                ", entryTimestamp=" + entryTimestamp +
                ", exitTimestamp=" + exitTimestamp +
                ", entryLatitude=" + entryLatitude +
                ", entryLongitude=" + entryLongitude +
                ", exitLatitude=" + exitLatitude +
                ", exitLongitude=" + exitLongitude +
                ", active=" + isActive() +
                '}';
    }
}
