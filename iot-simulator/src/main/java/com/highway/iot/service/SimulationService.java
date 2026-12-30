package com.highway.iot.service;

import com.highway.iot.entity.VehicleEntity;
import com.highway.iot.entity.VehicleHistory;
import com.highway.iot.model.Route;
import com.highway.iot.model.SimulatorSettings;
import com.highway.iot.model.VehicleSimulator;
import com.highway.iot.model.VehicleSimulator.Status;
import com.highway.iot.repository.VehicleEntityRepository;
import com.highway.iot.repository.VehicleHistoryRepository;
import com.highway.iot.service.SimulatorPersistenceService.SavedPosition;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClientException;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentSkipListMap;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Simulation Service
 * Holds all simulated vehicles, keeps them in step with the main backend and lets them drive.
 */
@Service
public class SimulationService {

    private static final Logger logger = LoggerFactory.getLogger(SimulationService.class);
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSS");
    /** After the computer was asleep, vehicles drive on from where they were instead of leaping ahead. */
    private static final double MAX_STEP_SECONDS = 5;

    private final BackendClient backend;
    private final RouteService routes;
    private final PingSender sender;
    private final SimulatorSettingsService settings;
    private final SimulatorPersistenceService persistence;
    private final VehicleEntityRepository vehicleRepo;
    private final VehicleHistoryRepository historyRepo;

    private final Map<Long, VehicleSimulator> vehicles = new ConcurrentSkipListMap<>();
    private final Map<Long, Boolean> activeInBackend = new HashMap<>();
    private volatile String syncProblem = "Waiting for the main backend.";
    private boolean loadedOnce;
    private long lastMove = System.nanoTime();

    public SimulationService(BackendClient backend, RouteService routes, PingSender sender,
            SimulatorSettingsService settings, SimulatorPersistenceService persistence,
            VehicleEntityRepository vehicleRepo, VehicleHistoryRepository historyRepo) {
        this.backend = backend;
        this.routes = routes;
        this.sender = sender;
        this.settings = settings;
        this.persistence = persistence;
        this.vehicleRepo = vehicleRepo;
        this.historyRepo = historyRepo;
    }

    // ---- Vehicles and highways of the main backend ----

    /** Takes over new, changed and deleted vehicles and highways. */
    public void sync() {
        List<BackendClient.VehicleInfo> current;
        try {
            routes.update();
            current = backend.vehicles();
        } catch (HttpClientErrorException.Unauthorized | HttpClientErrorException.Forbidden e) {
            reportSync("The main backend refuses this simulator. IOT_API_KEY must be the same in both apps.");
            return;
        } catch (RestClientException e) {
            reportSync("The main backend cannot be reached at " + backend.address() + ".");
            return;
        }
        if (routes.all().isEmpty()) {
            reportSync("The main backend has no highways yet, so there is nowhere to drive.");
            return;
        }
        reportSync(null);
        takeOver(current);
    }

    private synchronized void takeOver(List<BackendClient.VehicleInfo> current) {
        Map<Long, SavedPosition> saved = loadedOnce ? Map.of() : persistence.load();
        Map<Long, VehicleEntity> known = new HashMap<>();
        vehicleRepo.findAll().forEach(v -> known.put(v.getCoreVehicleId(), v));
        Set<Long> ids = new HashSet<>();
        for (BackendClient.VehicleInfo info : current) {
            ids.add(info.vehicleId());
            saveDetails(info, known.get(info.vehicleId()));
            boolean active = "ACTIVE".equals(info.status());
            Boolean before = activeInBackend.put(info.vehicleId(), active);
            VehicleSimulator vehicle = vehicles.get(info.vehicleId());
            if (vehicle == null) {
                vehicles.put(info.vehicleId(), place(info.vehicleId(), saved.get(info.vehicleId())));
                if (active) {
                    start(info.vehicleId(), "Started automatically.");
                }
            } else {
                followRoadChanges(vehicle);
                if (!active && Boolean.TRUE.equals(before)) {
                    park(vehicle, "Vehicle is " + info.status() + " in the main backend.");
                }
            }
        }
        for (Long id : Set.copyOf(vehicles.keySet())) {
            if (!ids.contains(id)) {
                vehicles.remove(id);
                activeInBackend.remove(id);
            }
        }
        known.forEach((id, entity) -> {
            if (!ids.contains(id)) {
                vehicleRepo.delete(entity);
            }
        });
        if (!loadedOnce) {
            loadedOnce = true;
            logger.info("{} vehicles on {} highways, sending to {}",
                    vehicles.size(), routes.all().size() / 2, backend.address());
        }
    }

    private void reportSync(String problem) {
        if (problem != null && !problem.equals(syncProblem)) {
            logger.warn("{} Trying again.", problem);
        }
        syncProblem = problem;
    }

    private void saveDetails(BackendClient.VehicleInfo info, VehicleEntity entity) {
        if (entity == null) {
            entity = new VehicleEntity(info.vehicleId(), Status.PARKED.name());
        }
        entity.setVehicleNumber(info.vehicleNumber());
        entity.setVehicleType(info.vehicleType());
        entity.setOwnerName(info.ownerId() == null ? "Unassigned" : "User #" + info.ownerId());
        vehicleRepo.save(entity);
    }

    /** Where it was before the restart, otherwise somewhere on a highway. */
    private VehicleSimulator place(long vehicleId, SavedPosition saved) {
        Route route = saved == null ? null : routes.find(saved.highwayId(), saved.direction());
        if (route != null) {
            return new VehicleSimulator(vehicleId, route, saved.km());
        }
        List<Route> all = routes.all(); // the highways first, then the ways back
        route = all.get((int) (vehicleId % all.size()));
        return new VehicleSimulator(vehicleId, route, ThreadLocalRandom.current().nextDouble(0.8) * route.lengthKm());
    }

    private void followRoadChanges(VehicleSimulator vehicle) {
        Route route = vehicle.route();
        Route now = routes.find(route.highwayId(), route.direction());
        if (now == null) {
            vehicle.changeRoute(routes.next(route), 0); // the highway was deleted
        } else if (now != route) {
            vehicle.changeRoute(now, vehicle.km());
        }
    }

    // ---- Driving ----

    public void move() {
        long now = System.nanoTime();
        double seconds = Math.min(MAX_STEP_SECONDS, (now - lastMove) / 1e9);
        lastMove = now;
        for (VehicleSimulator vehicle : vehicles.values()) {
            if (vehicle.move(seconds, settings.getSettings().driving())) {
                park(vehicle, "Arrived at the end of " + vehicle.route().name() + ".");
            }
        }
    }

    /** Records where the vehicles are. A parked vehicle has its device switched off. */
    public void recordPings() {
        String time = LocalDateTime.now().format(TIME);
        for (VehicleSimulator vehicle : vehicles.values()) {
            if (vehicle.status() != Status.PARKED && !vehicle.isSignalLost()) {
                sender.add(vehicle.ping(time));
            }
        }
    }

    /** Now and then a vehicle starts, takes a break or drives on. */
    public void changeTrips() {
        SimulatorSettings.Trips trips = settings.getSettings().trips();
        for (VehicleSimulator vehicle : vehicles.values()) {
            double chance = ThreadLocalRandom.current().nextDouble();
            switch (vehicle.status()) {
                case PARKED -> {
                    if (vehicle.isAtEnd() && isActive(vehicle.vehicleId()) && chance < trips.startChance()) {
                        start(vehicle.vehicleId(), "Started a new trip.");
                    }
                }
                case STOPPED_FOR_BREAK -> {
                    if (chance < trips.resumeChance()) {
                        start(vehicle.vehicleId(), "Drives on after a break.");
                    }
                }
                case RUNNING -> {
                    if (chance < trips.breakChance()) {
                        vehicle.takeBreak();
                        saveStatus(vehicle, "BREAK", "Takes a break.");
                    }
                }
            }
        }
    }

    private synchronized boolean isActive(long vehicleId) {
        return Boolean.TRUE.equals(activeInBackend.get(vehicleId));
    }

    public void savePositions() {
        if (!vehicles.isEmpty()) {
            persistence.save(vehicles.values());
        }
    }

    // ---- Controls ----

    /** @return false if it was already driving */
    public synchronized boolean start(long vehicleId, String reason) {
        VehicleSimulator vehicle = vehicles.get(vehicleId);
        if (vehicle.status() == Status.RUNNING) {
            return false;
        }
        if (vehicle.isAtEnd()) {
            vehicle.changeRoute(routes.next(vehicle.route()), 0);
        }
        String event = vehicle.status() == Status.PARKED ? "TRIP_START" : "RESUME";
        vehicle.start();
        saveStatus(vehicle, event, reason + " Route: " + vehicle.route().name());
        return true;
    }

    /** @return false if it was already parked */
    public synchronized boolean park(VehicleSimulator vehicle, String reason) {
        if (vehicle.status() == Status.PARKED) {
            return false;
        }
        vehicle.park();
        if (!vehicle.isSignalLost()) {
            // Tells the backend that the vehicle has left the highway, so the trip ends there
            sender.addAlways(vehicle.ping(LocalDateTime.now().format(TIME)));
        }
        saveStatus(vehicle, "TRIP_END", reason);
        return true;
    }

    private void saveStatus(VehicleSimulator vehicle, String event, String description) {
        vehicleRepo.findByCoreVehicleId(vehicle.vehicleId()).ifPresent(entity -> {
            entity.setCurrentStatus(vehicle.status().name());
            entity.setLastActiveTimestamp(LocalDateTime.now());
            vehicleRepo.save(entity);
        });
        historyRepo.save(new VehicleHistory(vehicle.vehicleId(), event, description));
    }

    public Collection<VehicleSimulator> vehicles() {
        return vehicles.values();
    }

    /** @return null if there is no such vehicle */
    public VehicleSimulator vehicle(long vehicleId) {
        return vehicles.get(vehicleId);
    }

    public Map<Long, VehicleEntity> details() {
        Map<Long, VehicleEntity> details = new TreeMap<>();
        vehicleRepo.findAll().forEach(v -> details.put(v.getCoreVehicleId(), v));
        return details;
    }

    /** What keeps the simulator from working, or null. */
    public String problem() {
        return syncProblem != null ? syncProblem : sender.problem();
    }
}
