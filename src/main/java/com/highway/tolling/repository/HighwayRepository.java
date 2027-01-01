package com.highway.tolling.repository;

import com.highway.tolling.model.Highway;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * Highway Repository Interface
 * Handles database operations for Highway entity
 */
@Repository
public interface HighwayRepository extends JpaRepository<Highway, Long> {

    /**
     * Find a highway by its name
     * 
     * @param highwayName the highway name
     * @return Optional containing the highway if found
     */
    Optional<Highway> findByHighwayName(String highwayName);

    boolean existsByHighwayNameIgnoreCase(String highwayName);

    /** Highways that charge tolls now */
    List<Highway> findByChargingStoppedAtIsNull();
}
