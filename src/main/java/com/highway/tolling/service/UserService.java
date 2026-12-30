package com.highway.tolling.service;

import com.highway.tolling.repository.WalletRechargeRequestRepository;
import com.highway.tolling.repository.WalletTransactionRepository;
import com.highway.tolling.repository.HighwayUsageRepository;
import com.highway.tolling.repository.BillRepository;
import java.math.BigDecimal;
import org.springframework.transaction.annotation.Transactional;
import com.highway.tolling.model.UserRole;
import com.highway.tolling.model.User;
import com.highway.tolling.repository.UserRepository;
import com.highway.tolling.repository.WalletRepository;
import com.highway.tolling.model.Wallet;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;

/**
 * User Service Class
 * Contains business logic for user operations
 */
@Service
public class UserService {

    private final UserRepository userRepository;
    private final WalletRepository walletRepository;
    private final BillRepository billRepository;
    private final HighwayUsageRepository usageRepository;
    private final WalletTransactionRepository transactionRepository;
    private final WalletRechargeRequestRepository rechargeRepository;

    @Autowired
    public UserService(UserRepository userRepository, WalletRepository walletRepository,
            BillRepository billRepository, HighwayUsageRepository usageRepository,
            WalletTransactionRepository transactionRepository, WalletRechargeRequestRepository rechargeRepository) {
        this.billRepository = billRepository;
        this.usageRepository = usageRepository;
        this.transactionRepository = transactionRepository;
        this.rechargeRepository = rechargeRepository;
        this.userRepository = userRepository;
        this.walletRepository = walletRepository;
    }

    /**
     * Create a new user
     *
     * @param passwordHash null when an admin adds the user, who then sets a password through a link
     */
    @Transactional
    public User createUser(String name, String email, String phoneNumber, String passwordHash) {
        email = email.trim().toLowerCase();
        phoneNumber = phoneNumber.trim();
        if (userRepository.existsByEmailIgnoreCase(email) || userRepository.existsByPhoneNumber(phoneNumber)) {
            throw new IllegalArgumentException("That email or phone number is already registered.");
        }

        User user = new User(name.trim(), email, phoneNumber);
        user.setPasswordHash(passwordHash);
        user = userRepository.save(user);
        walletRepository.save(new Wallet(user, BigDecimal.ZERO, BigDecimal.ZERO));
        return user;
    }

    /**
     * Get all users
     * 
     * @return list of all users
     */
    public List<User> getAllUsers() {
        return userRepository.findAll().stream().filter(user -> user.getRole() == UserRole.USER).toList();
    }

    /**
     * Get a user by ID (includes vehicles)
     * 
     * @param userId the user ID
     * @return Optional containing the user if found
     */
    public Optional<User> getUserById(Long userId) {
        return userRepository.findById(userId);
    }

    /**
     * Get a user by email
     * 
     * @param email the user's email
     * @return Optional containing the user if found
     */
    public Optional<User> getUserByEmail(String email) {
        return userRepository.findByEmail(email);
    }

    /**
     * Update user information
     * 
     * @param userId      the user ID
     * @param name        the new name
     * @param phoneNumber the new phone number
     * @return the updated user
     */
    public User updateUser(Long userId, String name, String phoneNumber) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new RuntimeException("User not found with id: " + userId));

        user.setName(name.trim());
        user.setPhoneNumber(phoneNumber.trim());

        return userRepository.save(user);
    }

    /**
     * Delete a user from the system
     * 
     * @param userId the user ID to delete
     */
    @Transactional
    public void deleteUser(Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new RuntimeException("User not found with id: " + userId));
        if (user.getRole() == UserRole.ADMIN) {
            throw new RuntimeException("Admin accounts cannot be deleted here");
        }
        
        if (billRepository.existsByUserId(userId) || usageRepository.existsByUserId(userId)
                || transactionRepository.existsByUserId(userId) || rechargeRepository.existsByUser_UserId(userId)) {
            throw new IllegalStateException("This user has trips, bills or wallet payments, so they cannot be deleted.");
        }

        // Delete associated wallet first to prevent foreign key constraint violations
        Optional<Wallet> wallet = walletRepository.findByUser_UserId(userId);
        wallet.ifPresent(walletRepository::delete);

        userRepository.deleteById(userId);
    }
}
