package com.highway.tolling.repository;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import com.highway.tolling.model.Vehicle;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

/**
 * Vehicle Repository Interface
 * Handles database operations for Vehicle entity
 */
@Repository
public interface VehicleRepository extends JpaRepository<Vehicle, Long> {

    /**
     * Find a vehicle by its vehicle number
     * 
     * @param vehicleNumber the vehicle registration number
     * @return Optional containing the vehicle if found
     */
    Optional<Vehicle> findByVehicleNumber(String vehicleNumber);

    /**
     * Check if a vehicle exists by vehicle number
     * 
     * @param vehicleNumber the vehicle registration number
     * @return true if vehicle exists, false otherwise
     */
    boolean existsByVehicleNumber(String vehicleNumber);

    /**
     * Find all vehicles belonging to a specific user
     */
    java.util.List<Vehicle> findByUser_UserId(Long userId);

    boolean existsByVehicleIdAndUser_UserId(Long vehicleId, Long userId);

    /** Locks the vehicle until the transaction ends. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Vehicle> findWithLockByVehicleId(Long vehicleId);
}
