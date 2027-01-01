package com.highway.tolling.service;

import com.highway.tolling.model.Highway;
import com.highway.tolling.model.HighwayUsage;
import com.highway.tolling.model.Vehicle;
import com.highway.tolling.model.VehicleState;
import com.highway.tolling.model.VehicleType;
import com.highway.tolling.repository.HighwayRepository;
import com.highway.tolling.repository.HighwayUsageRepository;
import com.highway.tolling.repository.VehicleRepository;
import com.highway.tolling.repository.VehicleStateRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Lists trips the way people read them: which road, from where to where, and what it cost. */
@Service
public class TripService {

    private static final int MAX_LATEST = 50;
    private static final int MAX_OF_VEHICLE = 1000;

    /**
     * One trip. leftAt is null while the vehicle is still driving. The kilometres count from the end of the
     * road where the vehicle's direction begins; they are null when the place is unknown, as for old sample trips.
     */
    public record Trip(Long id, String vehicleNumber, VehicleType vehicleType, String highwayName,
            LocalDateTime enteredAt, LocalDateTime leftAt, double distanceKm, BigDecimal ratePerKm,
            BigDecimal amount, Long billId, Double fromKm, Double toKm, Double roadKm) {
    }

    /** The highway of a trip, and where the trip began and ended so far, as [latitude, longitude]. Both null if unknown. */
    public record Route(Long highwayId, String highwayName, double[] from, double[] to) {
    }

    private final HighwayUsageRepository usage;
    private final HighwayUsageService usageService;
    private final VehicleRepository vehicles;
    private final HighwayRepository highways;
    private final VehicleStateRepository states;
    private final HighwayDetectionService detection;

    public TripService(HighwayUsageRepository usage, HighwayUsageService usageService, VehicleRepository vehicles,
            HighwayRepository highways, VehicleStateRepository states, HighwayDetectionService detection) {
        this.usage = usage;
        this.usageService = usageService;
        this.vehicles = vehicles;
        this.highways = highways;
        this.states = states;
        this.detection = detection;
    }

    /** Trips in progress first, then the newest. */
    public List<Trip> latest(Long userId, int limit) {
        return describe(usage.findLatestOfUser(userId, PageRequest.of(0, Math.max(1, Math.min(limit, MAX_LATEST)))));
    }

    /** The same for one vehicle, also trips of earlier owners. */
    public List<HighwayUsage> latestOfVehicle(Long vehicleId, int limit) {
        return usage.findLatestOfVehicle(vehicleId, PageRequest.of(0, Math.max(1, Math.min(limit, MAX_OF_VEHICLE))));
    }

    /** All trips that began in the month, newest first. */
    public List<Trip> ofMonth(Long userId, YearMonth month) {
        return describe(usageService.getMonthlyUsageForUser(userId, month).stream()
                .filter(trip -> trip.getDistanceTraveled() > 0)
                .sorted(Comparator.comparing(HighwayUsage::getEntryTimestamp).reversed()).toList());
    }

    /** The months that have trips, newest first. */
    public List<YearMonth> months(Long userId) {
        return usage.findMonthsOfUser(userId).stream().map(month -> YearMonth.of(month / 100, month % 100))
                .sorted(Comparator.reverseOrder()).toList();
    }

    /** The newest trip of each vehicle that has one, by vehicle ID. */
    public Map<Long, Trip> latestOfEachVehicle() {
        List<HighwayUsage> trips = usage.findLatestOfEachVehicle();
        List<Trip> described = describe(trips);
        Map<Long, Trip> latest = new HashMap<>();
        for (int i = 0; i < trips.size(); i++) {
            latest.put(trips.get(i).getVehicleId(), described.get(i));
        }
        return latest;
    }

    public List<Trip> describe(List<HighwayUsage> trips) {
        Map<Long, Vehicle> vehicleById = vehicles.findAllById(ids(trips, HighwayUsage::getVehicleId)).stream()
                .collect(Collectors.toMap(Vehicle::getVehicleId, Function.identity()));
        Map<Long, Highway> highwayById = highways.findAllById(ids(trips, HighwayUsage::getHighwayId)).stream()
                .collect(Collectors.toMap(Highway::getHighwayId, Function.identity()));
        return trips.stream().map(trip -> describe(trip, vehicleById.get(trip.getVehicleId()),
                highwayById.get(trip.getHighwayId()))).toList();
    }

    private static List<Long> ids(List<HighwayUsage> trips, Function<HighwayUsage, Long> id) {
        return trips.stream().map(id).distinct().toList();
    }

    private Trip describe(HighwayUsage trip, Vehicle vehicle, Highway highway) {
        Road.Stretch stretch = highway == null ? null : stretch(trip, highway);
        return new Trip(trip.getId(),
                vehicle == null ? "Deleted vehicle" : vehicle.getVehicleNumber(),
                vehicle == null ? null : vehicle.getVehicleType(),
                highway == null ? "Deleted highway" : highway.getHighwayName(),
                trip.getEntryTimestamp(), trip.getExitTimestamp(), trip.getDistanceTraveled(), trip.getRatePerKm(),
                trip.toll().setScale(2, RoundingMode.HALF_UP), trip.getBillId(),
                stretch == null ? null : stretch.fromKm(),
                stretch == null ? null : stretch.toKm(),
                stretch == null ? null : stretch.roadKm());
    }

    /** Empty if the highway no longer exists. */
    public Optional<Route> route(HighwayUsage trip) {
        return highways.findById(trip.getHighwayId()).map(highway -> {
            double[] end = stretch(trip, highway) == null ? null : end(trip);
            return new Route(highway.getHighwayId(), highway.getHighwayName(),
                    end == null ? null : new double[] { trip.getEntryLatitude(), trip.getEntryLongitude() }, end);
        });
    }

    /** Old sample trips have points that do not belong to their distance. Showing those would look like a wrong bill. */
    private static boolean fits(Road.Stretch stretch, double distanceKm) {
        return Math.abs(stretch.toKm() - stretch.fromKm() - distanceKm) <= Math.max(1, distanceKm * 0.1);
    }

    private Road.Stretch stretch(HighwayUsage trip, Highway highway) {
        double[] end = end(trip);
        if (end == null) {
            return null;
        }
        return detection.roadOf(highway).stretch(trip.getEntryLatitude(), trip.getEntryLongitude(), end[0], end[1])
                .filter(stretch -> fits(stretch, trip.getDistanceTraveled())).orElse(null);
    }

    /** Where the trip ended, or for one in progress up to where distance has been counted, so that place and price belong together. */
    private double[] end(HighwayUsage trip) {
        Double lat = trip.getExitLatitude();
        Double lon = trip.getExitLongitude();
        if (trip.isActive()) {
            VehicleState state = states.findById(trip.getVehicleId()).orElse(null);
            if (state == null || !trip.getId().equals(state.getTripId())) {
                return null;
            }
            lat = state.getCountedLatitude();
            lon = state.getCountedLongitude();
        }
        return lat == null || lon == null ? null : new double[] { lat, lon };
    }
}
