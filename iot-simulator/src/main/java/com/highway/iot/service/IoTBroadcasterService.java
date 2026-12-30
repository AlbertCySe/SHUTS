package com.highway.iot.service;

import com.highway.iot.model.VehicleSimulator;
import com.highway.simulator.entity.VehicleEntity;
import com.highway.simulator.repository.VehicleEntityRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestTemplate;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/**
 * IoT Broadcaster Service
 * Serializes and sends live Vehicle GPS data to the Core project backend API every 2 seconds.
 */
@Service
public class IoTBroadcasterService {

    private final ActiveVehicleRegistry registry;
    private final VehicleEntityRepository vehicleRepo;
    private final NHDetectionService nhDetectionService;

    @Value("${core.api.base:http://localhost:8080}")
    private String coreApiBase;

    @Value("${iot.api-key:}")
    private String apiKey;

    private boolean refusalReported;

    @Autowired
    public IoTBroadcasterService(ActiveVehicleRegistry registry,
                                 VehicleEntityRepository vehicleRepo,
                                 NHDetectionService nhDetectionService) {
        this.registry = registry;
        this.vehicleRepo = vehicleRepo;
        this.nhDetectionService = nhDetectionService;
    }

    @Scheduled(fixedDelayString = "#{@simulatorSettingsService.settings.movement.backendBroadcastIntervalMs}")
    public void sendDataToBackends() {
        if (registry.isEmpty()) return;

        RestTemplate restTemplate = new RestTemplate();
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.set("X-Device-Key", apiKey);
        DateTimeFormatter formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss");

        for (Map.Entry<Long, VehicleSimulator> entry : registry.getAll().entrySet()) {
            VehicleSimulator vehicle = entry.getValue();
            Optional<VehicleEntity> dbV = vehicleRepo.findByCoreVehicleId(entry.getKey());
            
            if (!dbV.isPresent() || !"RUNNING".equals(dbV.get().getCurrentStatus())) continue;
            if (!vehicle.isRouteReady()) continue;

            Map<String, Object> payload = new HashMap<>();
            payload.put("vehicleId", vehicle.getVehicleId());
            payload.put("latitude", vehicle.getCurrentLat());
            payload.put("longitude", vehicle.getCurrentLng());
            payload.put("timestamp", LocalDateTime.now().format(formatter));
            payload.put("speedKmH", vehicle.getCurrentSpeedKmH());
            payload.put("status", vehicle.getCurrentState());
            payload.put("routeName", vehicle.getRouteName());

            String currentNH = nhDetectionService.detectNH(vehicle.getCurrentLat(), vehicle.getCurrentLng());
            payload.put("isHighway", !"LOCAL_ROAD".equals(currentNH));

            HttpEntity<Map<String, Object>> request = new HttpEntity<>(payload, headers);

            try {
                restTemplate.postForEntity(coreApiBase + "/api/iot/data", request, String.class);
            } catch (HttpClientErrorException.Unauthorized | HttpClientErrorException.Forbidden e) {
                if (!refusalReported) {
                    refusalReported = true;
                    System.out.println("⚠️  Main backend refused the GPS data. IOT_API_KEY must be the same in both apps.");
                }
                return;
            } catch (Exception e) {
                // Silently skip if main backend is offline
            }
        }
    }
}
