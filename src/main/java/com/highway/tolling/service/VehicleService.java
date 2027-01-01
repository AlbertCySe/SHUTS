package com.highway.tolling.service;

import com.highway.tolling.model.User;
import com.highway.tolling.model.UserNotification;
import com.highway.tolling.model.UserRole;
import com.highway.tolling.model.Vehicle;
import com.highway.tolling.model.VehicleType;
import com.highway.tolling.repository.UserNotificationRepository;
import com.highway.tolling.repository.UserRepository;
import com.highway.tolling.repository.VehicleRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.NoSuchElementException;
import java.util.Optional;

/**
 * Looking up vehicles, and what an admin does without a request: adding, pausing and resuming one. Vehicles are never
 * deleted, because trips and bills point at them.
 */
@Service
public class VehicleService {

    private static final String NUMBER = "(?=.*\\d)[A-Z0-9]{4,15}";

    private final VehicleRepository vehicleRepository;
    private final UserRepository userRepository;
    private final UserNotificationRepository notificationRepository;
    private final AlertService alertService;

    public VehicleService(VehicleRepository vehicleRepository, UserRepository userRepository,
            UserNotificationRepository notificationRepository, AlertService alertService) {
        this.vehicleRepository = vehicleRepository;
        this.userRepository = userRepository;
        this.notificationRepository = notificationRepository;
        this.alertService = alertService;
    }

    public List<Vehicle> getAllVehicles() {
        return vehicleRepository.findAll();
    }

    public Page<Vehicle> getAllVehicles(Pageable pageable) {
        return vehicleRepository.findAll(pageable);
    }

    public Optional<Vehicle> getVehicleById(Long id) {
        return vehicleRepository.findById(id);
    }

    /** As on the plate, without spaces or dashes: otherwise the same vehicle could be registered twice. */
    public static String clean(String number) {
        return number == null || number.isBlank() ? null : number.replaceAll("[\\s-]", "").toUpperCase();
    }

    /** Whether the vehicle with this ID, or a new one without an ID, could have this clean number */
    public void checkNumber(String number, Long vehicleId) {
        if (number == null || !number.matches(NUMBER)) {
            throw new IllegalArgumentException("Enter the number as on the plate, such as TN45 AB 1234.");
        }
        if (vehicleRepository.findByVehicleNumber(number)
                .filter(other -> !other.getVehicleId().equals(vehicleId)).isPresent()) {
            throw new IllegalArgumentException("That vehicle number is already registered.");
        }
    }

    /** An admin adds a vehicle for a user, who is told about it. */
    @Transactional
    public Vehicle addVehicle(Long userId, String number, VehicleType type) {
        User owner = userRepository.findById(userId).filter(user -> user.getRole() == UserRole.USER)
                .orElseThrow(() -> new NoSuchElementException("User not found."));
        String plate = clean(number);
        checkNumber(plate, null);
        Vehicle vehicle = vehicleRepository.save(new Vehicle(plate, type, owner));
        tellOwner(vehicle, "Vehicle added", "An admin added " + plate
                + " for you. Its trips on tolled highways are recorded from now on.");
        return vehicle;
    }

    /** Trips of a paused vehicle are not charged. The owner is told about the change. */
    @Transactional
    public void setPaused(Long vehicleId, boolean paused) {
        Vehicle vehicle = vehicleRepository.findWithLockByVehicleId(vehicleId)
                .orElseThrow(() -> new NoSuchElementException("Vehicle not found."));
        if ("SCRAPPED".equals(vehicle.getStatus())) {
            throw new IllegalArgumentException("This vehicle was scrapped, so it cannot be changed any more.");
        }
        if (vehicle.isActive() != paused) {
            return; // it is already as wanted
        }
        vehicle.setStatus(paused ? "INACTIVE" : "ACTIVE");
        vehicleRepository.save(vehicle);
        String number = vehicle.getVehicleNumber();
        if (paused) {
            tellOwner(vehicle, "Vehicle paused", "An admin paused " + number
                    + ". Its trips are not charged until it is used again. You can ask for that at any time.");
        } else {
            alertService.vehicleResumed(vehicleId);
            tellOwner(vehicle, "Vehicle in use again", "An admin put " + number
                    + " in use again. Its trips on tolled highways are charged from now on.");
        }
    }

    private void tellOwner(Vehicle vehicle, String title, String message) {
        notificationRepository.save(new UserNotification(vehicle.getOwnerId(), title, message));
    }
}
