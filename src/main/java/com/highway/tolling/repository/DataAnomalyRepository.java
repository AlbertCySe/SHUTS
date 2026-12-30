package com.highway.tolling.repository;

import com.highway.tolling.model.AnomalyType;
import com.highway.tolling.model.DataAnomaly;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/**
 * DataAnomaly Repository
 * Data access layer for alerts. An alert is open until it has a review time.
 */
@Repository
public interface DataAnomalyRepository extends JpaRepository<DataAnomaly, Long> {

    Optional<DataAnomaly> findFirstByVehicleIdAndAnomalyTypeAndReviewedAtIsNullOrderByIdDesc(
            Long vehicleId, AnomalyType anomalyType);

    List<DataAnomaly> findTop200ByReviewedAtIsNullOrderByLastSeenAtDesc();

    @Modifying
    @Query("UPDATE DataAnomaly a SET a.reviewedAt = :now WHERE a.reviewedAt IS NULL")
    int reviewAll(@Param("now") LocalDateTime now);
}
