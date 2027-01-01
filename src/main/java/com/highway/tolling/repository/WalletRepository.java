package com.highway.tolling.repository;

import org.springframework.data.jpa.repository.Lock;
import jakarta.persistence.LockModeType;
import com.highway.tolling.model.Wallet;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

/**
 * Wallet Repository Interface
 * Handles database operations for Wallet entity
 */
@Repository
public interface WalletRepository extends JpaRepository<Wallet, Long> {

    /**
     * Find a wallet by user ID
     * 
     * @param userId the user ID
     * @return Optional containing the wallet if found
     */
    Optional<Wallet> findByUser_UserId(Long userId);

    /**
     * Check if a wallet exists for a user
     * 
     * @param userId the user ID
     * @return true if wallet exists, false otherwise
     */
    boolean existsByUser_UserId(Long userId);

    List<Wallet> findByUser_UserIdIn(Collection<Long> userIds);

    /** Locks the wallet until the transaction ends. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Wallet> findWithLockByUser_UserId(Long userId);
}
