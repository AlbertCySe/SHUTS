package com.highway.tolling.repository;

import com.highway.tolling.model.Bill;
import com.highway.tolling.model.BillStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/**
 * Bill Repository Interface
 * Handles database operations for Bill entity
 */
@Repository
public interface BillRepository extends JpaRepository<Bill, Long> {

    String NO_TRIPS = "NOT EXISTS (SELECT 1 FROM HighwayUsage u WHERE u.billId = b.billId)";

    List<Bill> findByUserId(Long userId);

    List<Bill> findByStatus(BillStatus status);

    boolean existsByUserId(Long userId);

    boolean existsByBillIdAndUserId(Long billId, Long userId);

    /** Locks the bill until the transaction ends. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Bill> findWithLockByBillId(Long billId);

    /** Bills due for their one automatic payment. Duplicates are left out until an admin has checked them. */
    @Query("SELECT b.billId FROM Bill b WHERE b.status = com.highway.tolling.model.BillStatus.PENDING "
            + "AND b.autoDeductAttempted = false AND b.createdAt < :createdBefore AND NOT " + NO_TRIPS + " ORDER BY b.billId")
    List<Long> findIdsToDeduct(@Param("createdBefore") LocalDateTime createdBefore);

    @Query("SELECT b FROM Bill b WHERE b.status IN (com.highway.tolling.model.BillStatus.PENDING, "
            + "com.highway.tolling.model.BillStatus.OVERDUE) AND " + NO_TRIPS + " ORDER BY b.billId")
    List<Bill> findUnpaidWithoutTrips();

    @Modifying
    @Query("UPDATE Bill b SET b.status = com.highway.tolling.model.BillStatus.OVERDUE "
            + "WHERE b.status = com.highway.tolling.model.BillStatus.PENDING AND b.dueDate < :today")
    int markOverdue(@Param("today") LocalDate today);
}
