package com.highway.iot.model;

import java.util.concurrent.ThreadLocalRandom;

/**
 * One simulated vehicle. Its place is a route plus the kilometres driven on it, so it always moves along the road
 * and continues where it was after a stop or a restart.
 */
public class VehicleSimulator {

    public enum Status { RUNNING, STOPPED_FOR_BREAK, PARKED }

    private enum Traffic { DRIVING, TRAFFIC, STOPPED }

    private static final double DETOUR_KM = 2;
    private static final double DETOUR_OFFSET_KM = 0.6;
    private static final double DETOUR_SPEED_KMH = 30;
    private static final double JUMP_KM = 30;
    /** The backend treats more than 200 m as clearly off the road. */
    private static final double PARKED_AWAY_KM = 0.3;

    private final long vehicleId;
    private Route route;
    private double km;
    private Status status = Status.PARKED;
    private boolean signalLost;

    private Traffic traffic = Traffic.DRIVING;
    private double speedKmH;
    private double trafficSecondsLeft;
    private double detourStartKm = -1; // -1 when following the road
    private double[] parkedAt;

    public VehicleSimulator(long vehicleId, Route route, double km) {
        this.vehicleId = vehicleId;
        changeRoute(route, km);
    }

    /** Puts the vehicle on a route. */
    public final synchronized void changeRoute(Route newRoute, double newKm) {
        route = newRoute;
        km = Math.max(0, Math.min(newRoute.lengthKm(), newKm));
        detourStartKm = -1;
        if (parkedAt != null) {
            parkedAt = besideTheRoad();
        }
    }

    /**
     * Drives on.
     *
     * @return true if the vehicle has reached the end of its route
     */
    public synchronized boolean move(double seconds, SimulatorSettings.Driving settings) {
        if (status != Status.RUNNING) {
            return false;
        }
        updateSpeed(seconds, settings);
        km = Math.min(route.lengthKm(), km + speedKmH * seconds / 3600);
        if (isOnDetour() && km >= detourStartKm + DETOUR_KM) {
            detourStartKm = -1;
        } else if (!isOnDetour() && random(0, 1) < settings.detourChancePerMinute() * seconds / 60) {
            startDetour();
        }
        return km >= route.lengthKm();
    }

    private void updateSpeed(double seconds, SimulatorSettings.Driving settings) {
        if (isOnDetour()) {
            speedKmH = DETOUR_SPEED_KMH;
            return;
        }
        trafficSecondsLeft -= seconds;
        if (trafficSecondsLeft <= 0) {
            double chance = random(0, 1);
            if (chance < settings.stopChance()) {
                traffic = Traffic.STOPPED;
                trafficSecondsLeft = random(5, 15);
            } else if (chance < settings.stopChance() + settings.trafficChance()) {
                traffic = Traffic.TRAFFIC;
                trafficSecondsLeft = random(10, 25);
            } else {
                traffic = Traffic.DRIVING;
                trafficSecondsLeft = random(20, 60);
            }
        }
        speedKmH = switch (traffic) {
            case STOPPED -> 0;
            case TRAFFIC -> vary(settings.trafficMinKmH(), settings.trafficMaxKmH());
            case DRIVING -> vary(settings.minKmH(), settings.maxKmH());
        };
    }

    private double vary(double min, double max) {
        double speed = speedKmH < min || speedKmH > max ? random(min, max) : speedKmH + random(-1, 1);
        return Math.max(min, Math.min(max, speed));
    }

    private static double random(double min, double max) {
        return min >= max ? min : ThreadLocalRandom.current().nextDouble(min, max);
    }

    // ---- What an operator can do ----

    public synchronized void start() {
        status = Status.RUNNING;
        parkedAt = null;
        trafficSecondsLeft = 0;
    }

    public synchronized void takeBreak() {
        status = Status.STOPPED_FOR_BREAK;
        speedKmH = 0;
    }

    /** Leaves the road and switches the engine off. */
    public synchronized void park() {
        status = Status.PARKED;
        speedKmH = 0;
        detourStartKm = -1;
        parkedAt = besideTheRoad();
    }

    /** The vehicle drives on, but nothing is sent. */
    public synchronized void setSignalLost(boolean lost) {
        signalLost = lost;
    }

    /** Leaves the highway for a short while and comes back. */
    public synchronized boolean startDetour() {
        if (status != Status.RUNNING || isOnDetour() || km + DETOUR_KM > route.lengthKm()) {
            return false;
        }
        detourStartKm = km;
        return true;
    }

    /** Appears far away from one moment to the next, like a faulty or manipulated device. */
    public synchronized boolean jump() {
        if (status != Status.RUNNING) {
            return false;
        }
        double distance = Math.min(JUMP_KM, route.lengthKm() / 3);
        detourStartKm = -1;
        km += km + distance < route.lengthKm() ? distance : -distance;
        return true;
    }

    // ---- Where it is ----

    private double[] besideTheRoad() {
        double[] road = route.at(km);
        for (double offset = PARKED_AWAY_KM; offset < 3; offset += 0.1) {
            for (int side : new int[] { 1, -1 }) {
                double[] place = route.beside(road, km, side * offset);
                if (route.distanceKmTo(place) >= PARKED_AWAY_KM * 0.95) {
                    return place;
                }
            }
        }
        return route.beside(road, km, PARKED_AWAY_KM);
    }

    public synchronized double[] position() {
        if (parkedAt != null) {
            return parkedAt;
        }
        double[] road = route.at(km);
        if (!isOnDetour()) {
            return road;
        }
        double offset = DETOUR_OFFSET_KM * Math.sin(Math.PI * (km - detourStartKm) / DETOUR_KM);
        return route.beside(road, detourStartKm, offset);
    }

    public synchronized Ping ping(String timestamp) {
        double[] position = position();
        return new Ping(vehicleId, position[0], position[1], timestamp, speedKmH(), drivingState(), route.name());
    }

    public synchronized String drivingState() {
        return switch (status) {
            case PARKED -> "PARKED";
            case STOPPED_FOR_BREAK -> "STOPPED";
            case RUNNING -> isOnDetour() ? "DRIVING" : traffic.name();
        };
    }

    public synchronized double speedKmH() {
        return Math.round(speedKmH * 10) / 10.0;
    }

    public synchronized boolean isOnDetour() {
        return detourStartKm >= 0;
    }

    public synchronized boolean isOnHighway() {
        return status != Status.PARKED && !isOnDetour();
    }

    public synchronized boolean isSignalLost() {
        return signalLost;
    }

    public synchronized boolean isAtEnd() {
        return km >= route.lengthKm();
    }

    public synchronized Status status() {
        return status;
    }

    public synchronized Route route() {
        return route;
    }

    public synchronized double km() {
        return km;
    }

    public long vehicleId() {
        return vehicleId;
    }
}
