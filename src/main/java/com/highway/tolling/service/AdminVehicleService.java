package com.highway.tolling.service;

import com.highway.tolling.dto.AdminVehicle;
import com.highway.tolling.model.DataAnomaly;
import com.highway.tolling.model.User;
import com.highway.tolling.model.Vehicle;
import com.highway.tolling.model.VehicleRequest;
import com.highway.tolling.model.VehicleState;
import com.highway.tolling.model.VehicleType;
import com.highway.tolling.repository.HighwayUsageRepository;
import com.highway.tolling.repository.UserRepository;
import com.highway.tolling.repository.VehicleRepository;
import com.highway.tolling.repository.VehicleRequestRepository;
import com.highway.tolling.repository.VehicleStateRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** All vehicles with what they are doing, for the admin's Vehicles page. */
@Service
public class AdminVehicleService {

    private final VehicleRepository vehicles;
    private final VehicleStateRepository states;
    private final VehicleRequestRepository requests;
    private final UserRepository users;
    private final HighwayUsageRepository usage;
    private final TripService tripService;
    private final AlertService alertService;

    public AdminVehicleService(VehicleRepository vehicles, VehicleStateRepository states, VehicleRequestRepository requests,
            UserRepository users, HighwayUsageRepository usage, TripService tripService, AlertService alertService) {
        this.vehicles = vehicles;
        this.states = states;
        this.requests = requests;
        this.users = users;
        this.usage = usage;
        this.tripService = tripService;
        this.alertService = alertService;
    }

    /** In no order. Everything is loaded together, not one vehicle at a time. */
    @Transactional(readOnly = true)
    public List<AdminVehicle> getAll() {
        Map<Long, VehicleState> stateOf = states.findAll().stream()
                .collect(Collectors.toMap(VehicleState::getVehicleId, Function.identity()));
        Map<Long, TripService.Trip> lastTrips = tripService.latestOfEachVehicle();
        Map<Long, Double> kmThisMonth = usage.sumOfEachVehicleSince(YearMonth.now().atDay(1).atStartOfDay()).stream()
                .collect(Collectors.toMap(row -> (Long) row[0], row -> (Double) row[1]));
        Set<Long> driving = usage.findVehiclesDriving();
        Map<Long, List<DataAnomaly>> alerts = alertService.getOpen().stream()
                .collect(Collectors.groupingBy(DataAnomaly::getVehicleId));

        List<VehicleRequest> waiting = requests.findByStatusOrderByCreatedAtDesc(VehicleRequest.RequestStatus.PENDING);
        Map<Long, VehicleRequest> requestFor = waiting.stream().filter(request -> request.getVehicleId() != null)
                .collect(Collectors.toMap(VehicleRequest::getVehicleId, Function.identity(), (newest, older) -> newest));
        Map<Long, User> people = users.findAllById(waiting.stream()
                .flatMap(request -> Stream.of(request.getUserId(), request.getNewOwnerUserId()))
                .filter(Objects::nonNull).collect(Collectors.toSet())).stream()
                .collect(Collectors.toMap(User::getUserId, Function.identity()));

        List<AdminVehicle> all = new ArrayList<>();
        for (Vehicle vehicle : vehicles.findAll()) {
            Long id = vehicle.getVehicleId();
            TripService.Trip trip = lastTrips.get(id);
            all.add(new AdminVehicle(id, vehicle.getVehicleNumber(), vehicle.getVehicleType(), vehicle.getStatus(),
                    vehicle.getUser().getName(), vehicle.getUser().getEmail(), driving.contains(id),
                    lastSeen(stateOf.get(id), trip), kmThisMonth.getOrDefault(id, 0.0),
                    trip == null || trip.toKm() == null ? null
                            : new AdminVehicle.Place(trip.highwayName(), trip.toKm(), trip.roadKm()),
                    alerts.getOrDefault(id, List.of()).stream().map(alert -> new AdminVehicle.Alert(alert.getId(),
                            alert.getAnomalyType(), alert.getDescription())).toList(),
                    describe(requestFor.get(id), people)));
        }
        for (VehicleRequest request : waiting) {
            if (request.getRequestType() == VehicleRequest.RequestType.ADD) {
                User owner = people.get(request.getUserId());
                all.add(new AdminVehicle(null, request.getRequestedVehicleNumber(),
                        VehicleType.find(request.getRequestedVehicleType()).orElse(null), null,
                        owner == null ? null : owner.getName(), owner == null ? null : owner.getEmail(), false, null, 0,
                        null, List.of(), describe(request, people)));
            }
        }
        return all;
    }

    /** Vehicles that have sent nothing since VehicleState exists still have their old trips. */
    private static LocalDateTime lastSeen(VehicleState state, TripService.Trip lastTrip) {
        if (state != null && state.getLastPingAt() != null) {
            return state.getLastPingAt();
        }
        return lastTrip == null ? null : lastTrip.leftAt() == null ? lastTrip.enteredAt() : lastTrip.leftAt();
    }

    private static AdminVehicle.Request describe(VehicleRequest request, Map<Long, User> people) {
        if (request == null) {
            return null;
        }
        User buyer = people.get(request.getNewOwnerUserId());
        return new AdminVehicle.Request(request.getId(), request.getRequestType(), request.getCreatedAt(),
                buyer == null ? null : buyer.getName());
    }
}
