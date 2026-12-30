package com.highway.tolling.service;

import com.highway.tolling.model.LocationTracking;
import com.highway.tolling.repository.LocationTrackingRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;

/**
 * LocationTracking Service Class
 * Contains business logic for location tracking operations
 */
@Service
public class LocationTrackingService {

    private final LocationTrackingRepository locationTrackingRepository;

    @Autowired
    public LocationTrackingService(LocationTrackingRepository locationTrackingRepository) {
        this.locationTrackingRepository = locationTrackingRepository;
    }

    /** Up to 20 locations of a vehicle, latest first */
    public List<LocationTracking> getHistory(Long vehicleId) {
        return locationTrackingRepository.findTop20ByVehicleIdOrderByTimestampDesc(vehicleId);
    }

    public Optional<LocationTracking> getLatestLocationByVehicleId(Long vehicleId) {
        return locationTrackingRepository.findFirstByVehicleIdOrderByTimestampDesc(vehicleId);
    }
}
