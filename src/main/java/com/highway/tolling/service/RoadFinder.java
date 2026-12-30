package com.highway.tolling.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.highway.tolling.model.Highway;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.client.RestTemplateBuilder;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

import java.io.IOException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Finds the real road between the two ends of a highway: first in roads.json, which holds the sample highways,
 * then on an OSRM route server. Only the two end points are sent.
 */
@Component
public class RoadFinder {

    private static final Logger logger = LoggerFactory.getLogger(RoadFinder.class);
    private static final double SAME_PLACE_DEGREES = 0.0001;
    /** The route server moves each end to the nearest road. Further than this, it is not the same place. */
    private static final double MAX_SNAP_METERS = 2000;

    private record KnownRoad(double[] ends, Road road) {
    }

    private final List<KnownRoad> knownRoads = new ArrayList<>();
    private final RestTemplate http;
    private final String url;

    public RoadFinder(@Value("${routing.url:}") String url, ObjectMapper json, RestTemplateBuilder http) throws IOException {
        this.url = url;
        this.http = http.setConnectTimeout(Duration.ofSeconds(5)).setReadTimeout(Duration.ofSeconds(15)).build();
        for (JsonNode entry : json.readTree(new ClassPathResource("roads.json").getInputStream()).path("roads")) {
            List<String> lines = new ArrayList<>();
            entry.path("lines").forEach(line -> lines.add(line.asText()));
            knownRoads.add(new KnownRoad(new double[] {
                    entry.at("/start/0").asDouble(), entry.at("/start/1").asDouble(),
                    entry.at("/end/0").asDouble(), entry.at("/end/1").asDouble() },
                    Road.decode(String.join("\n", lines))));
        }
    }

    public Optional<Road> findKnown(Highway highway) {
        double[] ends = ends(highway);
        for (KnownRoad known : knownRoads) {
            boolean same = true;
            for (int i = 0; i < ends.length; i++) {
                same &= Math.abs(ends[i] - known.ends[i]) < SAME_PLACE_DEGREES;
            }
            if (same) {
                return Optional.of(known.road);
            }
        }
        return Optional.empty();
    }

    /** Empty if the route server is off, unreachable or knows no road there. */
    public Optional<Road> find(Highway highway) {
        Optional<Road> known = findKnown(highway);
        if (known.isPresent() || url.isBlank()) {
            return known;
        }
        double[] ends = ends(highway);
        try {
            return Optional.of(new Road(List.of(
                    route(ends[0], ends[1], ends[2], ends[3]),
                    route(ends[2], ends[3], ends[0], ends[1]))));
        } catch (Exception e) {
            logger.warn("No road found for highway {}: {}", highway.getHighwayName(), e.getMessage());
            return Optional.empty();
        }
    }

    private List<double[]> route(double fromLat, double fromLon, double toLat, double toLon) {
        JsonNode answer = http.getForObject(url + "/route/v1/driving/" + fromLon + "," + fromLat + ";" + toLon + "," + toLat
                + "?overview=full&geometries=geojson", JsonNode.class);
        for (JsonNode end : answer.path("waypoints")) {
            if (end.path("distance").asDouble() > MAX_SNAP_METERS) {
                throw new IllegalStateException("an end point is not near a road");
            }
        }
        List<double[]> points = new ArrayList<>();
        for (JsonNode point : answer.at("/routes/0/geometry/coordinates")) {
            points.add(new double[] { point.get(1).asDouble(), point.get(0).asDouble() });
        }
        return points;
    }

    private static double[] ends(Highway h) {
        return new double[] { h.getStartLatitude(), h.getStartLongitude(), h.getEndLatitude(), h.getEndLongitude() };
    }
}
