package com.highway.tolling.repository;

import com.highway.tolling.model.RechargeStatus;
import com.highway.tolling.model.WalletRechargeRequest;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;

@Repository
public interface WalletRechargeRequestRepository extends JpaRepository<WalletRechargeRequest, Long> {

    List<WalletRechargeRequest> findByUser_UserIdOrderByRequestDateDesc(Long userId);

    List<WalletRechargeRequest> findByStatusOrderByRequestDateDesc(RechargeStatus status);

    boolean existsByUser_UserId(Long userId);

    /** Sets the outcome only if the request is still PENDING. Returns 0 if it was already processed. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("UPDATE WalletRechargeRequest r SET r.status = :status, r.processedDate = :processedDate, r.adminNotes = :notes " +
            "WHERE r.requestId = :id AND r.status = com.highway.tolling.model.RechargeStatus.PENDING")
    int processIfPending(@Param("id") Long id, @Param("status") RechargeStatus status,
            @Param("processedDate") LocalDateTime processedDate, @Param("notes") String notes);
}
