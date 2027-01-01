package com.highway.tolling.service;

import com.highway.tolling.model.User;
import com.highway.tolling.model.UserRole;
import com.highway.tolling.model.Wallet;
import com.highway.tolling.model.WalletTransaction;
import com.highway.tolling.model.WalletTransactionType;
import com.highway.tolling.repository.UserRepository;
import com.highway.tolling.repository.WalletRepository;
import com.highway.tolling.repository.WalletTransactionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Optional;
import java.util.Random;

/**
 * Wallet Service
 * The only place that changes a balance. Every change locks the wallet and records a WalletTransaction.
 */
@Service
public class WalletService {

    private final WalletRepository walletRepository;
    private final WalletTransactionRepository transactionRepository;
    private final UserRepository userRepository;
    private final Random random = new Random();

    public WalletService(WalletRepository walletRepository, WalletTransactionRepository transactionRepository,
            UserRepository userRepository) {
        this.walletRepository = walletRepository;
        this.transactionRepository = transactionRepository;
        this.userRepository = userRepository;
    }

    public Optional<Wallet> getWalletByUserId(Long userId) {
        return walletRepository.findByUser_UserId(userId);
    }

    /** Latest movements first */
    public List<WalletTransaction> getTransactions(Long userId) {
        return transactionRepository.findTop100ByUserIdOrderByIdDesc(userId);
    }

    /** Add money. Creates the wallet if the user has none. Returns the new balance. */
    @Transactional
    public BigDecimal credit(User user, BigDecimal amount, WalletTransactionType type, String reference) {
        Wallet wallet = walletRepository.findWithLockByUser_UserId(user.getUserId())
                .orElseGet(() -> walletRepository.save(new Wallet(user, BigDecimal.ZERO, BigDecimal.ZERO)));
        return move(wallet, amount, type, reference);
    }

    /**
     * Take money out, in the same transaction as whatever it pays for.
     *
     * @return false, with nothing changed, if there is no wallet or not enough money
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public boolean debit(Long userId, BigDecimal amount, WalletTransactionType type, String reference) {
        Wallet wallet = walletRepository.findWithLockByUser_UserId(userId).orElse(null);
        if (wallet == null || wallet.getBalance().compareTo(amount) < 0) {
            return false;
        }
        move(wallet, amount.negate(), type, reference);
        return true;
    }

    private BigDecimal move(Wallet wallet, BigDecimal amount, WalletTransactionType type, String reference) {
        Long userId = wallet.getUser().getUserId();
        BigDecimal before = wallet.getBalance().setScale(2, RoundingMode.HALF_UP);
        if (before.signum() != 0 && !transactionRepository.existsByUserId(userId)) {
            transactionRepository.save(
                    new WalletTransaction(userId, before, before, WalletTransactionType.OPENING, "opening-" + userId));
        }
        BigDecimal after = before.add(amount);
        wallet.setBalance(after);
        walletRepository.save(wallet);
        transactionRepository.save(new WalletTransaction(userId, amount, after, type, reference));
        return after;
    }

    /**
     * For testing: give every user without money a random balance between ₹1000 and ₹6000.
     *
     * @return Number of wallets created or topped up.
     */
    @Transactional
    public int seedWallets() {
        int count = 0;
        for (User user : userRepository.findAll()) {
            BigDecimal balance = walletRepository.findByUser_UserId(user.getUserId())
                    .map(Wallet::getBalance).orElse(BigDecimal.ZERO);
            if (user.getRole() == UserRole.USER && balance.signum() <= 0) {
                BigDecimal amount = BigDecimal.valueOf(1000 + random.nextDouble() * 5000).setScale(2, RoundingMode.HALF_UP);
                credit(user, amount, WalletTransactionType.SAMPLE, null);
                count++;
            }
        }
        return count;
    }
}
