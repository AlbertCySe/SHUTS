package com.highway.tolling.repository;

import com.highway.tolling.model.LocationTracking;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * LocationTracking Repository Interface
 * Handles database operations for LocationTracking entity
 */
@Repository
public interface LocationTrackingRepository extends JpaRepository<LocationTracking, Long> {

    List<LocationTracking> findTop20ByVehicleIdOrderByTimestampDesc(Long vehicleId);

    /**
     * Find the latest location record for a vehicle
     *
     * @param vehicleId the vehicle ID
     * @return optional latest location tracking record
     */
    Optional<LocationTracking> findFirstByVehicleIdOrderByTimestampDesc(Long vehicleId);
}
