package com.highway.iot.service;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.highway.iot.model.VehicleSimulator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Simulator Persistence Service
 * Keeps the route, direction and position of each vehicle in a file, so it continues there after a restart.
 */
@Service
public class SimulatorPersistenceService {

    private static final Logger logger = LoggerFactory.getLogger(SimulatorPersistenceService.class);

    /** Files from before December 2026 have no highwayId. A position without its route is useless. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record SavedPosition(Long vehicleId, Long highwayId, int direction, double km) {
    }

    private final Path file;
    private final ObjectMapper json;

    public SimulatorPersistenceService(@Value("${simulator.state-file}") String file, ObjectMapper json) {
        this.file = Path.of(file); // Spring itself refuses a path that starts with ../
        this.json = json;
    }

    public synchronized void save(Collection<VehicleSimulator> vehicles) {
        List<SavedPosition> positions = vehicles.stream().map(v -> {
            synchronized (v) {
                return new SavedPosition(v.vehicleId(), v.route().highwayId(), v.route().direction(), v.km());
            }
        }).toList();
        try {
            Files.createDirectories(file.toAbsolutePath().getParent());
            Path temporary = file.resolveSibling(file.getFileName() + ".tmp");
            json.writerWithDefaultPrettyPrinter().writeValue(temporary.toFile(), positions);
            Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            logger.warn("Could not save the vehicle positions: {}", e.getMessage());
        }
    }

    public Map<Long, SavedPosition> load() {
        Map<Long, SavedPosition> positions = new HashMap<>();
        if (Files.exists(file)) {
            try {
                for (SavedPosition position : json.readValue(file.toFile(), SavedPosition[].class)) {
                    if (position.vehicleId() != null && position.highwayId() != null) {
                        positions.put(position.vehicleId(), position);
                    }
                }
            } catch (IOException e) {
                logger.warn("Could not read the saved vehicle positions: {}", e.getMessage());
            }
        }
        return positions;
    }
}
