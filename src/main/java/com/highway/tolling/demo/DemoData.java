package com.highway.tolling.demo;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.highway.tolling.model.*;
import com.highway.tolling.repository.UserRepository;
import com.highway.tolling.repository.VehicleRepository;
import com.highway.tolling.security.PasswordService;
import com.highway.tolling.service.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.io.IOException;
import java.net.InetAddress;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Fills an empty database for demo mode, so that every page has something to show. All people are invented.
 * The passwords are public. They must never work anywhere but on the computer of the person trying the demo.
 */
@Component
@Profile("demo")
public class DemoData implements ApplicationRunner {

    public record Account(String role, String email, String password) {
    }

    /** Also in README.md */
    public static final Account ADMIN = new Account("admin", "admin@shuts.demo", "admin1234");
    public static final Account USER = new Account("user", "user@shuts.demo", "user1234");

    private static final Logger logger = LoggerFactory.getLogger(DemoData.class);
    private static final double AVERAGE_KMH = 70;

    private final ObjectMapper json;
    private final TransactionTemplate transaction;
    private final UserRepository users;
    private final VehicleRepository vehicles;
    private final UserService userService;
    private final PasswordService passwords;
    private final HighwayService highwayService;
    private final HighwayUsageService usageService;
    private final WalletRechargeService recharges;
    private final BillService billService;
    private final VehicleRequestService vehicleRequests;
    private final ProfileUpdateRequestService profileRequests;
    private final AlertService alerts;

    private final Map<String, Highway> highways = new HashMap<>();

    public DemoData(@Value("${server.address:}") String address, @Value("${spring.datasource.url}") String database,
            ObjectMapper json, TransactionTemplate transaction, UserRepository users, VehicleRepository vehicles,
            UserService userService, PasswordService passwords, HighwayService highwayService,
            HighwayUsageService usageService, WalletRechargeService recharges, BillService billService,
            VehicleRequestService vehicleRequests, ProfileUpdateRequestService profileRequests, AlertService alerts)
            throws IOException {
        if (address.isBlank() || !InetAddress.getByName(address).isLoopbackAddress() || !database.startsWith("jdbc:h2:")) {
            throw new IllegalStateException("Demo mode has public passwords, so it only runs on this computer "
                    + "and with its own database. Unset SERVER_ADDRESS and SPRING_DATASOURCE_URL, or do not use demo mode.");
        }
        this.json = json;
        this.transaction = transaction;
        this.users = users;
        this.vehicles = vehicles;
        this.userService = userService;
        this.passwords = passwords;
        this.highwayService = highwayService;
        this.usageService = usageService;
        this.recharges = recharges;
        this.billService = billService;
        this.vehicleRequests = vehicleRequests;
        this.profileRequests = profileRequests;
        this.alerts = alerts;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (users.count() == 0) {
            transaction.executeWithoutResult(status -> fill());
            logger.info("Demo data created");
        }
        logger.info("Demo logins: {} / {} and {} / {}", ADMIN.email(), ADMIN.password(), USER.email(), USER.password());
    }

    private void fill() {
        addHighways();

        User admin = new User("Demo Admin", ADMIN.email(), "9000000000");
        admin.setRole(UserRole.ADMIN);
        admin.setPasswordHash(passwords.hash(ADMIN.password()));
        users.save(admin);

        // Only Asha can log in. Registration number 00 does not exist, so no real vehicle is meant.
        User asha = userService.createUser("Asha Kumar", USER.email(), "9000000001", passwords.hash(USER.password()));
        User ben = userService.createUser("Ben Thomas", "ben@shuts.demo", "9000000002", null);
        User chitra = userService.createUser("Chitra Rao", "chitra@shuts.demo", "9000000003", null);

        Vehicle car = vehicle("TN00AA1001", VehicleType.CAR, asha);
        Vehicle bike = vehicle("TN00AA1002", VehicleType.BIKE, asha);
        Vehicle truck = vehicle("KL00BB2001", VehicleType.TRUCK, ben);
        vehicle("KL00BB2002", VehicleType.BUS, ben);
        Vehicle taxi = vehicle("KA00CC3001", VehicleType.CAR, chitra);
        Vehicle old = vehicle("KA00CC3002", VehicleType.CAR, chitra);
        old.setStatus("INACTIVE");
        vehicles.save(old);

        YearMonth lastMonth = YearMonth.now().minusMonths(1);
        YearMonth before = lastMonth.minusMonths(1);
        trip(car, "Chennai-Bangalore Highway", 0, 12, 139, before.atDay(6).atTime(8, 10));
        trip(bike, "Coimbatore-Salem Highway", 0, 20, 64, before.atDay(17).atTime(17, 30));
        trip(taxi, "Bangalore-Mysore Highway", 0, 8, 104, before.atDay(20).atTime(19, 40));
        trip(car, "Chennai-Bangalore Highway", 1, 40, 122, lastMonth.atDay(4).atTime(7, 45));
        trip(car, "Bangalore-Mysore Highway", 0, 5, 118, lastMonth.atDay(13).atTime(16, 20));
        trip(bike, "Coimbatore-Salem Highway", 1, 30, 58, lastMonth.atDay(22).atTime(9, 5));
        trip(truck, "Kochi-Thrissur Highway", 0, 4, 60, lastMonth.atDay(9).atTime(22, 15));
        trip(taxi, "Bangalore-Mysore Highway", 1, 10, 97, lastMonth.atDay(18).atTime(11, 0));
        trip(car, "Bangalore-Mysore Highway", 1, 15, 86, LocalDateTime.now().minusHours(5));

        // Asha: one paid bill and one to pay. The trips of Ben and Chitra wait for the admin to run billing.
        recharge(asha, 1500);
        billService.billUser(asha.getUserId(), before).ifPresent(bill -> billService.pay(bill.getBillId()));
        billService.billUser(asha.getUserId(), lastMonth);
        recharge(chitra, 200);
        // Costs more than Chitra has, so the payment fails
        billService.billUser(chitra.getUserId(), before).ifPresent(bill -> billService.autoDeduct(bill.getBillId()));

        // Work for the admin
        recharges.requestRecharge(ben.getUserId(), 2000);
        vehicleRequests.submit(Map.of("userId", chitra.getUserId().toString(), "requestType", "ADD",
                "requestedVehicleNumber", "KA00CC3003", "requestedVehicleType", "BIKE", "reason", "Bought a second vehicle"));
        profileRequests.submitRequest(ben.getUserId(), "Ben Thomas", "ben@shuts.demo", "9000000022");
        alerts.raise(truck.getVehicleId(), AnomalyType.SUDDEN_DISCONNECTION, AnomalySeverity.MEDIUM,
                "Example: no GPS data for 30 minutes while on Kochi-Thrissur Highway. The trip was ended there.");

        // One finished request, which also puts a message under Asha's bell
        VehicleRequest sale = vehicleRequests.submit(Map.of("userId", asha.getUserId().toString(), "requestType", "MODIFY",
                "vehicleId", bike.getVehicleId().toString(), "requestedVehicleType", "BIKE", "reason", "Papers renewed"));
        vehicleRequests.approve(sale.getId(), "Papers checked");
    }

    private void addHighways() {
        try {
            for (JsonNode road : json.readTree(new ClassPathResource("roads.json").getInputStream()).path("roads")) {
                Highway highway = highwayService.createHighway(new Highway(road.path("name").asText(),
                        road.at("/start/0").asDouble(), road.at("/start/1").asDouble(),
                        road.at("/end/0").asDouble(), road.at("/end/1").asDouble(),
                        road.at("/ratesPerKm/car").asDouble(), road.at("/ratesPerKm/bike").asDouble(),
                        road.at("/ratesPerKm/truck").asDouble()));
                highways.put(highway.getHighwayName(), highway);
            }
        } catch (IOException e) {
            throw new IllegalStateException("roads.json cannot be read", e);
        }
    }

    private Vehicle vehicle(String number, VehicleType type, User owner) {
        return vehicles.save(new Vehicle(number, type, owner));
    }

    private void recharge(User user, int amount) {
        recharges.approve(recharges.requestRecharge(user.getUserId(), amount).getRequestId(), null);
    }

    /** A finished trip along the real road. direction 0 is the way out, 1 the way back. */
    private void trip(Vehicle vehicle, String highwayName, int direction, double fromKm, double km, LocalDateTime start) {
        Highway highway = highways.get(highwayName);
        Road road = highwayService.getRoad(highway.getHighwayId()).orElseThrow();
        double[] entry = road.pointAt(direction, fromKm);
        double[] exit = road.pointAt(direction, fromKm + km);
        Long id = usageService.startTrip(vehicle, highway, start, entry[0], entry[1], km);
        usageService.closeTrip(id, start.plusSeconds(Math.round(km / AVERAGE_KMH * 3600)), exit[0], exit[1]);
    }
}
