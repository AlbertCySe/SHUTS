package com.highway.tolling.scheduler;

import com.highway.tolling.repository.VehicleStateRepository;
import com.highway.tolling.service.HighwayStateProcessor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;

/** Every 5 minutes: ends the trips of vehicles that stopped sending data. */
@Component
public class SilentTripScheduler {

    private static final Logger logger = LoggerFactory.getLogger(SilentTripScheduler.class);

    private final VehicleStateRepository states;
    private final HighwayStateProcessor processor;

    public SilentTripScheduler(VehicleStateRepository states, HighwayStateProcessor processor) {
        this.states = states;
        this.processor = processor;
    }

    @Scheduled(initialDelay = 60_000, fixedDelay = 300_000)
    public void endSilentTrips() {
        for (Long vehicleId : states.findSilentOnTrip(LocalDateTime.now().minus(HighwayStateProcessor.MAX_SILENCE))) {
            try {
                processor.endSilentTrip(vehicleId);
            } catch (Exception e) {
                logger.error("Could not end the trip of vehicle {}: {}", vehicleId, e.getMessage(), e);
            }
        }
    }
}
