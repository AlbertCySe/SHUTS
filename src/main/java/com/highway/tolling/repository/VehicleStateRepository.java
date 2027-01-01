package com.highway.tolling.repository;

import com.highway.tolling.model.VehicleState;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

public interface VehicleStateRepository extends JpaRepository<VehicleState, Long> {

    /** Vehicles in the middle of a trip that have not been heard from since then. */
    @Query("SELECT s.vehicleId FROM VehicleState s WHERE s.tripId IS NOT NULL AND s.receivedAt < :before")
    List<Long> findSilentOnTrip(@Param("before") LocalDateTime before);

    @Query("SELECT s.vehicleId FROM VehicleState s WHERE s.highwayId = :highwayId")
    List<Long> findVehiclesOn(@Param("highwayId") Long highwayId);

    List<VehicleState> findByTripIdIn(Collection<Long> tripIds);
}
