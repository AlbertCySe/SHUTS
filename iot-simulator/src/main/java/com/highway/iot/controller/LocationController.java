package com.highway.iot.controller;

import com.highway.iot.model.Ping;
import com.highway.iot.model.VehicleSimulator;
import com.highway.iot.service.SimulationService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;

/** Live positions for the map on the main website. */
@RestController
@RequestMapping("/api/iot")
public class LocationController {

    private final SimulationService simulation;

    public LocationController(SimulationService simulation) {
        this.simulation = simulation;
    }

    /** Vehicles whose device is switched on and has a signal */
    @GetMapping("/live-locations")
    public List<Ping> getAllLiveLocations() {
        String now = LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS).toString();
        return simulation.vehicles().stream()
                .filter(v -> v.status() != VehicleSimulator.Status.PARKED && !v.isSignalLost())
                .map(v -> v.ping(now)).toList();
    }
}
