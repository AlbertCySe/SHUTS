package com.highway.iot.controller;

import com.highway.iot.entity.VehicleEntity;
import com.highway.iot.model.VehicleSimulator;
import com.highway.iot.model.VehicleSimulator.Status;
import com.highway.iot.service.PingSender;
import com.highway.iot.service.SimulationService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Simulation Control Controller
 * Used by the simulator's own dashboard. The main website only reads /status.
 */
@RestController
@RequestMapping("/api/simulation")
public class SimulationControlController {

    private final SimulationService simulation;
    private final PingSender sender;

    public SimulationControlController(SimulationService simulation, PingSender sender) {
        this.simulation = simulation;
        this.sender = sender;
    }

    @PostMapping("/start-all")
    public Map<String, Object> startAll() {
        long started = simulation.vehicles().stream()
                .filter(v -> simulation.start(v.vehicleId(), "Started by hand.")).count();
        return Map.of("success", true, "started", started, "message", started + " vehicle(s) started.");
    }

    @PostMapping("/stop-all")
    public Map<String, Object> stopAll() {
        long stopped = simulation.vehicles().stream()
                .filter(v -> simulation.park(v, "Stopped by hand.")).count();
        return Map.of("success", true, "stopped", stopped, "message", stopped + " vehicle(s) stopped.");
    }

    /** One vehicle: start, stop, or something that goes wrong on the road */
    @PostMapping("/vehicles/{vehicleId}/{action}")
    public ResponseEntity<Map<String, Object>> control(@PathVariable long vehicleId, @PathVariable String action) {
        VehicleSimulator vehicle = simulation.vehicle(vehicleId);
        if (vehicle == null) {
            return ResponseEntity.status(404).body(Map.of("success", false, "message", "Vehicle not found."));
        }
        String message = switch (action) {
            case "start" -> simulation.start(vehicleId, "Started by hand.") ? "Vehicle started." : null;
            case "stop" -> simulation.park(vehicle, "Stopped by hand.") ? "Vehicle parked beside the road." : null;
            case "lose-signal" -> {
                vehicle.setSignalLost(true);
                yield "Signal lost. After 30 minutes the main backend ends the trip and raises an alert.";
            }
            case "restore-signal" -> {
                vehicle.setSignalLost(false);
                yield "Signal is back. A gap of up to 30 minutes is charged.";
            }
            case "jump" -> vehicle.jump() ? "Jumped ahead or back. This is not charged, and raises an alert." : null;
            case "detour" -> vehicle.startDetour()
                    ? "Leaving the highway for 2 km. This is not charged, and a new trip begins afterwards." : null;
            default -> "";
        };
        if (message == null) {
            return ResponseEntity.badRequest().body(Map.of("success", false, "message",
                    "Not possible right now. Is the vehicle " + (action.equals("start") ? "already driving?" : "driving?")));
        }
        if (message.isEmpty()) {
            return ResponseEntity.status(404).body(Map.of("success", false, "message", "Unknown action."));
        }
        return ResponseEntity.ok(Map.of("success", true, "message", message));
    }

    @GetMapping("/vehicles")
    public List<Map<String, Object>> getAllVehiclesWithStatus() {
        Map<Long, VehicleEntity> details = simulation.details();
        String now = LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS).toString();
        List<Map<String, Object>> rows = new ArrayList<>();
        for (VehicleSimulator v : simulation.vehicles()) {
            VehicleEntity info = details.get(v.vehicleId());
            double[] position = v.position();
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("vehicleId", v.vehicleId());
            row.put("vehicleNumber", info == null ? "VH-" + v.vehicleId() : info.getVehicleNumber());
            row.put("vehicleType", info == null ? "CAR" : info.getVehicleType());
            row.put("ownerName", info == null ? "Unassigned" : info.getOwnerName());
            row.put("iotStatus", v.status());
            row.put("signalLost", v.isSignalLost());
            row.put("latitude", position[0]);
            row.put("longitude", position[1]);
            row.put("speedKmH", v.speedKmH());
            row.put("status", v.drivingState());
            row.put("routeName", v.route().name());
            row.put("routeKm", Math.round(v.km() * 10) / 10.0);
            row.put("routeLengthKm", Math.round(v.route().lengthKm() * 10) / 10.0);
            row.put("isOnHighway", v.isOnHighway());
            row.put("timestamp", v.status() == Status.PARKED || v.isSignalLost() ? null : now);
            rows.add(row);
        }
        return rows;
    }

    @GetMapping("/status")
    public Map<String, Object> getStatus() {
        List<Long> running = simulation.vehicles().stream()
                .filter(v -> v.status() == Status.RUNNING).map(VehicleSimulator::vehicleId).toList();
        int total = simulation.vehicles().size();
        Map<String, Object> status = new LinkedHashMap<>();
        status.put("activeCount", running.size());
        status.put("parkedCount", total - running.size());
        status.put("activeVehicleIds", running);
        status.put("totalVehicles", total);
        status.put("waitingPings", sender.waiting());
        status.put("problem", simulation.problem());
        return status;
    }
}
