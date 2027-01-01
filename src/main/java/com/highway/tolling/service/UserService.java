package com.highway.tolling.service;

import com.highway.tolling.model.UserNotification;
import com.highway.tolling.repository.UserNotificationRepository;
import java.math.BigDecimal;
import org.springframework.transaction.annotation.Transactional;
import com.highway.tolling.model.UserRole;
import com.highway.tolling.model.User;
import com.highway.tolling.repository.UserRepository;
import com.highway.tolling.repository.WalletRepository;
import com.highway.tolling.model.Wallet;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Optional;

/**
 * User Service Class
 * Contains business logic for user operations
 */
@Service
public class UserService {

    private final UserRepository userRepository;
    private final WalletRepository walletRepository;
    private final UserNotificationRepository notificationRepository;

    @Autowired
    public UserService(UserRepository userRepository, WalletRepository walletRepository,
            UserNotificationRepository notificationRepository) {
        this.userRepository = userRepository;
        this.walletRepository = walletRepository;
        this.notificationRepository = notificationRepository;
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

    /** An admin changes the details of a user, who is told about it. */
    @Transactional
    public User updateUser(Long userId, String name, String email, String phoneNumber) {
        User user = find(userId);
        List<String> changes = changeDetails(user, name.trim(), email.trim().toLowerCase(), phoneNumber.trim());
        if (!changes.isEmpty()) {
            notificationRepository.save(new UserNotification(userId, "Profile changed",
                    "An admin changed your details. " + String.join(" ", changes)));
        }
        return user;
    }

    /** Saves what is different, and returns a sentence for the user about each change. */
    @Transactional
    public List<String> changeDetails(User user, String name, String email, String phoneNumber) {
        checkNotTaken(user, email, phoneNumber);
        List<String> changes = new ArrayList<>();
        if (!name.equals(user.getName())) {
            user.setName(name);
            changes.add("Your name is now " + name + ".");
        }
        if (!email.equals(user.getEmail())) {
            user.setEmail(email);
            changes.add("Log in with " + email + " from now on.");
        }
        if (!phoneNumber.equals(user.getPhoneNumber())) {
            user.setPhoneNumber(phoneNumber);
            changes.add("Your phone number is now " + phoneNumber + ".");
        }
        userRepository.save(user);
        return changes;
    }

    /** Whether the user could have this email and phone number. What the user has already is always fine. */
    public void checkNotTaken(User user, String email, String phoneNumber) {
        if (!email.equals(user.getEmail()) && userRepository.findByEmailIgnoreCase(email)
                .filter(other -> !other.getUserId().equals(user.getUserId())).isPresent()) {
            throw new IllegalArgumentException("That email is already registered to someone else.");
        }
        if (!phoneNumber.equals(user.getPhoneNumber()) && userRepository.existsByPhoneNumber(phoneNumber)) {
            throw new IllegalArgumentException("That phone number is already registered to someone else.");
        }
    }

    /** A blocked user is logged out and cannot log in. Nothing else changes: trips are still charged and billed. */
    @Transactional
    public void setBlocked(Long userId, boolean blocked) {
        User user = find(userId);
        if (user.isBlocked() != blocked) {
            user.setBlockedAt(blocked ? LocalDateTime.now() : null);
            userRepository.save(user);
        }
    }

    /** Not for admins: they cannot be changed or blocked here. */
    private User find(Long userId) {
        return userRepository.findById(userId).filter(user -> user.getRole() == UserRole.USER)
                .orElseThrow(() -> new NoSuchElementException("User not found."));
    }
}
