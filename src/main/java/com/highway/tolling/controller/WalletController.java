package com.highway.tolling.controller;

import java.util.List;
import com.highway.tolling.model.WalletTransaction;
import org.springframework.security.access.prepost.PreAuthorize;
import com.highway.tolling.model.Wallet;
import com.highway.tolling.service.WalletService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/**
 * Wallet Controller
 * REST API endpoints for wallet operations
 */
@RestController
@RequestMapping("/api/wallets")
public class WalletController {

    private final WalletService walletService;

    @Autowired
    public WalletController(WalletService walletService) {
        this.walletService = walletService;
    }

    /**
     * Get wallet by user ID
     * GET /api/wallets/user/{userId}
     */
    @GetMapping("/user/{userId}")
    @PreAuthorize("@access.isSelf(#userId)")
    public ResponseEntity<Wallet> getWalletByUserId(@PathVariable Long userId) {
        return walletService.getWalletByUserId(userId)
                .map(wallet -> new ResponseEntity<>(wallet, HttpStatus.OK))
                .orElse(new ResponseEntity<>(HttpStatus.NOT_FOUND));
    }

    /**
     * Get the latest 100 movements of a wallet, newest first
     * GET /api/wallets/user/{userId}/transactions
     */
    @GetMapping("/user/{userId}/transactions")
    @PreAuthorize("@access.isSelf(#userId)")
    public List<WalletTransaction> getTransactions(@PathVariable Long userId) {
        return walletService.getTransactions(userId);
    }
}
