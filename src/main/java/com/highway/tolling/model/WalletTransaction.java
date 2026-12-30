package com.highway.tolling.model;

import jakarta.persistence.*;
import org.hibernate.annotations.Immutable;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** One movement of wallet money. Never changed or deleted: a wallet's balance is the sum of its movements. */
@Entity
@Immutable
@Table(name = "wallet_transactions", indexes = @Index(name = "idx_wallet_tx_user", columnList = "userId"))
public class WalletTransaction {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long userId;

    /** Negative when money leaves the wallet */
    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal amount;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal balanceAfter;

    // Plain text, because MySQL enum columns are not extended when a value is added here
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, columnDefinition = "varchar(20)")
    private WalletTransactionType type;

    /** What it was for, such as bill-12. Unique, so the same thing can never move money twice. */
    @Column(unique = true, length = 50)
    private String reference;

    @Column(nullable = false)
    private LocalDateTime createdAt;

    protected WalletTransaction() {
    }

    public WalletTransaction(Long userId, BigDecimal amount, BigDecimal balanceAfter,
            WalletTransactionType type, String reference) {
        this.userId = userId;
        this.amount = amount;
        this.balanceAfter = balanceAfter;
        this.type = type;
        this.reference = reference;
        this.createdAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public Long getUserId() { return userId; }
    public BigDecimal getAmount() { return amount; }
    public BigDecimal getBalanceAfter() { return balanceAfter; }
    public WalletTransactionType getType() { return type; }
    public String getReference() { return reference; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
