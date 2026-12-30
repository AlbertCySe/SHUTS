package com.highway.tolling.repository;

import java.util.Optional;
import org.springframework.data.jpa.repository.Lock;
import jakarta.persistence.LockModeType;
import com.highway.tolling.model.VehicleRequest;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface VehicleRequestRepository extends JpaRepository<VehicleRequest, Long> {
    List<VehicleRequest> findAllByOrderByCreatedAtDesc();
    List<VehicleRequest> findByUserIdOrderByCreatedAtDesc(Long userId);
    long countByStatus(VehicleRequest.RequestStatus status);

    /** Locks the row, so two admins cannot decide the same request at once. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<VehicleRequest> findWithLockById(Long id);
}
