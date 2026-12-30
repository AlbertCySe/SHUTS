package com.highway.tolling.service;

import com.highway.tolling.model.Vehicle;
import com.highway.tolling.repository.VehicleRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;

/**
 * Vehicle Service Class
 * Contains business logic for vehicle operations
 */
@Service
public class VehicleService {

    private final VehicleRepository vehicleRepository;

    @Autowired
    public VehicleService(VehicleRepository vehicleRepository) {
        this.vehicleRepository = vehicleRepository;
    }

    /**
     * Register a new vehicle in the system
     * 
     * @param vehicle the vehicle to register
     * @return the registered vehicle
     */
    public Vehicle registerVehicle(Vehicle vehicle) {
        // Check if vehicle already exists
        if (vehicleRepository.existsByVehicleNumber(vehicle.getVehicleNumber())) {
            throw new RuntimeException("Vehicle with number " + vehicle.getVehicleNumber() + " already exists");
        }
        return vehicleRepository.save(vehicle);
    }

    /**
     * Get all registered vehicles
     * 
     * @return list of all vehicles
     */
    public List<Vehicle> getAllVehicles() {
        return vehicleRepository.findAll();
    }

    /**
     * Get all registered vehicles with pagination support
     * 
     * @param pageable pagination information (page, size, sort)
     * @return page of vehicles
     */
    public Page<Vehicle> getAllVehicles(Pageable pageable) {
        return vehicleRepository.findAll(pageable);
    }

    /**
     * Get a vehicle by its ID
     * 
     * @param id the vehicle ID
     * @return Optional containing the vehicle if found
     */
    public Optional<Vehicle> getVehicleById(Long id) {
        return vehicleRepository.findById(id);
    }

    /**
     * Get a vehicle by its vehicle number
     * 
     * @param vehicleNumber the vehicle registration number
     * @return Optional containing the vehicle if found
     */
    public Optional<Vehicle> getVehicleByNumber(String vehicleNumber) {
        return vehicleRepository.findByVehicleNumber(vehicleNumber);
    }

    /**
     * Update vehicle information
     * 
     * @param id             the vehicle ID
     * @param updatedVehicle the updated vehicle data
     * @return the updated vehicle
     */
    public Vehicle updateVehicle(Long id, Vehicle updatedVehicle) {
        Vehicle vehicle = vehicleRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Vehicle not found with id: " + id));

        String number = updatedVehicle.getVehicleNumber();
        if (number == null || number.isBlank() || updatedVehicle.getVehicleType() == null) {
            throw new IllegalArgumentException("Vehicle number and type are required.");
        }
        number = number.trim().toUpperCase();
        if (!number.equalsIgnoreCase(vehicle.getVehicleNumber()) && vehicleRepository.existsByVehicleNumber(number)) {
            throw new IllegalArgumentException("Vehicle number " + number + " is already registered.");
        }

        vehicle.setVehicleNumber(number);
        vehicle.setVehicleType(updatedVehicle.getVehicleType());
        // The owner is left alone: ownership changes only through an approved SELL request

        return vehicleRepository.save(vehicle);
    }

    /**
     * Delete a vehicle from the system
     * 
     * @param id the vehicle ID to delete
     */
    public void deleteVehicle(Long id) {
        if (!vehicleRepository.existsById(id)) {
            throw new RuntimeException("Vehicle not found with id: " + id);
        }
        vehicleRepository.deleteById(id);
    }

    /**
     * Toggle vehicle status between ACTIVE and INACTIVE
     * 
     * @param id the vehicle ID
     * @return the updated vehicle
     */
    public Vehicle toggleVehicleStatus(Long id) {
        Vehicle vehicle = vehicleRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Vehicle not found with id: " + id));
        
        if ("SCRAPPED".equalsIgnoreCase(vehicle.getStatus())) {
            throw new IllegalArgumentException("A scrapped vehicle cannot be reactivated.");
        }

        String newStatus = "ACTIVE".equalsIgnoreCase(vehicle.getStatus()) ? "INACTIVE" : "ACTIVE";
        vehicle.setStatus(newStatus);
        
        return vehicleRepository.save(vehicle);
    }
}
