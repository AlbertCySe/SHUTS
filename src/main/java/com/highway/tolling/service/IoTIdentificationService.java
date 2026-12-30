package com.highway.tolling.service;

import com.highway.tolling.dto.IoTDataRequest;
import com.highway.tolling.model.LocationTracking;
import com.highway.tolling.model.Vehicle;
import com.highway.tolling.repository.LocationTrackingRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * IoT Identification Service
 * Takes in one GPS ping: checks it, updates the vehicle's trip and stores the location, all together or not at all.
 */
@Service
public class IoTIdentificationService {

    private final IoTValidationService validationService;
    private final HighwayStateProcessor stateProcessor;
    private final LocationTrackingRepository locations;

    public IoTIdentificationService(IoTValidationService validationService, HighwayStateProcessor stateProcessor,
            LocationTrackingRepository locations) {
        this.validationService = validationService;
        this.stateProcessor = stateProcessor;
        this.locations = locations;
    }

    @Transactional
    public LocationTracking processIoTData(IoTDataRequest request) {
        // Pings of one vehicle are handled one after the other
        Vehicle vehicle = validationService.lockVehicle(request.getVehicleId());
        LocationTracking ping = new LocationTracking(vehicle.getVehicleId(),
                validationService.normalizeCoordinate(request.getLatitude()),
                validationService.normalizeCoordinate(request.getLongitude()),
                validationService.parseAndValidateTimestamp(request.getTimestamp()));
        ping.setSpeedKmH(request.getSpeedKmH());
        ping.setStatus(request.getStatus());
        ping.setRouteName(request.getRouteName());

        stateProcessor.process(vehicle, ping);
        return locations.save(ping);
    }
}
