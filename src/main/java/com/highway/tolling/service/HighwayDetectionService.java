package com.highway.tolling.service;

import com.highway.tolling.model.Highway;
import com.highway.tolling.model.HighwayPath;
import com.highway.tolling.repository.HighwayPathRepository;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Highway Detection Service
 * Finds the highway a GPS point is on, by its distance to the road.
 */
@Service
public class HighwayDetectionService {

    /** A road, and the version of the highway it was loaded for. */
    private record CachedRoad(List<Object> version, Road road) {
    }

    private final HighwayPathRepository paths;
    private final Map<Long, CachedRoad> cache = new ConcurrentHashMap<>();

    public HighwayDetectionService(HighwayPathRepository paths) {
        this.paths = paths;
    }

    /** The closest highway within reach, if any. */
    public Optional<Highway> findHighway(double lat, double lon, List<Highway> highways) {
        Highway closest = null;
        double best = Road.ON_ROAD_METERS;
        for (Highway highway : highways) {
            double distance = roadOf(highway).distanceMeters(lat, lon);
            if (distance < best) {
                best = distance;
                closest = highway;
            }
        }
        return Optional.ofNullable(closest);
    }

    /** The shape of a highway. Without a known road, the straight line between its two ends. */
    public Road roadOf(Highway highway) {
        List<Object> version = List.of(highway.getStartLatitude(), highway.getStartLongitude(),
                highway.getEndLatitude(), highway.getEndLongitude(), String.valueOf(highway.getRoadUpdatedAt()));
        CachedRoad cached = cache.get(highway.getHighwayId());
        if (cached == null || !cached.version.equals(version)) {
            cached = new CachedRoad(version, load(highway));
            cache.put(highway.getHighwayId(), cached);
        }
        return cached.road;
    }

    private Road load(Highway highway) {
        if (highway.getRoadUpdatedAt() != null) {
            Optional<HighwayPath> path = paths.findById(highway.getHighwayId());
            if (path.isPresent()) {
                return Road.decode(path.get().getPoints());
            }
        }
        return new Road(List.of(List.of(
                new double[] { highway.getStartLatitude(), highway.getStartLongitude() },
                new double[] { highway.getEndLatitude(), highway.getEndLongitude() })));
    }
}
