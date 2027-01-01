package com.highway.tolling.model;

import java.math.BigDecimal;
import jakarta.persistence.*;
import java.time.LocalDateTime;

/**
 * Wallet Recharge Request Entity
 * Represents a user's request to top-up their wallet via external payment
 */
@Entity
@Table(name = "wallet_recharge_requests")
public class WalletRechargeRequest {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long requestId;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal amount;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private RechargeStatus status;

    @Column(nullable = false)
    private java.time.LocalDateTime requestDate;

    private java.time.LocalDateTime processedDate;

    // Optional reference number simulation
    private String upiReference;

    @Column(length = 500)
    private String adminNotes;

    public WalletRechargeRequest() {
    }

    public WalletRechargeRequest(User user, BigDecimal amount, String upiReference) {
        this.user = user;
        this.amount = amount;
        this.upiReference = upiReference;
        this.status = RechargeStatus.PENDING;
        this.requestDate = LocalDateTime.now();
    }

    public Long getRequestId() {
        return requestId;
    }

    public void setRequestId(Long requestId) {
        this.requestId = requestId;
    }

    public User getUser() {
        return user;
    }

    public void setUser(User user) {
        this.user = user;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public void setAmount(BigDecimal amount) {
        this.amount = amount;
    }

    public RechargeStatus getStatus() {
        return status;
    }

    public void setStatus(RechargeStatus status) {
        this.status = status;
    }

    public LocalDateTime getRequestDate() {
        return requestDate;
    }

    public void setRequestDate(LocalDateTime requestDate) {
        this.requestDate = requestDate;
    }

    public LocalDateTime getProcessedDate() {
        return processedDate;
    }

    public void setProcessedDate(LocalDateTime processedDate) {
        this.processedDate = processedDate;
    }

    public String getUpiReference() {
        return upiReference;
    }

    public void setUpiReference(String upiReference) {
        this.upiReference = upiReference;
    }

    public String getAdminNotes() {
        return adminNotes;
    }

    public void setAdminNotes(String adminNotes) {
        this.adminNotes = adminNotes;
    }
}
