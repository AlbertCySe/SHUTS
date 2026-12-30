package com.highway.iot.service;

import com.highway.iot.model.Route;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Route Service
 * The routes are the highways of the main backend, in both directions, so vehicles drive exactly where tolls are due.
 */
@Service
public class RouteService {

    /** A route that starts this close to where another ends continues it. */
    private static final double SAME_PLACE_KM = 5;

    private final BackendClient backend;
    private volatile Map<BackendClient.HighwayInfo, List<Route>> routes = Map.of();

    public RouteService(BackendClient backend) {
        this.backend = backend;
    }

    /** Loads new and changed highways. The others keep their Route objects. */
    public void update() {
        Map<BackendClient.HighwayInfo, List<Route>> updated = new HashMap<>();
        for (BackendClient.HighwayInfo highway : backend.highways()) {
            List<Route> known = routes.get(highway);
            updated.put(highway, known != null ? known : load(highway));
        }
        routes = updated;
    }

    private List<Route> load(BackendClient.HighwayInfo highway) {
        List<List<double[]>> lines = backend.road(highway.highwayId()).lines();
        String back = highway.highwayName() + " (return)";
        List<double[]> wayBack = lines.get(lines.size() - 1);
        if (lines.size() == 1) { // the same line driven the other way
            wayBack = new ArrayList<>(wayBack);
            Collections.reverse(wayBack);
        }
        return List.of(new Route(highway.highwayId(), 0, highway.highwayName(), lines.get(0), lines),
                new Route(highway.highwayId(), 1, back, wayBack, lines));
    }

    public List<Route> all() {
        return routes.values().stream().flatMap(List::stream)
                .sorted(Comparator.comparing(Route::direction).thenComparing(Route::highwayId)).toList();
    }

    /** @return null if the highway no longer exists */
    public Route find(long highwayId, int direction) {
        return all().stream().filter(r -> r.highwayId() == highwayId && r.direction() == direction)
                .findFirst().orElse(null);
    }

    /** A random route that starts where this one ends. There is always one: the way back. */
    public Route next(Route finished) {
        double[] end = finished.at(finished.lengthKm());
        List<Route> all = all();
        List<Route> choices = new ArrayList<>(all.stream()
                .filter(r -> Route.distanceKm(r.start(), end) <= SAME_PLACE_KM).toList());
        // A road of a few kilometres starts near its own end
        choices.removeIf(r -> r.highwayId() == finished.highwayId() && r.direction() == finished.direction());
        if (choices.isEmpty()) {
            return all.stream().min(Comparator.comparing(r -> Route.distanceKm(r.start(), end))).orElse(finished);
        }
        return choices.get(ThreadLocalRandom.current().nextInt(choices.size()));
    }
}
