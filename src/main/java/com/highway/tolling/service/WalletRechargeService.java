package com.highway.tolling.service;

import com.highway.tolling.model.WalletTransactionType;
import com.highway.tolling.model.RechargeStatus;
import com.highway.tolling.model.User;
import com.highway.tolling.model.UserNotification;
import com.highway.tolling.model.WalletRechargeRequest;
import com.highway.tolling.repository.UserNotificationRepository;
import com.highway.tolling.repository.WalletRechargeRequestRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.NoSuchElementException;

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
    private final UserNotificationRepository notifications;

    public WalletRechargeService(WalletRechargeRequestRepository rechargeRepository,
            WalletService walletService, UserService userService, UserNotificationRepository notifications) {
        this.rechargeRepository = rechargeRepository;
        this.walletService = walletService;
        this.userService = userService;
        this.notifications = notifications;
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

    /** Returns the new balance. */
    @Transactional
    public BigDecimal approve(Long requestId, String notes) {
        WalletRechargeRequest request = process(requestId, RechargeStatus.APPROVED, notes);
        BigDecimal balance = walletService.credit(request.getUser(), request.getAmount(), WalletTransactionType.RECHARGE,
                "recharge-" + requestId);
        tell(request, "Money added", "₹%.2f is in your wallet now.", " Admin note: ", notes);
        return balance;
    }

    @Transactional
    public void decline(Long requestId, String notes) {
        WalletRechargeRequest request = process(requestId, RechargeStatus.REJECTED, notes);
        tell(request, "Money not added", "An admin declined your request to add ₹%.2f, so your balance is unchanged.",
                " Reason: ", notes);
    }

    private void tell(WalletRechargeRequest request, String title, String message, String label, String notes) {
        notifications.save(new UserNotification(request.getUser().getUserId(), title,
                String.format(message, request.getAmount()) + (notes == null || notes.isBlank() ? "" : label + notes)));
    }

    /** Adds money without a request. Returns the amount added. */
    @Transactional
    public BigDecimal topUp(Long userId, Object amount) {
        BigDecimal value = parseAmount(amount);
        User user = userService.getUserById(userId).orElseThrow(() -> new NoSuchElementException("User not found."));
        walletService.credit(user, value, WalletTransactionType.TOP_UP, null);
        notifications.save(new UserNotification(userId, "Money added",
                String.format("An admin added ₹%.2f to your wallet.", value)));
        return value;
    }

    /** Moves a request out of PENDING. Only one caller can succeed, even if two act at once. */
    private WalletRechargeRequest process(Long requestId, RechargeStatus newStatus, String notes) {
        WalletRechargeRequest request = rechargeRepository.findById(requestId)
                .orElseThrow(() -> new NoSuchElementException("Request not found."));
        if (rechargeRepository.processIfPending(requestId, newStatus, LocalDateTime.now(), notes) == 0) {
            throw new IllegalStateException("Request is already processed.");
        }
        return request;
    }

    /** The frontend sends the amount as a number or as text, so both are accepted. */
    private static BigDecimal parseAmount(Object raw) {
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
        return amount.setScale(2);
    }
}
