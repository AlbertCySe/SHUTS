package com.highway.tolling.service;

import com.highway.tolling.model.Highway;
import com.highway.tolling.model.LocationTracking;
import com.highway.tolling.model.Vehicle;
import com.highway.tolling.repository.VehicleRepository;
import org.springframework.transaction.annotation.Transactional;
import com.highway.tolling.model.HighwayUsage;
import com.highway.tolling.repository.HighwayUsageRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.List;
import java.util.Objects;

/**
 * HighwayUsage Service
 * Manages highway usage sessions and distance accumulation
 */
@Service
public class HighwayUsageService {

    private final HighwayUsageRepository highwayUsageRepository;
    private final VehicleRepository vehicleRepository;

    @Autowired
    public HighwayUsageService(HighwayUsageRepository highwayUsageRepository, VehicleRepository vehicleRepository) {
        this.highwayUsageRepository = highwayUsageRepository;
        this.vehicleRepository = vehicleRepository;
    }

    /**
     * Start a trip. It keeps the owner and rate of this moment, whatever changes later.
     *
     * @return the id of the trip
     */
    @Transactional
    public Long startTrip(Vehicle vehicle, Highway highway, LocalDateTime entryTimestamp,
            Double entryLatitude, Double entryLongitude, double distance) {
        HighwayUsage trip = new HighwayUsage(vehicle, highway, entryTimestamp, entryLatitude, entryLongitude);
        trip.setDistanceTraveled(distance);
        return highwayUsageRepository.save(trip).getId();
    }

    /**
     * Add distance to a trip. If the month has changed, the vehicle was sold or the trip is already on a bill,
     * the trip ends at the previous location and the distance starts a new one.
     *
     * @return the id of the trip that is now open
     */
    @Transactional
    public Long addDistance(Long tripId, Highway highway, LocationTracking previousLocation,
            LocalDateTime timestamp, double distance) {
        HighwayUsage trip = highwayUsageRepository.findById(tripId).orElseThrow();
        Vehicle vehicle = findVehicle(trip.getVehicleId());
        boolean sameMonth = YearMonth.from(trip.getEntryTimestamp()).equals(YearMonth.from(timestamp));
        boolean sameOwner = Objects.equals(trip.getUserId(), vehicle.getOwnerId());
        if (sameMonth && sameOwner && highwayUsageRepository.addDistanceIfUnbilled(tripId, distance) == 1) {
            return tripId;
        }
        closeTrip(tripId, previousLocation.getTimestamp(),
                previousLocation.getLatitude(), previousLocation.getLongitude());
        return startTrip(vehicle, highway, timestamp,
                previousLocation.getLatitude(), previousLocation.getLongitude(), distance);
    }

    @Transactional
    public void closeTrip(Long tripId, LocalDateTime exitTimestamp, Double exitLatitude, Double exitLongitude) {
        highwayUsageRepository.close(tripId, exitTimestamp, exitLatitude, exitLongitude);
    }

    private Vehicle findVehicle(Long vehicleId) {
        return vehicleRepository.findById(vehicleId)
                .orElseThrow(() -> new RuntimeException("Vehicle not found: " + vehicleId));
    }

    /**
     * Get all highway usage records for a vehicle
     */
    public List<HighwayUsage> getVehicleHighwayUsage(Long vehicleId) {
        return highwayUsageRepository.findByVehicleIdOrderByEntryTimestampDesc(vehicleId);
    }

    /**
     * Get total distance traveled by a vehicle across all highways
     */
    public Double getTotalDistanceByVehicle(Long vehicleId) {
        return highwayUsageRepository.getTotalDistanceByVehicleId(vehicleId);
    }

    /**
     * Get total distance traveled by a vehicle on a specific highway
     */
    public Double getTotalDistanceByVehicleAndHighway(Long vehicleId, Long highwayId) {
        return highwayUsageRepository.getTotalDistanceByVehicleAndHighway(vehicleId, highwayId);
    }

    /**
     * Get all trips a user made in a specific month, including with vehicles they have sold since
     */
    public List<HighwayUsage> getMonthlyUsageForUser(Long userId, YearMonth month) {
        return highwayUsageRepository.findByUserAndPeriod(userId,
                month.atDay(1).atStartOfDay(), month.plusMonths(1).atDay(1).atStartOfDay());
    }
}
