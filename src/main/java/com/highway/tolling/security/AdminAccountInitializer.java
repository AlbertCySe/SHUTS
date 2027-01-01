package com.highway.tolling.security;

import com.highway.tolling.model.User;
import com.highway.tolling.model.UserRole;
import com.highway.tolling.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * Makes sure there is an admin account. ADMIN_EMAIL and ADMIN_PASSWORD decide it when set, on every start.
 * Otherwise the first start creates one with a random password and prints it once.
 */
@Component
@Profile("!demo") // the demo brings its own admin
public class AdminAccountInitializer implements ApplicationRunner {

    private static final Logger logger = LoggerFactory.getLogger(AdminAccountInitializer.class);
    private static final String FALLBACK_EMAIL = "admin@highway.com";

    private final UserRepository users;
    private final PasswordService passwords;
    private final PasswordEncoder encoder;
    private final String email;
    private final String password;

    public AdminAccountInitializer(UserRepository users, PasswordService passwords, PasswordEncoder encoder,
            @Value("${admin.email:}") String email, @Value("${admin.password:}") String password) {
        this.users = users;
        this.passwords = passwords;
        this.encoder = encoder;
        this.email = email.trim();
        this.password = password;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (!password.isBlank()) {
            if (password.length() < 8 || password.equals("admin123")) {
                throw new IllegalStateException(
                        "ADMIN_PASSWORD must be at least 8 characters and not the old default. Change it in .env.");
            }
            save(email.isBlank() ? FALLBACK_EMAIL : email, password);
        } else if (!users.existsByRole(UserRole.ADMIN)) {
            String address = email.isBlank() ? FALLBACK_EMAIL : email;
            String generated = PasswordService.randomText().substring(0, 16);
            save(address, generated);
            logger.warn("\n\n  Admin account created. This password is shown only once:\n"
                    + "    Email:    {}\n    Password: {}\n"
                    + "  To choose your own, set ADMIN_EMAIL and ADMIN_PASSWORD in .env.\n", address, generated);
        }
    }

    private void save(String address, String newPassword) {
        User admin = users.findByEmailIgnoreCase(address).orElseGet(() -> new User("Administrator", address, ""));
        boolean upToDate = admin.getRole() == UserRole.ADMIN && admin.getPasswordHash() != null
                && encoder.matches(newPassword, admin.getPasswordHash());
        if (!upToDate) {
            admin.setRole(UserRole.ADMIN);
            admin.setPasswordHash(passwords.hash(newPassword));
            users.save(admin);
        }
    }
}
