package com.highway.tolling.service;

import com.highway.tolling.dto.HighwayForms;
import java.time.LocalDateTime;
import com.highway.tolling.model.HighwayPath;
import com.highway.tolling.repository.HighwayPathRepository;
import com.highway.tolling.repository.HighwayUsageRepository;
import com.highway.tolling.model.Highway;
import com.highway.tolling.repository.HighwayRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.NoSuchElementException;
import java.util.Optional;

/**
 * Highway Service Class
 * Contains business logic for highway operations
 */
@Service
public class HighwayService {

    private static final double MIN_LENGTH_KM = 1;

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

    /** An admin adds a highway. Nobody pays there until charging is started. */
    public Highway addHighway(HighwayForms.NewHighway form) {
        String name = form.highwayName().trim();
        if (highwayRepository.existsByHighwayNameIgnoreCase(name)) {
            throw new IllegalArgumentException("There is already a highway with this name.");
        }
        checkPoint(form.startLatitude(), form.startLongitude());
        checkPoint(form.endLatitude(), form.endLongitude());
        if (DistanceCalculatorService.haversineKm(form.startLatitude(), form.startLongitude(),
                form.endLatitude(), form.endLongitude()) < MIN_LENGTH_KM) {
            throw new IllegalArgumentException("The two points must be at least 1 km apart.");
        }
        Highway highway = new Highway();
        highway.setHighwayName(name);
        highway.setStartLatitude(form.startLatitude());
        highway.setStartLongitude(form.startLongitude());
        highway.setEndLatitude(form.endLatitude());
        highway.setEndLongitude(form.endLongitude());
        setPrices(highway, form.prices());
        highway.setChargingStoppedAt(LocalDateTime.now());
        return createHighway(highway);
    }

    private static void checkPoint(Double latitude, Double longitude) {
        if (latitude == null || longitude == null || !(Math.abs(latitude) <= 90) || !(Math.abs(longitude) <= 180)) {
            throw new IllegalArgumentException("Enter both points as latitude and longitude, like 10.7905, 78.7047.");
        }
    }

    private static void setPrices(Highway highway, HighwayForms.Prices prices) {
        highway.setRatePerKmForCar(prices.ratePerKmForCar().doubleValue());
        highway.setRatePerKmForBike(prices.ratePerKmForBike().doubleValue());
        highway.setRatePerKmForTruck(prices.ratePerKmForTruck().doubleValue());
        highway.setRatePerKmForBus(prices.ratePerKmForBus().doubleValue());
    }

    /** Saves a highway and looks up its road */
    public Highway createHighway(Highway highway) {
        highway = highwayRepository.save(highway);
        findRoad(highway);
        return highway;
    }

    /** Trips that have begun keep their price. */
    @Transactional
    public Highway changePrices(Long highwayId, HighwayForms.Prices prices) {
        Highway highway = find(highwayId);
        setPrices(highway, prices);
        return highwayRepository.save(highway);
    }

    /** Trips in progress are not ended here, see AdminHighwayService. */
    @Transactional
    public void setCharging(Long highwayId, boolean charging) {
        Highway highway = find(highwayId);
        if (charging != (highway.getChargingStoppedAt() == null)) {
            highway.setChargingStoppedAt(charging ? null : LocalDateTime.now());
            highwayRepository.save(highway);
        }
    }

    private Highway find(Long highwayId) {
        return highwayRepository.findById(highwayId)
                .orElseThrow(() -> new NoSuchElementException("This highway does not exist any more."));
    }

    public List<Highway> getChargingHighways() {
        return highwayRepository.findByChargingStoppedAtIsNull();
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
     * Look up the real road again, for example after the route server was unreachable
     *
     * @return the highway, or empty if no road was found
     */
    public Optional<Highway> findRoad(Long highwayId) {
        Highway highway = find(highwayId);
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

    /** Only possible while nobody can start a trip there, and if nobody ever did */
    @Transactional
    public void deleteHighway(Long highwayId) {
        Highway highway = find(highwayId);
        if (usageRepository.existsByHighwayId(highwayId)) {
            throw new IllegalArgumentException("This highway has recorded trips, so it cannot be deleted.");
        }
        if (highway.getChargingStoppedAt() == null) {
            throw new IllegalArgumentException("Stop charging on this highway before you delete it.");
        }
        pathRepository.findById(highwayId).ifPresent(pathRepository::delete);
        highwayRepository.delete(highway);
    }
}
