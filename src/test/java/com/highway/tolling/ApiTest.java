package com.highway.tolling;

import com.highway.tolling.model.Highway;
import com.highway.tolling.model.User;
import com.highway.tolling.model.Vehicle;
import com.highway.tolling.model.VehicleType;
import com.highway.tolling.model.Wallet;
import com.highway.tolling.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * Base for tests that call the real API against an in-memory database.
 * Each test starts with empty tables and calls the API as an admin. All people and vehicles are invented.
 */
@SpringBootTest
@ActiveProfiles("test")
public abstract class ApiTest {

    /** Same value as iot.api-key in application-test.properties */
    protected static final String DEVICE_KEY = "test-device-key";

    /** Calls the API as a logged-in admin. AccessTest covers everyone else. */
    protected MockMvc mvc;

    @Autowired protected WebApplicationContext context;
    @Autowired protected PasswordTokenRepository passwordTokens;
    @Autowired protected UserRepository users;
    @Autowired protected VehicleRepository vehicles;
    @Autowired protected HighwayRepository highways;
    @Autowired protected WalletRepository wallets;
    @Autowired protected WalletTransactionRepository transactions;
    @Autowired protected BillRepository bills;
    @Autowired protected HighwayUsageRepository usage;
    @Autowired protected LocationTrackingRepository locations;
    @Autowired protected DataAnomalyRepository anomalies;
    @Autowired protected VehicleStateRepository states;
    @Autowired protected HighwayPathRepository paths;
    @Autowired protected WalletRechargeRequestRepository recharges;
    @Autowired protected ProfileUpdateRequestRepository profileRequests;
    @Autowired protected VehicleRequestRepository vehicleRequests;
    @Autowired protected UserNotificationRepository notifications;

    @BeforeEach
    void actAsAdmin() {
        mvc = MockMvcBuilders.webAppContextSetup(context)
                .defaultRequest(get("/").with(SecurityMockMvcRequestPostProcessors.user("test-admin").roles("ADMIN")).with(csrf()))
                .apply(springSecurity())
                .build();
    }

    @BeforeEach
    void emptyTables() {
        passwordTokens.deleteAll();
        recharges.deleteAll();
        profileRequests.deleteAll();
        vehicleRequests.deleteAll();
        notifications.deleteAll();
        anomalies.deleteAll();
        locations.deleteAll();
        usage.deleteAll();
        bills.deleteAll();
        transactions.deleteAll();
        wallets.deleteAll();
        vehicles.deleteAll();
        states.deleteAll();
        paths.deleteAll();
        highways.deleteAll();
        users.deleteAll();
    }

    protected User user(String name) {
        return users.save(new User(name, name.toLowerCase() + "@example.test", "9000000001"));
    }

    protected Vehicle car(String number, User owner) {
        return vehicles.save(new Vehicle(number, VehicleType.CAR, owner));
    }

    protected Wallet wallet(User owner, double balance) {
        return wallets.save(new Wallet(owner, BigDecimal.valueOf(balance), BigDecimal.ZERO));
    }

    /** Runs north from (10, 78) to (11, 78). Rates per km: car 2, bike 1, truck 4. */
    protected Highway highway() {
        return highways.save(new Highway("NH Test", 10.0, 78.0, 11.0, 78.0, 2.0, 1.0, 4.0));
    }

    protected ResultActions postJson(String url, String body) throws Exception {
        return mvc.perform(post(url).contentType(MediaType.APPLICATION_JSON).content(body));
    }

    protected ResultActions ping(Vehicle vehicle, double lat, double lon, LocalDateTime at) throws Exception {
        return mvc.perform(post("/api/iot/data").header("X-Device-Key", DEVICE_KEY)
                .contentType(MediaType.APPLICATION_JSON).content("""
                {"vehicleId": %d, "latitude": %s, "longitude": %s, "timestamp": "%s"}
                """.formatted(vehicle.getVehicleId(), lat, lon, at.truncatedTo(ChronoUnit.SECONDS))));
    }
}
