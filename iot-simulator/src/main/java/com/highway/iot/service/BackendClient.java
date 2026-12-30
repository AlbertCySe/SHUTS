package com.highway.iot.service;

import com.highway.iot.model.Ping;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.client.RestTemplateBuilder;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

import java.time.Duration;
import java.util.List;

/** Calls to the main backend. They throw RestClientException if it is down or refuses. */
@Component
public class BackendClient {

    /** ownerId and status as in the main backend, for example ACTIVE or SCRAPPED */
    public record VehicleInfo(Long vehicleId, String vehicleNumber, String vehicleType, Long ownerId, String status) {
    }

    /** roadUpdatedAt changes when the shape of the road does */
    public record HighwayInfo(Long highwayId, String highwayName, Double startLatitude, Double startLongitude,
            Double endLatitude, Double endLongitude, String roadUpdatedAt) {
    }

    /** One line of [latitude, longitude] points per driving direction */
    public record RoadShape(List<List<double[]>> lines) {
    }

    private final RestTemplate http;
    private final HttpHeaders headers = new HttpHeaders();
    private final String address;

    public BackendClient(@Value("${core.api.base}") String address, @Value("${iot.api-key:}") String apiKey,
            RestTemplateBuilder builder) {
        this.address = address;
        this.http = builder.setConnectTimeout(Duration.ofSeconds(2)).setReadTimeout(Duration.ofSeconds(10)).build();
        headers.set("X-Device-Key", apiKey);
    }

    public String address() {
        return address;
    }

    public List<VehicleInfo> vehicles() {
        return List.of(get("/api/vehicles", VehicleInfo[].class));
    }

    public List<HighwayInfo> highways() {
        return List.of(get("/api/highways", HighwayInfo[].class));
    }

    public RoadShape road(long highwayId) {
        return get("/api/highways/" + highwayId + "/road", RoadShape.class);
    }

    public void send(Ping ping) {
        http.postForEntity(address + "/api/iot/data", new HttpEntity<>(ping, headers), String.class);
    }

    private <T> T get(String path, Class<T> type) {
        return http.exchange(address + path, HttpMethod.GET, new HttpEntity<>(headers), type).getBody();
    }
}
