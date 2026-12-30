package com.highway.tolling.model;

import jakarta.persistence.*;

import java.time.LocalDateTime;

/** Where a vehicle was last seen and what it was doing, so that a new ping needs no history. */
@Entity
@Table(name = "vehicle_state", indexes = @Index(name = "idx_state_trip", columnList = "tripId, receivedAt"))
public class VehicleState {

    @Id
    private Long vehicleId;

    private LocalDateTime lastPingAt;
    private Double lastLatitude;
    private Double lastLongitude;
    /** When the last ping arrived, by our own clock. */
    private LocalDateTime receivedAt;

    /** The highway the vehicle is on. The fields below only have a meaning while this is set. */
    private Long highwayId;
    /** Pings in a row that were a little off the road. */
    private int offPings;

    /** The place up to which distance has been counted. */
    private LocalDateTime countedAt;
    private Double countedLatitude;
    private Double countedLongitude;

    /** Where it entered. A trip is only created after some distance, so that crossing a highway costs nothing. */
    private LocalDateTime entryAt;
    private Double entryLatitude;
    private Double entryLongitude;
    private double kmBeforeTrip;
    private Long tripId;

    protected VehicleState() {
    }

    public VehicleState(Long vehicleId) {
        this.vehicleId = vehicleId;
    }

    public void seen(LocationTracking ping) {
        lastPingAt = ping.getTimestamp();
        lastLatitude = ping.getLatitude();
        lastLongitude = ping.getLongitude();
        receivedAt = LocalDateTime.now();
    }

    public void enter(Long highwayId, LocationTracking ping) {
        this.highwayId = highwayId;
        offPings = 0;
        countedTo(ping);
        startAgainFromHere();
    }

    /** Still on the highway, but the next distance belongs to a new trip. */
    public void startAgainFromHere() {
        entryAt = countedAt;
        entryLatitude = countedLatitude;
        entryLongitude = countedLongitude;
        kmBeforeTrip = 0;
        tripId = null;
    }

    public void countedTo(LocationTracking ping) {
        countedAt = ping.getTimestamp();
        countedLatitude = ping.getLatitude();
        countedLongitude = ping.getLongitude();
    }

    public void leave() {
        highwayId = null;
        tripId = null;
    }

    public Long getVehicleId() { return vehicleId; }
    public LocalDateTime getLastPingAt() { return lastPingAt; }
    public Double getLastLatitude() { return lastLatitude; }
    public Double getLastLongitude() { return lastLongitude; }
    public LocalDateTime getReceivedAt() { return receivedAt; }
    public void setReceivedAt(LocalDateTime receivedAt) { this.receivedAt = receivedAt; }
    public Long getHighwayId() { return highwayId; }
    public int getOffPings() { return offPings; }
    public void setOffPings(int offPings) { this.offPings = offPings; }
    public LocalDateTime getCountedAt() { return countedAt; }
    public Double getCountedLatitude() { return countedLatitude; }
    public Double getCountedLongitude() { return countedLongitude; }
    public LocalDateTime getEntryAt() { return entryAt; }
    public Double getEntryLatitude() { return entryLatitude; }
    public Double getEntryLongitude() { return entryLongitude; }
    public double getKmBeforeTrip() { return kmBeforeTrip; }
    public void setKmBeforeTrip(double kmBeforeTrip) { this.kmBeforeTrip = kmBeforeTrip; }
    public Long getTripId() { return tripId; }
    public void setTripId(Long tripId) { this.tripId = tripId; }
}
