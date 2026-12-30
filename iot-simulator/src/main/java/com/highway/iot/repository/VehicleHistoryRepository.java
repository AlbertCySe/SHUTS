package com.highway.iot.repository;

import com.highway.iot.entity.VehicleHistory;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface VehicleHistoryRepository extends JpaRepository<VehicleHistory, Long> {
    List<VehicleHistory> findAllByCoreVehicleIdOrderByTimestampDesc(Long coreVehicleId);
}
