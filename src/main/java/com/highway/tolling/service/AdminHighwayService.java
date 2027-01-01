package com.highway.tolling.service;

import com.highway.tolling.dto.AdminHighway;
import com.highway.tolling.model.Highway;
import com.highway.tolling.model.HighwayUsage;
import com.highway.tolling.model.Vehicle;
import com.highway.tolling.model.VehicleState;
import com.highway.tolling.repository.HighwayUsageRepository;
import com.highway.tolling.repository.VehicleRepository;
import com.highway.tolling.repository.VehicleStateRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/** The admin's Highways page: what is driven and earned on each highway, and whether it charges. */
@Service
public class AdminHighwayService {

    private final HighwayService highwayService;
    private final HighwayUsageRepository usage;
    private final VehicleRepository vehicles;
    private final VehicleStateRepository states;
    private final HighwayDetectionService detection;
    private final HighwayStateProcessor processor;

    public AdminHighwayService(HighwayService highwayService, HighwayUsageRepository usage, VehicleRepository vehicles,
            VehicleStateRepository states, HighwayDetectionService detection, HighwayStateProcessor processor) {
        this.highwayService = highwayService;
        this.usage = usage;
        this.vehicles = vehicles;
        this.states = states;
        this.detection = detection;
        this.processor = processor;
    }

    /** In no order. Everything is loaded together, not one highway at a time. */
    @Transactional(readOnly = true)
    public List<AdminHighway> getAll() {
        LocalDateTime startOfMonth = YearMonth.now().atDay(1).atStartOfDay();
        Map<Long, Double> km = new HashMap<>();
        Map<Long, BigDecimal> tolls = new HashMap<>();
        for (Object[] row : usage.sumOfEachHighwaySince(startOfMonth)) {
            Long highwayId = (Long) row[0];
            BigDecimal rate = row[1] == null ? BigDecimal.ZERO : (BigDecimal) row[1];
            km.merge(highwayId, (Double) row[2], Double::sum);
            tolls.merge(highwayId, rate.multiply(BigDecimal.valueOf((Double) row[2])), BigDecimal::add);
        }
        Set<Long> used = usage.findUsedHighways();

        Map<Long, List<HighwayUsage>> open = usage.findOpen().stream()
                .collect(Collectors.groupingBy(HighwayUsage::getHighwayId));
        List<HighwayUsage> trips = open.values().stream().flatMap(List::stream).toList();
        Map<Long, VehicleState> stateOfTrip = states.findByTripIdIn(trips.stream().map(HighwayUsage::getId).toList())
                .stream().collect(Collectors.toMap(VehicleState::getTripId, Function.identity()));
        Map<Long, Vehicle> vehicleById = vehicles.findAllById(trips.stream().map(HighwayUsage::getVehicleId).toList())
                .stream().collect(Collectors.toMap(Vehicle::getVehicleId, Function.identity()));

        List<AdminHighway> all = new ArrayList<>();
        for (Highway highway : highwayService.getAllHighways()) {
            Long id = highway.getHighwayId();
            Road road = detection.roadOf(highway);
            boolean roadKnown = highway.getRoadUpdatedAt() != null;
            all.add(new AdminHighway(id, highway.getHighwayName(), road.lengthKm(), roadKnown,
                    highway.getChargingStoppedAt() == null, highway.getRatePerKmForCar(), highway.getRatePerKmForBike(),
                    highway.getRatePerKmForTruck(), highway.getRatePerKmForBus(), km.getOrDefault(id, 0.0),
                    tolls.getOrDefault(id, BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP), used.contains(id),
                    open.getOrDefault(id, List.of()).stream()
                            .map(trip -> place(trip, vehicleById.get(trip.getVehicleId()), stateOfTrip.get(trip.getId()), road))
                            .filter(Objects::nonNull).toList()));
        }
        return all;
    }

    /** Null if it is not known where the vehicle is */
    private static AdminHighway.OnIt place(HighwayUsage trip, Vehicle vehicle, VehicleState state, Road road) {
        if (vehicle == null || state == null) {
            return null;
        }
        Optional<Double> now = road.kmFromStart(state.getCountedLatitude(), state.getCountedLongitude());
        Optional<Double> entered = road.kmFromStart(trip.getEntryLatitude(), trip.getEntryLongitude());
        return now.map(km -> new AdminHighway.OnIt(vehicle.getVehicleId(), vehicle.getVehicleType(), km,
                entered.isPresent() && entered.get() > km)).orElse(null);
    }

    public void startCharging(Long highwayId) {
        highwayService.setCharging(highwayId, true);
    }

    /**
     * Vehicles on it pay for what they drove so far. Their trips end here and not with their next ping, because
     * charging could have started again by then. Each has its own transaction, so that no ping waits long.
     */
    public void stopCharging(Long highwayId) {
        highwayService.setCharging(highwayId, false);
        for (Long vehicleId : states.findVehiclesOn(highwayId)) {
            processor.endTripOn(highwayId, vehicleId);
        }
    }
}
