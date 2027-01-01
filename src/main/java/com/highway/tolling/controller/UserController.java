package com.highway.tolling.controller;

import org.springframework.security.access.prepost.PreAuthorize;
import java.util.Map;
import jakarta.validation.Valid;
import com.highway.tolling.dto.UserForms;
import com.highway.tolling.model.User;
import com.highway.tolling.model.Vehicle;
import com.highway.tolling.model.VehicleType;
import com.highway.tolling.security.PasswordService;
import com.highway.tolling.service.UserService;
import com.highway.tolling.service.VehicleService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * User Controller
 * REST API endpoints for user operations
 */
@RestController
@RequestMapping("/api/users")
public class UserController {

    private final UserService userService;
    private final VehicleService vehicleService;
    private final PasswordService passwordService;

    @Autowired
    public UserController(UserService userService, VehicleService vehicleService, PasswordService passwordService) {
        this.userService = userService;
        this.vehicleService = vehicleService;
        this.passwordService = passwordService;
    }

    /**
     * Create a new user
     * POST /api/users
     * Request body: {"name": "John Doe", "email": "john@example.com",
     * "phoneNumber": "9876543210"}
     */
    @PostMapping
    public ResponseEntity<?> createUser(@Valid @RequestBody UserForms.Create form) {
        try {
            User createdUser = userService.createUser(form.name(), form.email(), form.phoneNumber(), null);
            return new ResponseEntity<>(createdUser, HttpStatus.CREATED);
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("success", false, "message", e.getMessage()));
        }
    }

    /**
     * Get all users
     * GET /api/users
     */
    @GetMapping
    public ResponseEntity<List<User>> getAllUsers() {
        List<User> users = userService.getAllUsers();
        return new ResponseEntity<>(users, HttpStatus.OK);
    }

    /**
     * Get user by ID with their vehicles
     * GET /api/users/{userId}
     */
    @GetMapping("/{userId}")
    @PreAuthorize("@access.isSelf(#userId)")
    public ResponseEntity<User> getUserById(@PathVariable Long userId) {
        return userService.getUserById(userId)
                .map(user -> new ResponseEntity<>(user, HttpStatus.OK))
                .orElse(new ResponseEntity<>(HttpStatus.NOT_FOUND));
    }

    /**
     * Add a vehicle to a user
     * POST /api/users/{userId}/vehicles
     * Request body: {"vehicleNumber": "MH01AB1234", "vehicleType": "CAR"}
     */
    @PostMapping("/{userId}/vehicles")
    public ResponseEntity<Vehicle> addVehicleToUser(
            @PathVariable Long userId,
            @RequestBody VehicleRequest vehicleRequest) {
        try {
            // Get the user
            User user = userService.getUserById(userId)
                    .orElseThrow(() -> new RuntimeException("User not found with id: " + userId));

            // Create vehicle with user reference
            Vehicle vehicle = new Vehicle();
            vehicle.setVehicleNumber(vehicleRequest.getVehicleNumber());
            vehicle.setVehicleType(vehicleRequest.getVehicleType());
            vehicle.setUser(user);

            // Save vehicle
            Vehicle savedVehicle = vehicleService.registerVehicle(vehicle);
            return new ResponseEntity<>(savedVehicle, HttpStatus.CREATED);
        } catch (RuntimeException e) {
            return new ResponseEntity<>(null, HttpStatus.BAD_REQUEST);
        }
    }

    /**
     * Email the user a one-time link for a new password
     * POST /api/users/{userId}/password-link
     */
    @PostMapping("/{userId}/password-link")
    @PreAuthorize("@access.isSelf(#userId)")
    public ResponseEntity<Map<String, Object>> emailPasswordLink(@PathVariable Long userId) {
        User user = userService.getUserById(userId).orElse(null);
        if (user == null) {
            return ResponseEntity.notFound().build();
        }
        try {
            passwordService.emailLinkTo(user);
            return ResponseEntity.ok(Map.of("email", user.getEmail()));
        } catch (IllegalStateException e) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(Map.of("message", e.getMessage()));
        }
    }

    /**
     * Get all vehicles of a user
     * GET /api/users/{userId}/vehicles
     */
    @GetMapping("/{userId}/vehicles")
    @PreAuthorize("@access.isSelf(#userId)")
    public ResponseEntity<List<Vehicle>> getUserVehicles(@PathVariable Long userId) {
        return userService.getUserById(userId)
                .map(user -> new ResponseEntity<>(user.getVehicles(), HttpStatus.OK))
                .orElse(new ResponseEntity<>(HttpStatus.NOT_FOUND));
    }

    /**
     * Update user information
     * PUT /api/users/{userId}
     */
    @PutMapping("/{userId}")
    public ResponseEntity<User> updateUser(@PathVariable Long userId, @Valid @RequestBody UserForms.Update form) {
        try {
            User updatedUser = userService.updateUser(userId, form.name(), form.phoneNumber());
            return new ResponseEntity<>(updatedUser, HttpStatus.OK);
        } catch (RuntimeException e) {
            return new ResponseEntity<>(null, HttpStatus.NOT_FOUND);
        }
    }

    /**
     * Delete a user
     * DELETE /api/users/{userId}
     */
    @DeleteMapping("/{userId}")
    public ResponseEntity<?> deleteUser(@PathVariable Long userId) {
        try {
            userService.deleteUser(userId);
            return new ResponseEntity<>(HttpStatus.NO_CONTENT);
        } catch (IllegalStateException e) {
            return ResponseEntity.badRequest().body(Map.of("success", false, "message", e.getMessage()));
        } catch (RuntimeException e) {
            return new ResponseEntity<>(HttpStatus.NOT_FOUND);
        }
    }

    /**
     * Helper class for vehicle request
     */
    public static class VehicleRequest {
        private String vehicleNumber;
        private VehicleType vehicleType;

        public String getVehicleNumber() {
            return vehicleNumber;
        }

        public void setVehicleNumber(String vehicleNumber) {
            this.vehicleNumber = vehicleNumber;
        }

        public VehicleType getVehicleType() {
            return vehicleType;
        }

        public void setVehicleType(VehicleType vehicleType) {
            this.vehicleType = vehicleType;
        }
    }
}
