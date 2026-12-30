package com.highway.tolling.repository;

import com.highway.tolling.model.PasswordToken;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface PasswordTokenRepository extends JpaRepository<PasswordToken, Long> {

    Optional<PasswordToken> findByTokenHash(String tokenHash);

    /** Returns how many were deleted, so that only one caller can use up a token. */
    @Modifying
    @Query("DELETE FROM PasswordToken t WHERE t.userId = :userId")
    int deleteAllForUser(@Param("userId") Long userId);
}
