package com.highway.tolling.service;

import com.highway.tolling.model.*;
import com.highway.tolling.repository.VehicleRepository;
import com.highway.tolling.repository.VehicleStateRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/**
 * Highway State Processor
 * Follows each vehicle from ping to ping: when it enters and leaves a highway, and how far it drives on it.
 *
 * Distance is counted along the road between two places that are both on it. What happens between the last ping
 * on the highway and the first one off it is unknown, so it is not charged.
 */
@Service
public class HighwayStateProcessor {

    /** GPS drifts, so this many pings in a row may be beside the road, if they are near it. */
    private static final int MAX_OFF_PINGS = 2;

    /** Smaller moves wait until they add up, otherwise GPS noise makes a parked vehicle drive. */
    private static final double MIN_STEP_KM = 0.05;
    /** Less than this is crossing the highway, not using it. */
    private static final double MIN_TRIP_KM = 0.2;

    private static final double MAX_SPEED_KMH = 200;
    /** GPS error can add this much to any step. */
    private static final double GPS_ERROR_KM = 0.1;

    /** A longer silence ends the trip, because the vehicle may have been anywhere. */
    public static final Duration MAX_SILENCE = Duration.ofMinutes(30);
    private static final Duration LONG_STOP = Duration.ofMinutes(30);

    private final VehicleRepository vehicles;
    private final VehicleStateRepository states;
    private final HighwayService highwayService;
    private final HighwayDetectionService detection;
    private final HighwayUsageService usageService;
    private final AlertService alerts;

    public HighwayStateProcessor(VehicleRepository vehicles, VehicleStateRepository states, HighwayService highwayService,
            HighwayDetectionService detection, HighwayUsageService usageService, AlertService alerts) {
        this.vehicles = vehicles;
        this.states = states;
        this.highwayService = highwayService;
        this.detection = detection;
        this.usageService = usageService;
        this.alerts = alerts;
    }

    /** Updates trips and fills in the highway and distance of the ping. The caller must hold the lock on the vehicle. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void process(Vehicle vehicle, LocationTracking ping) {
        VehicleState state = states.findById(vehicle.getVehicleId()).orElseGet(() -> new VehicleState(vehicle.getVehicleId()));
        List<Highway> highways = highwayService.getChargingHighways();

        if (state.getLastPingAt() != null) {
            if (!ping.getTimestamp().isAfter(state.getLastPingAt())) {
                // Late or repeated. A newer ping has already covered this distance.
                mark(ping, detection.findHighway(ping.getLatitude(), ping.getLongitude(), highways));
                return;
            }
            ping.setDistanceFromPrevious(DistanceCalculatorService.haversineKm(
                    state.getLastLatitude(), state.getLastLongitude(), ping.getLatitude(), ping.getLongitude()));
        }

        Optional<Highway> highway;
        if (vehicle.isActive()) {
            highway = follow(vehicle, state, ping, highways);
        } else {
            leave(state);
            highway = detection.findHighway(ping.getLatitude(), ping.getLongitude(), highways);
            highway.ifPresent(h -> alerts.raise(vehicle.getVehicleId(), AnomalyType.INACTIVE_VEHICLE, AnomalySeverity.HIGH,
                    "The vehicle is " + ("SCRAPPED".equals(vehicle.getStatus()) ? "scrapped" : "paused")
                            + ", but it drives on " + h.getHighwayName() + ". It is not charged."));
        }
        mark(ping, highway);
        state.seen(ping);
        states.save(state);
    }

    private static void mark(LocationTracking ping, Optional<Highway> highway) {
        ping.setIsOnHighway(highway.isPresent());
        ping.setHighwayId(highway.map(Highway::getHighwayId).orElse(null));
    }

    private Optional<Highway> follow(Vehicle vehicle, VehicleState state, LocationTracking ping, List<Highway> highways) {
        Highway current = highways.stream()
                .filter(h -> h.getHighwayId().equals(state.getHighwayId())).findFirst().orElse(null);

        if (current == null && state.getHighwayId() != null) {
            leave(state); // an admin stopped charging on it
        }
        if (current != null && Duration.between(state.getLastPingAt(), ping.getTimestamp()).compareTo(MAX_SILENCE) > 0) {
            if (state.getTripId() != null) {
                reportSilence(state, current);
            }
            leave(state);
            current = null;
        }
        if (current != null) {
            double meters = detection.roadOf(current).distanceMeters(ping.getLatitude(), ping.getLongitude());
            if (meters <= Road.ON_ROAD_METERS) {
                state.setOffPings(0);
                advance(vehicle, state, ping, current);
                return Optional.of(current);
            }
            if (meters <= Road.NEAR_METERS && state.getOffPings() < MAX_OFF_PINGS) {
                state.setOffPings(state.getOffPings() + 1);
                return Optional.of(current);
            }
            leave(state);
        }

        Optional<Highway> entered = detection.findHighway(ping.getLatitude(), ping.getLongitude(), highways);
        entered.ifPresent(highway -> state.enter(highway.getHighwayId(), ping));
        return entered;
    }

    private void advance(Vehicle vehicle, VehicleState state, LocationTracking ping, Highway highway) {
        double km = detection.roadOf(highway).alongKm(state.getCountedLatitude(), state.getCountedLongitude(),
                ping.getLatitude(), ping.getLongitude());
        Duration time = Duration.between(state.getCountedAt(), ping.getTimestamp());

        if (km < MIN_STEP_KM) {
            boolean alreadyLong = Duration.between(state.getCountedAt(), state.getLastPingAt()).compareTo(LONG_STOP) > 0;
            if (!alreadyLong && time.compareTo(LONG_STOP) > 0) {
                alerts.raise(vehicle.getVehicleId(), AnomalyType.INACTIVITY_ON_HIGHWAY, AnomalySeverity.MEDIUM,
                        "Not moving on " + highway.getHighwayName() + " since " + AlertService.format(state.getCountedAt()) + ".");
            }
            return;
        }
        if (km > GPS_ERROR_KM + MAX_SPEED_KMH * time.toMillis() / 3_600_000.0) {
            alerts.raise(vehicle.getVehicleId(), AnomalyType.SUSPICIOUS_DISTANCE, AnomalySeverity.MEDIUM,
                    String.format("Jumped %.1f km along %s in %d seconds. The jump is not charged.",
                            km, highway.getHighwayName(), time.toSeconds()));
            leave(state);
            state.enter(highway.getHighwayId(), ping);
            return;
        }

        if (state.getTripId() != null) {
            LocationTracking from = new LocationTracking(vehicle.getVehicleId(),
                    state.getCountedLatitude(), state.getCountedLongitude(), state.getCountedAt());
            state.setTripId(usageService.addDistance(state.getTripId(), highway, from, ping.getTimestamp(), km));
        } else {
            state.setKmBeforeTrip(state.getKmBeforeTrip() + km);
            if (state.getKmBeforeTrip() >= MIN_TRIP_KM) {
                state.setTripId(usageService.startTrip(vehicle, highway, state.getEntryAt(),
                        state.getEntryLatitude(), state.getEntryLongitude(), state.getKmBeforeTrip()));
            }
        }
        state.countedTo(ping);
    }

    private void leave(VehicleState state) {
        closeTrip(state);
        state.leave();
    }

    private void closeTrip(VehicleState state) {
        if (state.getTripId() != null) {
            usageService.closeTrip(state.getTripId(), state.getCountedAt(),
                    state.getCountedLatitude(), state.getCountedLongitude());
        }
    }

    private void reportSilence(VehicleState state, Highway highway) {
        alerts.raise(state.getVehicleId(), AnomalyType.SUDDEN_DISCONNECTION, AnomalySeverity.MEDIUM,
                String.format("No GPS data since %s while on %s, near %.4f, %.4f. The trip was ended there.",
                        AlertService.format(state.getLastPingAt()), highway == null ? "a highway" : highway.getHighwayName(),
                        state.getLastLatitude(), state.getLastLongitude()));
    }

    /** Charging stopped on this highway. What was driven up to now is still charged. */
    @Transactional
    public void endTripOn(Long highwayId, Long vehicleId) {
        vehicles.findWithLockByVehicleId(vehicleId);
        VehicleState state = states.findById(vehicleId).orElseThrow();
        if (highwayId.equals(state.getHighwayId())) { // it may have left in the meantime
            leave(state);
            states.save(state);
        }
    }

    /** Ends the trip of a vehicle that went silent. Pings recorded meanwhile and sent later start a new trip there. */
    @Transactional
    public void endSilentTrip(Long vehicleId) {
        vehicles.findWithLockByVehicleId(vehicleId);
        VehicleState state = states.findById(vehicleId).orElseThrow();
        if (state.getTripId() == null || !state.getReceivedAt().isBefore(LocalDateTime.now().minus(MAX_SILENCE))) {
            return; // it was heard from again in the meantime
        }
        reportSilence(state, highwayService.getHighwayById(state.getHighwayId()).orElse(null));
        closeTrip(state);
        state.startAgainFromHere();
        states.save(state);
    }
}
