package com.highway.tolling;

import com.highway.tolling.model.AnomalySeverity;
import com.highway.tolling.model.AnomalyType;
import com.highway.tolling.model.Highway;
import com.highway.tolling.model.HighwayUsage;
import com.highway.tolling.model.User;
import com.highway.tolling.model.UserNotification;
import com.highway.tolling.model.UserRole;
import com.highway.tolling.model.Vehicle;
import com.highway.tolling.model.VehicleRequest;
import com.highway.tolling.service.AlertService;
import com.highway.tolling.service.VehicleService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.closeTo;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.nullValue;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The admin's Vehicles page: the list, pausing and adding a vehicle. */
class AdminVehicleTest extends ApiTest {

    @Autowired private AlertService alerts;
    @Autowired private VehicleService vehicleService;
    @Autowired private TransactionTemplate transaction;

    private User asha;
    private User ben;

    @BeforeEach
    void setUp() {
        asha = users.save(new User("Asha", "asha@example.test", "9000000001"));
        ben = users.save(new User("Ben", "ben@example.test", "9000000002"));
    }

    private ResultActions list() throws Exception {
        return mvc.perform(get("/api/admin/vehicles")).andExpect(status().isOk());
    }

    private ResultActions change(Vehicle vehicle, String way) throws Exception {
        return mvc.perform(post("/api/admin/vehicles/{id}/{way}", vehicle.getVehicleId(), way)
                .header("Origin", "http://localhost:3000"));
    }

    private ResultActions add(Long owner, String number, String type) throws Exception {
        return postJson("/api/users/" + owner + "/vehicles", """
                {"vehicleNumber": "%s", "vehicleType": "%s"}
                """.formatted(number, type));
    }

    private ResultActions ask(User user, String type, String rest) throws Exception {
        return postJson("/api/vehicle-requests", """
                {"userId": "%d", "requestType": "%s", %s}
                """.formatted(user.getUserId(), type, rest)).andExpect(status().isOk());
    }

    private Vehicle reload(Vehicle vehicle) {
        return vehicles.findById(vehicle.getVehicleId()).orElseThrow();
    }

    private List<String> told(User user) {
        return notifications.findByUserIdOrderByCreatedAtDesc(user.getUserId()).stream()
                .map(UserNotification::getTitle).toList();
    }

    /** Along the test highway, which has 111.2 km. `to` is the latitude where the trip ended. */
    private HighwayUsage trip(Vehicle car, Highway highway, LocalDateTime start, double km, Double to) {
        HighwayUsage trip = new HighwayUsage(car, highway, start, 10.0, 78.0);
        trip.setDistanceTraveled(km);
        if (to != null) {
            trip.setExitTimestamp(start.plusHours(1));
            trip.setExitLatitude(to);
            trip.setExitLongitude(78.0);
        }
        return usage.save(trip);
    }

    // ---- The list ----

    @Test
    void aVehicleWithoutDataIsListedToo() throws Exception {
        car("TEST-1", asha);
        list().andExpect(jsonPath("$[0].vehicleNumber").value("TEST-1")).andExpect(jsonPath("$[0].status").value("ACTIVE"))
                .andExpect(jsonPath("$[0].ownerName").value("Asha")).andExpect(jsonPath("$[0].ownerEmail").value("asha@example.test"))
                .andExpect(jsonPath("$[0].driving").value(false)).andExpect(jsonPath("$[0].kmThisMonth").value(0.0))
                .andExpect(jsonPath("$[0].lastSeen").value(nullValue())).andExpect(jsonPath("$[0].place").value(nullValue()))
                .andExpect(jsonPath("$[0].alerts").isEmpty()).andExpect(jsonPath("$[0].request").value(nullValue()));
    }

    @Test
    void aDrivingVehicleIsShownWhereItIsNow() throws Exception {
        highway();
        Vehicle car = car("TEST-1", asha);
        LocalDateTime start = LocalDateTime.now().minusMinutes(20).truncatedTo(ChronoUnit.SECONDS);
        for (int i = 0; i <= 2; i++) {
            ping(car, 10.1 + i * 0.1, 78.0, start.plusMinutes(8L * i)).andExpect(status().isCreated());
        }

        list().andExpect(jsonPath("$[0].driving").value(true))
                .andExpect(jsonPath("$[0].lastSeen").value(startsWith(start.plusMinutes(16).toString())))
                .andExpect(jsonPath("$[0].place.highwayName").value("NH Test"))
                .andExpect(jsonPath("$[0].place.km").value(closeTo(33.4, 0.2)))
                .andExpect(jsonPath("$[0].place.roadKm").value(closeTo(111.2, 0.2)));
    }

    @Test
    void aParkedVehicleIsShownWhereItLeftTheLastHighway() throws Exception {
        Highway highway = highway();
        Vehicle car = car("TEST-1", asha);
        LocalDateTime last = LocalDateTime.now().minusDays(2).truncatedTo(ChronoUnit.SECONDS);
        trip(car, highway, last, 55.6, 10.5);
        trip(car, highway, last.minusDays(3), 11.1, 10.1); // saved later, but older

        list().andExpect(jsonPath("$.length()").value(1)).andExpect(jsonPath("$[0].driving").value(false))
                .andExpect(jsonPath("$[0].place.km").value(closeTo(55.6, 0.2)))
                // No ping was stored, so the end of the trip is the last sign of it
                .andExpect(jsonPath("$[0].lastSeen").value(startsWith(last.plusHours(1).toString())));
    }

    @Test
    void onlyTripsOfThisMonthCount() throws Exception {
        Highway highway = highway();
        LocalDateTime firstOfMonth = YearMonth.now().atDay(1).atStartOfDay();
        Vehicle car = car("TEST-1", asha);
        trip(car, highway, firstOfMonth, 10, 10.1);
        trip(car, highway, firstOfMonth.plusHours(2), 5.5, 10.1);
        trip(car, highway, firstOfMonth.minusSeconds(1), 99, 10.9);

        list().andExpect(jsonPath("$[0].kmThisMonth").value(closeTo(15.5, 0.001)));
    }

    @Test
    void openAlertsAndRequestsAreShown() throws Exception {
        Vehicle car = car("TEST-1", asha);
        alerts.raise(car.getVehicleId(), AnomalyType.SUSPICIOUS_DISTANCE, AnomalySeverity.MEDIUM, "Jumped.");
        alerts.review(anomalies.findAll().get(0).getId());
        alerts.raise(car.getVehicleId(), AnomalyType.SUDDEN_DISCONNECTION, AnomalySeverity.MEDIUM, "Silent.");
        ask(asha, "SELL", "\"vehicleId\": \"%d\", \"newOwnerEmail\": \"ben@example.test\"".formatted(car.getVehicleId()));

        list().andExpect(jsonPath("$[0].alerts[*].type", contains("SUDDEN_DISCONNECTION")))
                .andExpect(jsonPath("$[0].alerts[0].description").value("Silent."))
                .andExpect(jsonPath("$[0].request.type").value("SELL"))
                .andExpect(jsonPath("$[0].request.newOwner").value("Ben"));
    }

    @Test
    void aNewVehicleIsListedWhileItWaits() throws Exception {
        ask(ben, "ADD", "\"requestedVehicleNumber\": \"TN45 CX 2210\", \"requestedVehicleType\": \"TRUCK\"");
        VehicleRequest request = vehicleRequests.findAll().get(0);

        list().andExpect(jsonPath("$[0].vehicleId").value(nullValue())).andExpect(jsonPath("$[0].status").value(nullValue()))
                .andExpect(jsonPath("$[0].vehicleNumber").value("TN45CX2210")).andExpect(jsonPath("$[0].vehicleType").value("TRUCK"))
                .andExpect(jsonPath("$[0].ownerName").value("Ben")).andExpect(jsonPath("$[0].request.id").value(request.getId()));

        request.setRequestedVehicleType("COMMERCIAL"); // accepted by earlier versions
        vehicleRequests.save(request);
        list().andExpect(jsonPath("$[0].vehicleType").value(nullValue()));
    }

    // ---- Pausing ----

    @Test
    void aPausedVehicleIsNotChargedUntilItIsResumed() throws Exception {
        highway();
        Vehicle car = car("TEST-1", asha);
        change(car, "pause").andExpect(status().isOk());
        list().andExpect(jsonPath("$[0].status").value("INACTIVE"));
        LocalDateTime start = LocalDateTime.now().minusMinutes(25);
        ping(car, 10.1, 78.0, start);
        ping(car, 10.2, 78.0, start.plusMinutes(8));
        assertThat(usage.count()).isZero();
        list().andExpect(jsonPath("$[0].alerts[*].type", contains("INACTIVE_VEHICLE")))
                .andExpect(jsonPath("$[0].alerts[0].description").value("The vehicle is paused, but it drives on NH Test. It is not charged."));

        change(car, "resume").andExpect(status().isOk());
        list().andExpect(jsonPath("$[0].alerts").isEmpty());
        ping(car, 10.3, 78.0, start.plusMinutes(16));
        ping(car, 10.4, 78.0, start.plusMinutes(24));
        assertThat(usage.findAll()).singleElement().satisfies(
                trip -> assertThat(trip.getDistanceTraveled()).isCloseTo(11.1, org.assertj.core.data.Offset.offset(0.2)));
        assertThat(told(asha)).containsExactlyInAnyOrder("Vehicle paused", "Vehicle in use again");
    }

    @Test
    void theOwnersRequestToUseItAgainAlsoClosesTheAlert() throws Exception {
        Vehicle car = car("TEST-1", asha);
        change(car, "pause").andExpect(status().isOk());
        alerts.raise(car.getVehicleId(), AnomalyType.INACTIVE_VEHICLE, AnomalySeverity.HIGH, "Drives.");
        alerts.raise(car.getVehicleId(), AnomalyType.SUSPICIOUS_DISTANCE, AnomalySeverity.MEDIUM, "Jumped.");
        ask(asha, "ACTIVATE", "\"vehicleId\": \"%d\"".formatted(car.getVehicleId()));
        mvc.perform(put("/api/vehicle-requests/{id}/approve", vehicleRequests.findAll().get(0).getId()))
                .andExpect(status().isOk());
        list().andExpect(jsonPath("$[0].status").value("ACTIVE"))
                .andExpect(jsonPath("$[0].alerts[*].type", contains("SUSPICIOUS_DISTANCE")));
    }

    @Test
    void pausingTwiceChangesNothingMore() throws Exception {
        Vehicle car = car("TEST-1", asha);
        change(car, "pause").andExpect(status().isOk());
        change(car, "pause").andExpect(status().isOk());
        assertThat(reload(car).getStatus()).isEqualTo("INACTIVE");
        assertThat(told(asha)).containsExactly("Vehicle paused");
    }

    @Test // FUN-10
    void scrappedVehiclesStayScrapped() throws Exception {
        Vehicle car = car("TEST-1", asha);
        car.setStatus("SCRAPED"); // spelling used by earlier versions
        vehicles.save(car);
        for (String way : List.of("pause", "resume")) {
            change(car, way).andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").isNotEmpty());
        }
        list().andExpect(jsonPath("$[0].status").value("SCRAPPED"));
        assertThat(told(asha)).isEmpty();
        mvc.perform(post("/api/admin/vehicles/999999/pause")).andExpect(status().isNotFound());
    }

    @Test
    void aSaleAtTheSameMomentDoesNotUndoAPause() {
        Vehicle car = car("TEST-1", asha);
        transaction.executeWithoutResult(sale -> {
            Vehicle loaded = vehicles.findById(car.getVehicleId()).orElseThrow();
            Thread pause = new Thread(() -> vehicleService.setPaused(car.getVehicleId(), true));
            pause.start();
            try {
                pause.join();
            } catch (InterruptedException e) {
                throw new IllegalStateException(e);
            }
            loaded.setUser(ben);
        });
        assertThat(reload(car).getStatus()).isEqualTo("INACTIVE");
        assertThat(reload(car).getOwnerId()).isEqualTo(ben.getUserId());
    }

    @Test
    void vehiclesCannotBeDeleted() throws Exception {
        Vehicle car = car("TEST-1", asha);
        mvc.perform(delete("/api/vehicles/{id}", car.getVehicleId())).andExpect(status().is4xxClientError());
        assertThat(vehicles.count()).isEqualTo(1);
    }

    @Test // FUN-2
    void aBrowserMayPauseAVehicle() throws Exception {
        mvc.perform(options("/api/admin/vehicles/1/pause").header("Origin", "http://localhost:3000")
                .header("Access-Control-Request-Method", "POST")).andExpect(status().isOk());
    }

    // ---- Adding ----

    @Test
    void anAddedVehicleBelongsToTheUserAndIsToldToThem() throws Exception {
        add(asha.getUserId(), "tn45 ab-1234", "BUS").andExpect(status().isCreated())
                .andExpect(jsonPath("$.vehicleNumber").value("TN45AB1234")).andExpect(jsonPath("$.vehicleType").value("BUS"))
                .andExpect(jsonPath("$.ownerId").value(asha.getUserId()));
        assertThat(told(asha)).containsExactly("Vehicle added");
    }

    @ParameterizedTest
    @CsvSource(nullValues = "-", value = {
            "TN45 AB 1234, CAR, That vehicle number is already registered.",
            "'  ', CAR, Enter the vehicle number.",
            "ABCDEF, CAR, 'Enter the number as on the plate, such as TN45 AB 1234.'",
            "TN<b>1, CAR, 'Enter the number as on the plate, such as TN45 AB 1234.'"
    })
    void wrongNumbersAreRefused(String number, String type, String message) throws Exception {
        car("TN45AB1234", ben);
        add(asha.getUserId(), number, type).andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").value(message));
        assertThat(vehicles.count()).isEqualTo(1);
    }

    @Test
    void aVehicleNeedsATypeAndAUser() throws Exception {
        postJson("/api/users/" + asha.getUserId() + "/vehicles", "{\"vehicleNumber\": \"TN45AB1234\"}")
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").value("Choose the type of the vehicle."));
        add(asha.getUserId(), "TN45AB1234", "COMMERCIAL").andExpect(status().isBadRequest());
        add(999999L, "TN45AB1234", "CAR").andExpect(status().isNotFound());
        ben.setRole(UserRole.ADMIN);
        users.save(ben);
        add(ben.getUserId(), "TN45AB1234", "CAR").andExpect(status().isNotFound());
        assertThat(vehicles.count()).isZero();
    }

    @Test
    void theSameNumberAtTheSameMomentIsAddedOnce() {
        List<Integer> answers = IntStream.range(0, 6).parallel().mapToObj(i -> {
            try {
                return add(asha.getUserId(), "TN45AB1234", "CAR").andReturn().getResponse().getStatus();
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        }).toList();
        assertThat(answers).containsOnlyOnce(201).allMatch(answer -> List.of(201, 400, 409).contains(answer));
        assertThat(vehicles.count()).isEqualTo(1);
        assertThat(told(asha)).containsExactly("Vehicle added");
    }

    // ---- The page for one vehicle ----

    private ResultActions one(Vehicle vehicle, String rest) throws Exception {
        return mvc.perform(get("/api/admin/vehicles/" + vehicle.getVehicleId() + rest));
    }

    @Test
    void oneVehicleShowsTripsTollAndKilometresByHighway() throws Exception {
        Vehicle car = car("TEST-1", asha);
        Highway north = highway();
        Highway other = highways.save(new Highway("NH Other", 20.0, 78.0, 21.0, 78.0, 3.0, 1.0, 4.0));
        LocalDateTime thisMonth = YearMonth.now().atDay(1).atTime(0, 5);
        trip(car, north, thisMonth, 22.239, 10.2);
        trip(car, north, thisMonth.minusMonths(2), 55.5975, 10.5);
        trip(car, other, thisMonth.minusMonths(1), 30, 20.3);
        trip(car, north, thisMonth.minusDays(3), 0, 10.0); // never counted
        trip(car("TEST-2", ben), north, thisMonth, 11.1, 10.1); // not this vehicle

        one(car, "").andExpect(status().isOk())
                .andExpect(jsonPath("$.vehicle.vehicleNumber").value("TEST-1")).andExpect(jsonPath("$.vehicle.ownerName").value("Asha"))
                .andExpect(jsonPath("$.speedKmH").value(nullValue()))
                .andExpect(jsonPath("$.tollThisMonth").value(44.48)) // 22.239 km at 2 rupees
                .andExpect(jsonPath("$.trips.length()").value(3)).andExpect(jsonPath("$.trips[0].distanceKm").value(22.239))
                .andExpect(jsonPath("$.trips[1].highwayName").value("NH Other"))
                .andExpect(jsonPath("$.highways.length()").value(2))
                .andExpect(jsonPath("$.highways[0].highwayName").value("NH Test")).andExpect(jsonPath("$.highways[0].trips").value(2))
                .andExpect(jsonPath("$.highways[0].km").value(closeTo(77.8365, 0.001)))
                .andExpect(jsonPath("$.lastTrip.highwayId").value(north.getHighwayId()))
                .andExpect(jsonPath("$.lastTrip.from", contains(10.0, 78.0))).andExpect(jsonPath("$.lastTrip.to", contains(10.2, 78.0)));
        one(car, "?trips=1").andExpect(jsonPath("$.trips.length()").value(1)).andExpect(jsonPath("$.highways[0].trips").value(2));
        one(car, "?trips=-5").andExpect(status().isOk()).andExpect(jsonPath("$.trips.length()").value(1));
    }

    @Test
    void oneVehicleThatIsDrivingShowsSpeedAndHowFarItIs() throws Exception {
        Vehicle car = car("TEST-1", asha);
        highway();
        LocalDateTime start = LocalDateTime.now().minusMinutes(3);
        for (int i = 0; i < 3; i++) {
            mvc.perform(post("/api/iot/data").header("X-Device-Key", DEVICE_KEY).contentType("application/json").content("""
                    {"vehicleId": %d, "latitude": %s, "longitude": 78.0, "timestamp": "%s", "speedKmH": %d}
                    """.formatted(car.getVehicleId(), 10.1 + i * 0.01, start.plusMinutes(i).truncatedTo(ChronoUnit.SECONDS), 60 + i)))
                    .andExpect(status().isCreated());
        }
        one(car, "").andExpect(jsonPath("$.vehicle.driving").value(true)).andExpect(jsonPath("$.speedKmH").value(62.0))
                .andExpect(jsonPath("$.trips[0].leftAt").value(nullValue()))
                .andExpect(jsonPath("$.lastTrip.from[0]").value(closeTo(10.1, 0.0001)))
                .andExpect(jsonPath("$.lastTrip.to[0]").value(closeTo(10.12, 0.0001)));
    }

    @Test
    void oneVehicleWithoutTripsOrWithAnOldTripThatDoesNotFitTheRoad() throws Exception {
        Vehicle car = car("TEST-1", asha);
        one(car, "").andExpect(status().isOk()).andExpect(jsonPath("$.trips").isEmpty()).andExpect(jsonPath("$.highways").isEmpty())
                .andExpect(jsonPath("$.lastTrip").value(nullValue())).andExpect(jsonPath("$.tollThisMonth").value(0.0));
        trip(car, highway(), LocalDateTime.now().minusDays(1), 500, 10.2);
        one(car, "").andExpect(jsonPath("$.lastTrip.highwayName").value("NH Test"))
                .andExpect(jsonPath("$.lastTrip.to").value(nullValue())).andExpect(jsonPath("$.trips[0].toKm").value(nullValue()));
    }

    @Test
    void aVehicleThatDoesNotExistIsNotFound() throws Exception {
        mvc.perform(get("/api/admin/vehicles/999999")).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("There is no such vehicle."));
    }
}
