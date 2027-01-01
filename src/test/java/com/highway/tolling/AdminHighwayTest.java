package com.highway.tolling;

import com.highway.tolling.model.Highway;
import com.highway.tolling.model.HighwayUsage;
import com.highway.tolling.model.LocationTracking;
import com.highway.tolling.model.Vehicle;
import com.highway.tolling.model.VehicleState;
import com.highway.tolling.model.VehicleType;
import com.highway.tolling.service.HighwayService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.hamcrest.Matchers.closeTo;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The admin's Highways page: the list, prices, and starting and stopping to charge. */
class AdminHighwayTest extends ApiTest {

    /** Degrees north from one ping to the next, a minute later: 67 km/h */
    private static final double STEP = 0.01;
    private static final double STEP_KM = 1.112;

    @Autowired private HighwayService highwayService;
    @Autowired private PlatformTransactionManager transactions;

    private Highway highway;
    private Vehicle car;
    private LocalDateTime time;

    @BeforeEach
    void setUp() {
        highway = highway();
        car = car("TEST-1", user("Asha"));
        time = LocalDateTime.now().minusMinutes(20);
    }

    /** Drives `steps` pings north from this latitude, one a minute. Returns the last latitude. */
    private double drive(Vehicle vehicle, double from, int steps) throws Exception {
        for (int i = 0; i <= steps; i++) {
            time = time.plusMinutes(1);
            ping(vehicle, from + i * STEP, 78.0, time).andExpect(status().isCreated());
        }
        return from + steps * STEP;
    }

    private ResultActions list() throws Exception {
        return mvc.perform(get("/api/admin/highways")).andExpect(status().isOk());
    }

    private ResultActions change(String way) throws Exception {
        return mvc.perform(post("/api/admin/highways/{id}/{way}", highway.getHighwayId(), way));
    }

    private ResultActions prices(Object car, Object bike, Object truck, Object bus) throws Exception {
        return mvc.perform(put("/api/highways/{id}/prices", highway.getHighwayId()).contentType(MediaType.APPLICATION_JSON)
                .header("Origin", "http://localhost:3000").content("""
                {"ratePerKmForCar": %s, "ratePerKmForBike": %s, "ratePerKmForTruck": %s, "ratePerKmForBus": %s}
                """.formatted(car, bike, truck, bus)));
    }

    private ResultActions add(String name, String points) throws Exception {
        return postJson("/api/highways", """
                {"highwayName": "%s", %s, "ratePerKmForCar": 2, "ratePerKmForBike": 1, "ratePerKmForTruck": 4, "ratePerKmForBus": 3}
                """.formatted(name, points));
    }

    private static final String POINTS = "\"startLatitude\": 20, \"startLongitude\": 78, \"endLatitude\": 21, \"endLongitude\": 78";

    private HighwayUsage trip(Vehicle vehicle, LocalDateTime start, double km) {
        HighwayUsage trip = new HighwayUsage(vehicle, highway, start, 10.0, 78.0);
        trip.setDistanceTraveled(km);
        trip.setExitTimestamp(start.plusHours(1));
        return usage.save(trip);
    }

    private double charged() {
        return usage.findAll().stream().mapToDouble(HighwayUsage::getDistanceTraveled).sum();
    }

    // ---- The list ----

    @Test
    void anUnusedHighwayIsListedWithItsPrices() throws Exception {
        list().andExpect(jsonPath("$[0].highwayName").value("NH Test")).andExpect(jsonPath("$[0].charging").value(true))
                .andExpect(jsonPath("$[0].roadKnown").value(false)).andExpect(jsonPath("$[0].lengthKm").value(closeTo(111.2, 0.1)))
                .andExpect(jsonPath("$[0].ratePerKmForCar").value(2.0)).andExpect(jsonPath("$[0].kmThisMonth").value(0.0))
                .andExpect(jsonPath("$[0].tollsThisMonth").value(0.0)).andExpect(jsonPath("$[0].used").value(false))
                .andExpect(jsonPath("$[0].vehicles").isEmpty());
    }

    @Test
    void tollsOfThisMonthUseThePriceOfEachTrip() throws Exception {
        LocalDateTime month = YearMonth.now().atDay(1).atStartOfDay();
        trip(car, month.minusDays(3), 50);
        trip(car, month, 10.5);
        highway.setRatePerKmForCar(3.0);
        highway = highways.save(highway);
        trip(car, month, 1);
        list().andExpect(jsonPath("$[0].kmThisMonth").value(11.5)).andExpect(jsonPath("$[0].tollsThisMonth").value(24.0))
                .andExpect(jsonPath("$[0].used").value(true));
    }

    @Test
    void vehiclesOnItAreShownWithPlaceAndDirection() throws Exception {
        drive(car, 10.2, 3);
        list().andExpect(jsonPath("$[0].vehicles.length()").value(1))
                .andExpect(jsonPath("$[0].vehicles[0].vehicleType").value("CAR"))
                .andExpect(jsonPath("$[0].vehicles[0].km").value(closeTo(25.6, 0.1)))
                .andExpect(jsonPath("$[0].vehicles[0].back").value(false));
        Vehicle bus = vehicles.save(new Vehicle("TEST-2", VehicleType.BUS, user("Ben")));
        ping(bus, 10.5, 78, time);
        ping(bus, 10.49, 78, time.plusMinutes(1));
        list().andExpect(jsonPath("$[0].vehicles[?(@.vehicleType == 'BUS')].back").value(true))
                .andExpect(jsonPath("$[0].vehicles[?(@.vehicleType == 'BUS')].km").value(hasItem(closeTo(54.5, 0.1))));
    }

    // ---- Prices ----

    @Test
    void busesHaveTheirOwnPrice() throws Exception {
        assertThat(highway.rateFor(VehicleType.BUS)).as("an old highway without a bus price").isEqualByComparingTo("4");
        prices(2, 1, 4, 3.5).andExpect(status().isOk()).andExpect(jsonPath("$.ratePerKmForBus").value(3.5));
        Vehicle bus = vehicles.save(new Vehicle("TEST-2", VehicleType.BUS, user("Ben")));
        drive(bus, 10.2, 1);
        assertThat(usage.findAll()).singleElement().satisfies(trip -> assertThat(trip.getRatePerKm()).isEqualByComparingTo("3.5"));
    }

    @Test
    void tripsThatHaveBegunKeepTheirPrice() throws Exception {
        double at = drive(car, 10.2, 2);
        prices("9.99", 1, 4, 4).andExpect(status().isOk());
        drive(car, at + STEP, 2);
        assertThat(usage.findAll()).singleElement().satisfies(trip -> {
            assertThat(trip.getRatePerKm()).isEqualByComparingTo("2");
            assertThat(trip.getDistanceTraveled()).isCloseTo(5 * STEP_KM, within(0.05));
        });
    }

    @ParameterizedTest
    @ValueSource(strings = { "0", "-1", "null", "1000.01", "2.505", "1e9" })
    void badPricesAreRefused(String price) throws Exception {
        prices(2, 1, 4, price).andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").value(containsString("2.50")));
        assertThat(highways.findAll().get(0).getRatePerKmForBus()).isEqualTo(4.0);
    }

    // ---- Charging ----

    @Test
    void stoppingEndsTripsAtOnceAndDrivingIsFree() throws Exception {
        double at = drive(car, 10.2, 3);
        change("stop").andExpect(status().isOk());

        assertThat(usage.findAll()).singleElement().satisfies(trip -> {
            assertThat(trip.isActive()).isFalse();
            assertThat(trip.getExitLatitude()).isCloseTo(10.23, within(0.0001));
        });
        list().andExpect(jsonPath("$[0].charging").value(false)).andExpect(jsonPath("$[0].vehicles").isEmpty());

        at = drive(car, at + STEP, 4);
        assertThat(charged()).isCloseTo(3 * STEP_KM, within(0.02));
        assertThat(locations.findAll()).filteredOn(LocationTracking::getIsOnHighway).hasSize(4);
        assertThat(anomalies.count()).isZero();

        // What was driven for free stays free
        change("start").andExpect(status().isOk());
        drive(car, at + STEP, 2);
        assertThat(charged()).isCloseTo(5 * STEP_KM, within(0.02));
        assertThat(usage.count()).isEqualTo(2);
    }

    @Test
    void aPingThatWasFasterThanTheStopDoesNotKeepTheTripOpen() throws Exception {
        drive(car, 10.2, 3);
        // As if the vehicle had got onto the highway between stopping and ending the trips
        highway.setChargingStoppedAt(LocalDateTime.now());
        highways.save(highway);
        drive(car, 10.24, 0);
        assertThat(usage.findAll()).singleElement().satisfies(trip -> assertThat(trip.isActive()).isFalse());
        assertThat(states.findAll()).singleElement().extracting(VehicleState::getHighwayId).isNull();
    }

    @Test
    void stoppingOneHighwayLeavesOthersAlone() throws Exception {
        Highway other = highways.save(new Highway("NH Other", 20.0, 78.0, 21.0, 78.0, 3.0, 1.0, 4.0));
        double at = drive(car, 20.2, 2);
        change("stop").andExpect(status().isOk());
        drive(car, at + STEP, 1);
        assertThat(usage.findAll()).singleElement().satisfies(trip -> {
            assertThat(trip.isActive()).isTrue();
            assertThat(trip.getHighwayId()).isEqualTo(other.getHighwayId());
        });
    }

    @Test
    void stoppingTwiceKeepsTheFirstTime() throws Exception {
        change("stop").andExpect(status().isOk());
        LocalDateTime first = highways.findAll().get(0).getChargingStoppedAt();
        change("stop").andExpect(status().isOk());
        assertThat(highways.findAll().get(0).getChargingStoppedAt()).isEqualTo(first);
    }

    /** Looking up a road takes seconds. What another admin saves meanwhile must survive. */
    @Test
    void savingTheRoadDoesNotUndoOtherChanges() {
        TransactionTemplate other = new TransactionTemplate(transactions);
        other.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        new TransactionTemplate(transactions).executeWithoutResult(status -> {
            Highway old = highways.findById(highway.getHighwayId()).orElseThrow();
            other.executeWithoutResult(inner -> highwayService.setCharging(highway.getHighwayId(), false));
            old.setRoad(LocalDateTime.now(), 111.2);
            highways.save(old);
        });
        assertThat(highways.findAll()).singleElement().satisfies(now -> {
            assertThat(now.getRoadLengthKm()).isEqualTo(111.2);
            assertThat(now.getChargingStoppedAt()).isNotNull();
        });
    }

    // ---- Adding and deleting ----

    @Test
    void aNewHighwayIsFreeUntilChargingStarts() throws Exception {
        add(" Trichy-Madurai Highway ", POINTS).andExpect(status().isCreated())
                .andExpect(jsonPath("$.highwayName").value("Trichy-Madurai Highway"))
                .andExpect(jsonPath("$.chargingStoppedAt").isNotEmpty());
        drive(car, 20.2, 3);
        assertThat(usage.count()).isZero();
        highway = highways.findByHighwayName("Trichy-Madurai Highway").orElseThrow();
        change("start").andExpect(status().isOk());
        drive(car, 20.24, 3);
        assertThat(charged()).isCloseTo(3 * STEP_KM, within(0.02));
    }

    @Test
    void badNewHighwaysAreRefused() throws Exception {
        add("nh test", POINTS).andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").value(containsString("already")));
        add(" ", POINTS).andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").value(containsString("name")));
        for (String points : List.of("\"startLatitude\": 20", POINTS.replace("21", "91"), POINTS.replace("\"endLongitude\": 78", "\"endLongitude\": 181"))) {
            add("New", points).andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").value(containsString("both points")));
        }
        add("New", POINTS.replace("21", "20.001")).andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").value(containsString("1 km")));
        assertThat(highways.count()).isEqualTo(1);
    }

    @Test
    void onlyAnUnusedHighwayThatDoesNotChargeCanBeDeleted() throws Exception {
        mvc.perform(delete("/api/highways/{id}", highway.getHighwayId())).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("Stop charging")));
        change("stop");
        mvc.perform(delete("/api/highways/{id}", highway.getHighwayId())).andExpect(status().isNoContent());
        mvc.perform(delete("/api/highways/{id}", highway.getHighwayId())).andExpect(status().isNotFound());
        change("start").andExpect(status().isNotFound());
        prices(1, 1, 1, 1).andExpect(status().isNotFound());
    }
}
