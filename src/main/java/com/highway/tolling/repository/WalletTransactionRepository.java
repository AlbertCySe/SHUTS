package com.highway.tolling.repository;

import com.highway.tolling.model.WalletTransaction;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface WalletTransactionRepository extends JpaRepository<WalletTransaction, Long> {

    List<WalletTransaction> findTop100ByUserIdOrderByIdDesc(Long userId);

    boolean existsByUserId(Long userId);

    List<WalletTransaction> findByReferenceIn(List<String> references);
}
