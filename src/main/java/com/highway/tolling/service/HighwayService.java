package com.highway.tolling.service;

import java.time.LocalDateTime;
import com.highway.tolling.model.HighwayPath;
import com.highway.tolling.repository.HighwayPathRepository;
import com.highway.tolling.repository.HighwayUsageRepository;
import com.highway.tolling.model.Highway;
import com.highway.tolling.repository.HighwayRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.NoSuchElementException;
import java.util.Optional;

/**
 * Highway Service Class
 * Contains business logic for highway operations
 */
@Service
public class HighwayService {

    private final HighwayRepository highwayRepository;
    private final HighwayUsageRepository usageRepository;
    private final HighwayPathRepository pathRepository;
    private final RoadFinder roadFinder;
    private final HighwayDetectionService detection;

    @Autowired
    public HighwayService(HighwayRepository highwayRepository, HighwayUsageRepository usageRepository,
            HighwayPathRepository pathRepository, RoadFinder roadFinder, HighwayDetectionService detection) {
        this.pathRepository = pathRepository;
        this.roadFinder = roadFinder;
        this.detection = detection;
        this.usageRepository = usageRepository;
        this.highwayRepository = highwayRepository;
    }

    /**
     * Create a new highway
     * 
     * @param highway the highway to create
     * @return the created highway
     */
    public Highway createHighway(Highway highway) {
        // Check if highway already exists
        if (highwayRepository.existsByHighwayName(highway.getHighwayName())) {
            throw new RuntimeException("Highway with name " + highway.getHighwayName() + " already exists");
        }
        highway.setHighwayId(null); // always a new row, whatever the request says
        highway = highwayRepository.save(highway);
        findRoad(highway);
        return highway;
    }

    /**
     * Get all highways
     * 
     * @return list of all highways
     */
    public List<Highway> getAllHighways() {
        return highwayRepository.findAll();
    }

    /**
     * Get a highway by ID
     * 
     * @param highwayId the highway ID
     * @return Optional containing the highway if found
     */
    public Optional<Highway> getHighwayById(Long highwayId) {
        return highwayRepository.findById(highwayId);
    }

    /**
     * Get a highway by name
     * 
     * @param highwayName the highway name
     * @return Optional containing the highway if found
     */
    public Optional<Highway> getHighwayByName(String highwayName) {
        return highwayRepository.findByHighwayName(highwayName);
    }

    /**
     * Update highway information
     * 
     * @param highwayId      the highway ID
     * @param updatedHighway the updated highway data
     * @return the updated highway
     */
    public Highway updateHighway(Long highwayId, Highway updatedHighway) {
        Highway highway = highwayRepository.findById(highwayId)
                .orElseThrow(() -> new RuntimeException("Highway not found with id: " + highwayId));

        boolean moved = !highway.getStartLatitude().equals(updatedHighway.getStartLatitude())
                || !highway.getStartLongitude().equals(updatedHighway.getStartLongitude())
                || !highway.getEndLatitude().equals(updatedHighway.getEndLatitude())
                || !highway.getEndLongitude().equals(updatedHighway.getEndLongitude());

        highway.setHighwayName(updatedHighway.getHighwayName());
        highway.setStartLatitude(updatedHighway.getStartLatitude());
        highway.setStartLongitude(updatedHighway.getStartLongitude());
        highway.setEndLatitude(updatedHighway.getEndLatitude());
        highway.setEndLongitude(updatedHighway.getEndLongitude());
        highway.setRatePerKmForCar(updatedHighway.getRatePerKmForCar());
        highway.setRatePerKmForBike(updatedHighway.getRatePerKmForBike());
        highway.setRatePerKmForTruck(updatedHighway.getRatePerKmForTruck());

        if (moved) {
            highway.setRoad(null, null); // the old road no longer fits
        }
        highway = highwayRepository.save(highway);
        if (highway.getRoadUpdatedAt() == null) {
            findRoad(highway);
        }
        return highway;
    }

    /**
     * Look up the real road again, for example after the route server was unreachable
     *
     * @return the highway, or empty if no road was found
     */
    public Optional<Highway> findRoad(Long highwayId) {
        Highway highway = highwayRepository.findById(highwayId)
                .orElseThrow(() -> new NoSuchElementException("Highway not found."));
        return findRoad(highway) ? Optional.of(highway) : Optional.empty();
    }

    private boolean findRoad(Highway highway) {
        Optional<Road> road = roadFinder.find(highway);
        road.ifPresent(found -> saveRoad(highway, found));
        return road.isPresent();
    }

    /** Gives the sample highways their real road, without using the network. */
    public int addKnownRoads() {
        int added = 0;
        for (Highway highway : highwayRepository.findAll()) {
            Optional<Road> road = highway.getRoadUpdatedAt() == null ? roadFinder.findKnown(highway) : Optional.empty();
            if (road.isPresent()) {
                saveRoad(highway, road.get());
                added++;
            }
        }
        return added;
    }

    private void saveRoad(Highway highway, Road road) {
        pathRepository.save(new HighwayPath(highway.getHighwayId(), road.encode()));
        highway.setRoad(LocalDateTime.now(), Math.round(road.lengthKm() * 10) / 10.0);
        highwayRepository.save(highway);
    }

    /** The shape used for detection: the real road, or a straight line if it is not known */
    public Optional<Road> getRoad(Long highwayId) {
        return highwayRepository.findById(highwayId).map(detection::roadOf);
    }

    /**
     * Delete a highway
     * 
     * @param highwayId the highway ID to delete
     */
    public void deleteHighway(Long highwayId) {
        if (!highwayRepository.existsById(highwayId)) {
            throw new RuntimeException("Highway not found with id: " + highwayId);
        }
        if (usageRepository.existsByHighwayId(highwayId)) {
            throw new IllegalStateException("This highway has recorded trips, so it cannot be deleted.");
        }
        highwayRepository.deleteById(highwayId);
        if (pathRepository.existsById(highwayId)) {
            pathRepository.deleteById(highwayId);
        }
    }
}
