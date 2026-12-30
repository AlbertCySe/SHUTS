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
import java.util.Optional;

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
     * Create a new highway usage session when vehicle enters a highway.
     * The session keeps today's owner and rate, whatever changes later.
     */
    public HighwayUsage createHighwaySession(Long vehicleId, Highway highway, LocalDateTime entryTimestamp,
            Double entryLatitude, Double entryLongitude) {
        return highwayUsageRepository.save(new HighwayUsage(findVehicle(vehicleId), highway, entryTimestamp,
                entryLatitude, entryLongitude));
    }

    /**
     * Get active highway session for a vehicle (if any)
     */
    public Optional<HighwayUsage> getActiveSession(Long vehicleId) {
        return highwayUsageRepository.findActiveSessionByVehicleId(vehicleId);
    }

    /**
     * Add distance to an existing highway session. If the month has changed, the vehicle was sold or the session
     * is already on a bill, the session ends at the previous location and the distance starts a new one.
     */
    @Transactional
    public void addDistanceToSession(HighwayUsage session, Highway highway, LocationTracking previousLocation,
            LocalDateTime timestamp, double distance) {
        boolean sameMonth = YearMonth.from(session.getEntryTimestamp()).equals(YearMonth.from(timestamp));
        boolean sameOwner = Objects.equals(session.getUserId(), findVehicle(session.getVehicleId()).getOwnerId());
        if (sameMonth && sameOwner && highwayUsageRepository.addDistanceIfUnbilled(session.getId(), distance) == 1) {
            return;
        }
        closeSession(session, previousLocation.getTimestamp(),
                previousLocation.getLatitude(), previousLocation.getLongitude());
        HighwayUsage next = createHighwaySession(session.getVehicleId(), highway, timestamp,
                previousLocation.getLatitude(), previousLocation.getLongitude());
        highwayUsageRepository.addDistanceIfUnbilled(next.getId(), distance);
    }

    /**
     * Close highway session when vehicle exits the highway
     */
    @Transactional
    public void closeSession(HighwayUsage session, LocalDateTime exitTimestamp,
            Double exitLatitude, Double exitLongitude) {
        highwayUsageRepository.close(session.getId(), exitTimestamp, exitLatitude, exitLongitude);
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
