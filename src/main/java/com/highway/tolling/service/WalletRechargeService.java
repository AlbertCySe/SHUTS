package com.highway.tolling.service;

import com.highway.tolling.model.RechargeStatus;
import com.highway.tolling.model.User;
import com.highway.tolling.model.Wallet;
import com.highway.tolling.model.WalletRechargeRequest;
import com.highway.tolling.repository.WalletRechargeRequestRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Optional;

/**
 * Wallet Recharge Service
 * Users request a recharge; the wallet changes only when an admin approves it.
 * Admins can also add money directly.
 *
 * Throws IllegalArgumentException for bad input, NoSuchElementException when something
 * does not exist, and IllegalStateException when a request was already processed.
 */
@Service
public class WalletRechargeService {

    static final BigDecimal MAX_AMOUNT = new BigDecimal("100000");

    private final WalletRechargeRequestRepository rechargeRepository;
    private final WalletService walletService;
    private final UserService userService;

    public WalletRechargeService(WalletRechargeRequestRepository rechargeRepository,
            WalletService walletService, UserService userService) {
        this.rechargeRepository = rechargeRepository;
        this.walletService = walletService;
        this.userService = userService;
    }

    @Transactional
    public WalletRechargeRequest requestRecharge(Long userId, Object amount) {
        User user = userService.getUserById(userId)
                .orElseThrow(() -> new NoSuchElementException("User not found"));
        String upiReference = "UPI" + System.currentTimeMillis();
        return rechargeRepository.save(new WalletRechargeRequest(user, parseAmount(amount), upiReference));
    }

    public List<WalletRechargeRequest> getUserRequests(Long userId) {
        return rechargeRepository.findByUser_UserIdOrderByRequestDateDesc(userId);
    }

    public List<WalletRechargeRequest> getPendingRequests() {
        return rechargeRepository.findByStatusOrderByRequestDateAsc(RechargeStatus.PENDING);
    }

    @Transactional
    public void approve(Long requestId) {
        WalletRechargeRequest request = process(requestId, RechargeStatus.APPROVED);
        User user = request.getUser();

        Optional<Wallet> wallet = walletService.getWalletByUserId(user.getUserId());
        if (wallet.isPresent()) {
            walletService.addBalance(wallet.get().getWalletId(), request.getAmount());
        } else {
            // Registration does not create a wallet, so the first recharge may have to
            walletService.createWallet(user, request.getAmount(), 0.0);
        }
    }

    @Transactional
    public void decline(Long requestId) {
        process(requestId, RechargeStatus.REJECTED);
    }

    /** Adds money without a request. Returns the amount added. */
    @Transactional
    public double topUp(Long userId, Object amount) {
        double value = parseAmount(amount);
        Wallet wallet = walletService.getWalletByUserId(userId)
                .orElseThrow(() -> new NoSuchElementException("Wallet not found for user."));
        walletService.addBalance(wallet.getWalletId(), value);
        return value;
    }

    /** Moves a request out of PENDING. Only one caller can succeed, even if two act at once. */
    private WalletRechargeRequest process(Long requestId, RechargeStatus newStatus) {
        WalletRechargeRequest request = rechargeRepository.findById(requestId)
                .orElseThrow(() -> new NoSuchElementException("Request not found."));
        if (rechargeRepository.processIfPending(requestId, newStatus, LocalDateTime.now()) == 0) {
            throw new IllegalStateException("Request is already processed.");
        }
        return request;
    }

    /** The frontend sends the amount as a number or as text, so both are accepted. */
    private static double parseAmount(Object raw) {
        BigDecimal amount;
        try {
            amount = new BigDecimal(String.valueOf(raw).trim());
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Enter a valid amount.");
        }
        if (amount.signum() <= 0) {
            throw new IllegalArgumentException("Amount must be more than zero.");
        }
        if (amount.compareTo(MAX_AMOUNT) > 0) {
            throw new IllegalArgumentException("Amount cannot be more than ₹1,00,000.");
        }
        if (amount.stripTrailingZeros().scale() > 2) {
            throw new IllegalArgumentException("Amount can have at most 2 decimal places.");
        }
        return amount.doubleValue();
    }
}
