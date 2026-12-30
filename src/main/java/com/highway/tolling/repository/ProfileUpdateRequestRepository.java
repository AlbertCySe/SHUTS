package com.highway.tolling.repository;

import java.util.Optional;
import org.springframework.data.jpa.repository.Lock;
import jakarta.persistence.LockModeType;
import com.highway.tolling.model.ProfileUpdateRequest;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ProfileUpdateRequestRepository extends JpaRepository<ProfileUpdateRequest, Long> {
    List<ProfileUpdateRequest> findByUserIdOrderByCreatedAtDesc(Long userId);
    List<ProfileUpdateRequest> findAllByOrderByCreatedAtDesc();
    long countByStatus(ProfileUpdateRequest.RequestStatus status);
    List<ProfileUpdateRequest> findByStatus(ProfileUpdateRequest.RequestStatus status);

    /** Locks the row, so two admins cannot decide the same request at once. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<ProfileUpdateRequest> findWithLockById(Long id);
}
