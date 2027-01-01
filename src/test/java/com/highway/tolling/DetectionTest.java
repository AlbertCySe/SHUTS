package com.highway.tolling;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.highway.tolling.config.DatabaseUpgrade;
import com.highway.tolling.model.*;
import com.highway.tolling.scheduler.SilentTripScheduler;
import com.highway.tolling.service.HighwayService;
import com.highway.tolling.service.HighwayStateProcessor;
import com.highway.tolling.service.Road;
import com.highway.tolling.service.RoadFinder;
import com.sun.net.httpserver.HttpServer;
import jakarta.persistence.EntityManagerFactory;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.web.client.RestTemplateBuilder;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.hamcrest.Matchers.closeTo;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Which highway a vehicle is on, and how far it is charged. */
class DetectionTest extends ApiTest {

    private static final LocalDateTime T0 = LocalDateTime.of(2026, 11, 10, 8, 0);
    private static final double KM = 1 / 111.195; // in degrees of latitude

    @Autowired private HighwayStateProcessor processor;
    @Autowired private HighwayService highwayService;
    @Autowired private SilentTripScheduler silentTrips;
    @Autowired private RoadFinder roadFinder;
    @Autowired private DatabaseUpgrade upgrade;
    @Autowired private TransactionTemplate transaction;
    @Autowired private EntityManagerFactory entityManagerFactory;
    @Autowired private ObjectMapper json;
    @Autowired private JdbcTemplate jdbc;

    private Vehicle car;

    @BeforeEach
    void setUp() {
        car = car("TEST-1", user("Asha"));
    }

    /** Like a ping to the API, but at any date. */
    private LocationTracking at(double lat, double lon, LocalDateTime time) {
        return transaction.execute(status -> {
            LocationTracking ping = new LocationTracking(car.getVehicleId(), lat, lon, time);
            processor.process(vehicles.findWithLockByVehicleId(car.getVehicleId()).orElseThrow(), ping);
            return locations.save(ping);
        });
    }

    private double charged() {
        return usage.findAll().stream().mapToDouble(HighwayUsage::getDistanceTraveled).sum();
    }

    private Highway highwayAlong(String name, double[]... points) {
        double[] end = points[points.length - 1];
        Highway highway = highways.save(new Highway(name, points[0][0], points[0][1], end[0], end[1], 2.0, 1.0, 4.0));
        paths.save(new HighwayPath(highway.getHighwayId(), new Road(List.of(List.of(points))).encode()));
        highway.setRoad(LocalDateTime.now(), 1.0);
        return highways.save(highway);
    }

    /** Drives along the points with GPS noise of about 8 m, and returns the kilometres driven up to the last ping. */
    private double drive(List<double[]> points, double kmh, int secondsPerPing) {
        Random noise = new Random(42);
        double step = kmh * secondsPerPing / 3600;
        double driven = 0;
        double next = 0;
        int ping = 0;
        for (int i = 1; i < points.size(); i++) {
            double[] a = points.get(i - 1);
            double[] b = points.get(i);
            double length = Math.hypot((b[0] - a[0]) / KM, (b[1] - a[1]) / KM * Math.cos(Math.toRadians(a[0])));
            for (; next <= driven + length && length > 0; next += step) {
                double t = (next - driven) / length;
                at(a[0] + t * (b[0] - a[0]) + noise.nextGaussian() * 0.008 * KM,
                        a[1] + t * (b[1] - a[1]) + noise.nextGaussian() * 0.008 * KM,
                        T0.plusSeconds((long) ping++ * secondsPerPing));
            }
            driven += length;
        }
        return next - step;
    }

    // ---- Where ----

    @Test // DET-1
    void farFromTheRoadIsNotOnTheHighway() {
        highways.save(new Highway("Delhi-Jaipur", 28.7041, 77.1025, 26.9124, 75.7873, 2.5, 1.2, 7.0));
        for (int i = 0; i < 5; i++) {
            assertThat(at(27.1 + i * 5 * KM, 77.0, T0.plusMinutes(5 * i)).getIsOnHighway()).isFalse();
        }
        assertThat(usage.count()).isZero();
    }

    @ParameterizedTest // DET-1, DET-2
    @CsvSource({ "out,2,80,0", "out,10,80,0", "out,60,60,0.75", "back,2,50,0", "back,10,100,0", "back,60,60,0" })
    void realRoadIsChargedWithinTwoPercent(String direction, int secondsPerPing, double kmh, double unseenKm) throws Exception {
        // The way out starts with a U-turn: 0.75 km over the same road. One ping a minute cannot show it.
        // The recorded drive has every bend. Detection uses the simplified road from roads.json.
        JsonNode recorded = json.readTree(new ClassPathResource("routes/bhubaneswar-cuttack.json").getInputStream());
        highways.save(new Highway("Bhubaneswar-Cuttack", 20.2961, 85.8245, 20.4625, 85.8828, 1.8, 0.85, 5.2));
        assertThat(highwayService.addKnownRoads()).isEqualTo(1);
        List<double[]> points = new ArrayList<>();
        recorded.get(direction).forEach(p -> points.add(new double[] { p.get(0).asDouble(), p.get(1).asDouble() }));

        double driven = drive(points, kmh, secondsPerPing);

        assertThat(driven).isBetween(25.0, 27.0);
        assertThat(charged()).isCloseTo(driven - unseenKm, within(driven * 0.02));
        assertThat(usage.count()).isEqualTo(1);
    }

    @Test // DET-1
    void twoHighwaysCloseTogetherAreNotMixedUp() {
        highwayAlong("West", new double[] { 10, 78 }, new double[] { 10.2, 78 });
        Highway east = highwayAlong("East", new double[] { 10, 78.0012 }, new double[] { 10.2, 78.0012 }); // 130 m apart
        double driven = drive(List.of(new double[] { 10, 78.0012 }, new double[] { 10.2, 78.0012 }), 80, 5);
        assertThat(usage.findAll()).singleElement().satisfies(trip -> {
            assertThat(trip.getHighwayId()).isEqualTo(east.getHighwayId());
            assertThat(trip.getDistanceTraveled()).isCloseTo(driven, within(driven * 0.02));
        });
    }

    @Test
    void sharedRoadIsChargedOnceWhenHighwaysSplit() {
        highwayAlong("Straight on", new double[] { 10, 78 }, new double[] { 10.4, 78 });
        highwayAlong("Branch", new double[] { 10, 78 }, new double[] { 10.2, 78 }, new double[] { 10.3, 78.1 });
        double driven = drive(List.of(new double[] { 10, 78 }, new double[] { 10.2, 78 }, new double[] { 10.3, 78.1 }), 80, 5);
        assertThat(usage.count()).isEqualTo(2);
        assertThat(charged()).isCloseTo(driven, within(driven * 0.02));
    }

    @Test
    void crossingAHighwayIsFree() {
        highway();
        for (int i = -10; i <= 10; i++) {
            at(10.5, 78 + i * 0.02 * KM, T0.plusSeconds(2 * (i + 10)));
        }
        assertThat(usage.count()).isZero();
    }

    @Test
    void aFewStrayPingsDoNotSplitTheTrip() {
        highway();
        for (int i = 0; i <= 40; i++) {
            boolean stray = i == 10 || i == 20 || i == 21;
            at(10.5 + i * 0.1 * KM, 78 + (stray ? 0.09 * KM : 0), T0.plusSeconds(5 * i));
        }
        assertThat(usage.count()).isEqualTo(1);
        assertThat(charged()).isCloseTo(4, within(0.05));
    }

    @Test
    void deviceCannotClaimToBeOffTheHighway() throws Exception {
        highway();
        LocalDateTime start = LocalDateTime.now().minusMinutes(10).withNano(0);
        for (int i = 0; i < 3; i++) {
            mvc.perform(post("/api/iot/data").header("X-Device-Key", DEVICE_KEY).contentType(MediaType.APPLICATION_JSON)
                    .content("{\"vehicleId\":%d,\"latitude\":%s,\"longitude\":78,\"timestamp\":\"%s\",\"isHighway\":false}"
                            .formatted(car.getVehicleId(), 10.5 + 0.01 * i, start.plusMinutes(i)))).andExpect(status().isCreated());
        }
        assertThat(charged()).isCloseTo(0.02 / KM, within(0.01));
    }

    // ---- How far ----

    @Test // DET-2
    void longGapAtNormalSpeedIsCharged() {
        highway();
        at(10.5, 78, T0);
        at(10.6, 78, T0.plusMinutes(9)); // 11 km, 74 km/h
        assertThat(charged()).isCloseTo(11.12, within(0.01));
    }

    @Test // DET-2
    void impossibleJumpIsNotCharged() {
        highway();
        at(10.1, 78, T0);
        at(10.12, 78, T0.plusMinutes(2));
        at(10.8, 78, T0.plusMinutes(3)); // 75 km in a minute
        at(10.82, 78, T0.plusMinutes(5));
        assertThat(charged()).isCloseTo(0.04 / KM, within(0.01));
        assertThat(anomalies.findAll()).singleElement()
                .satisfies(alert -> assertThat(alert.getAnomalyType()).isEqualTo(AnomalyType.SUSPICIOUS_DISTANCE));
    }

    @Test
    void parkedVehicleIsNotChargedForGpsNoise() {
        highway();
        Random noise = new Random(1);
        for (int i = 0; i < 500; i++) {
            at(10.5 + noise.nextGaussian() * 0.008 * KM, 78 + noise.nextGaussian() * 0.008 * KM, T0.plusSeconds(10 * i));
        }
        assertThat(usage.count()).isZero();
        assertThat(anomalies.findAll()).extracting(DataAnomaly::getAnomalyType)
                .containsExactly(AnomalyType.INACTIVITY_ON_HIGHWAY);
    }

    @Test
    void slowTrafficIsCharged() {
        highway();
        for (int i = 0; i <= 900; i++) at(10.5 + i * 0.004 * KM, 78, T0.plusSeconds(2 * i)); // 4 m per ping
        assertThat(charged()).isCloseTo(3.6, within(0.05));
    }

    @Test
    void latePingIsStoredButNotChargedAgain() {
        highway();
        at(10.50, 78, T0);
        at(10.54, 78, T0.plusMinutes(4));
        at(10.52, 78, T0.plusMinutes(2));
        at(10.56, 78, T0.plusMinutes(6));
        assertThat(charged()).isCloseTo(0.06 / KM, within(0.01));
        assertThat(locations.count()).isEqualTo(4);
    }

    // ---- Silence, inactive vehicles, alerts ----

    @Test
    void tripsAreListedWithTheirPlaceOnTheRoad() throws Exception {
        highwayAlong("North", new double[] { 10, 78 }, new double[] { 11, 78 }); // 111.2 km, one line for both ways
        String url = "/api/highway-usage/user/" + car.getOwnerId() + "/trips";

        for (int km = 20; km <= 30; km++) at(10 + km * KM, 78, T0.plusMinutes(km));
        mvc.perform(get(url)).andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].leftAt").value((Object) null))
                .andExpect(jsonPath("$[0].highwayName").value("North"))
                .andExpect(jsonPath("$[0].vehicleNumber").value("TEST-1"))
                .andExpect(jsonPath("$[0].vehicleType").value("CAR"))
                .andExpect(jsonPath("$[0].fromKm").value(closeTo(20, 0.1)))
                .andExpect(jsonPath("$[0].toKm").value(closeTo(30, 0.1)))
                .andExpect(jsonPath("$[0].roadKm").value(closeTo(111.2, 0.1)))
                .andExpect(jsonPath("$[0].amount").value(closeTo(20, 0.1)));
        for (int i = 0; i < 5; i++) at(10 + 30 * KM, 78.1, T0.plusMinutes(40 + i));

        // The way back in the next month: kilometres count from the other end
        for (int km = 90; km >= 80; km--) at(10 + km * KM, 78, T0.plusMonths(1).minusMinutes(km));
        mvc.perform(get(url)).andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].leftAt").value((Object) null))
                .andExpect(jsonPath("$[0].fromKm").value(closeTo(21.2, 0.1)))
                .andExpect(jsonPath("$[0].toKm").value(closeTo(31.2, 0.1)))
                .andExpect(jsonPath("$[1].leftAt").isNotEmpty())
                .andExpect(jsonPath("$[1].fromKm").value(closeTo(20, 0.1)))
                .andExpect(jsonPath("$[1].toKm").value(closeTo(30, 0.1)));
        mvc.perform(get(url + "?limit=1")).andExpect(jsonPath("$.length()").value(1));
        mvc.perform(get(url + "?month=2026-11")).andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].leftAt").isNotEmpty());
        mvc.perform(get(url + "?month=2026-13")).andExpect(status().isBadRequest());
        mvc.perform(get(url + "/months")).andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0]").value("2026-12")).andExpect(jsonPath("$[1]").value("2026-11"));
    }

    @ParameterizedTest
    @CsvSource({ "10.2, 78.3, 10.3, 78.3", "10.0, 78.0, 11.0, 78.0" }) // beside the road; 111 km apart
    void oldTripWhosePointsDoNotFitIsListedWithoutAPlace(double fromLat, double fromLon, double toLat, double toLon)
            throws Exception {
        Highway highway = highwayAlong("North", new double[] { 10, 78 }, new double[] { 11, 78 });
        HighwayUsage old = new HighwayUsage(car, highway, T0, fromLat, fromLon);
        old.setDistanceTraveled(5.0);
        old.setExitTimestamp(T0.plusHours(1));
        old.setExitLatitude(toLat);
        old.setExitLongitude(toLon);
        usage.save(old);
        mvc.perform(get("/api/highway-usage/user/" + car.getOwnerId() + "/trips"))
                .andExpect(jsonPath("$[0].amount").value(10.0))
                .andExpect(jsonPath("$[0].fromKm").value((Object) null));
    }

    @Test // DET-5
    void silentVehicleEndsItsTripWhereItWasLastSeen() {
        highway();
        at(10.50, 78, T0);
        at(10.52, 78, T0.plusMinutes(2));
        silentTrips.endSilentTrips();
        assertThat(usage.findAll().get(0).getExitTimestamp()).isNull();

        VehicleState state = states.findById(car.getVehicleId()).orElseThrow();
        state.setReceivedAt(LocalDateTime.now().minusMinutes(31));
        states.save(state);
        silentTrips.endSilentTrips();
        silentTrips.endSilentTrips();

        assertThat(usage.findAll()).singleElement()
                .satisfies(trip -> assertThat(trip.getExitTimestamp()).isEqualTo(T0.plusMinutes(2)));
        assertThat(anomalies.findAll()).singleElement()
                .satisfies(alert -> assertThat(alert.getAnomalyType()).isEqualTo(AnomalyType.SUDDEN_DISCONNECTION));
        // The device was only offline and now sends what it recorded
        at(10.54, 78, T0.plusMinutes(4));
        assertThat(usage.count()).isEqualTo(2);
        assertThat(charged()).isCloseTo(0.04 / KM, within(0.01));
    }

    @Test // DET-5
    void longSilenceIsNotCharged() {
        highway();
        at(10.50, 78, T0);
        at(10.52, 78, T0.plusMinutes(2));
        at(10.90, 78, T0.plusMinutes(60));
        at(10.92, 78, T0.plusMinutes(62));
        assertThat(usage.findAll()).hasSize(2);
        assertThat(charged()).isCloseTo(0.04 / KM, within(0.01));
    }

    @Test // DET-6
    void inactiveVehicleIsReportedNotCharged() {
        highway();
        at(10.50, 78, T0);
        at(10.52, 78, T0.plusMinutes(2));
        car.setStatus("INACTIVE");
        vehicles.save(car);
        for (int i = 3; i < 20; i++) at(10.50 + 0.01 * i, 78, T0.plusMinutes(i));
        assertThat(usage.findAll()).singleElement().satisfies(trip -> {
            assertThat(trip.getDistanceTraveled()).isCloseTo(0.02 / KM, within(0.01));
            assertThat(trip.getExitTimestamp()).isNotNull();
        });
        assertThat(anomalies.findAll()).singleElement()
                .satisfies(alert -> assertThat(alert.getAnomalyType()).isEqualTo(AnomalyType.INACTIVE_VEHICLE));
    }

    @Test
    void vehicleWithoutAStatusIsActive() {
        jdbc.update("UPDATE vehicles SET status = ''"); // as in databases older than the column
        highway();
        at(10.50, 78, T0);
        at(10.52, 78, T0.plusMinutes(2));
        assertThat(charged()).isCloseTo(0.02 / KM, within(0.01));
        assertThat(anomalies.count()).isZero();
    }

    @Test // DET-3
    void repeatedProblemIsOneAlertThatCounts() throws Exception {
        highway();
        for (int i = 0; i < 4; i++) {
            LocalDateTime start = T0.plusHours(i);
            at(10.1, 78, start);
            at(10.9, 78, start.plusMinutes(1));
            for (DataAnomaly alert : anomalies.findAll()) { // as if half an hour passed
                alert.setLastSeenAt(LocalDateTime.now().minusMinutes(31));
                anomalies.save(alert);
            }
        }
        mvc.perform(get("/api/admin/requests")).andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].details.occurrences").value(4));
        assertThat(anomalies.findAll()).singleElement()
                .satisfies(alert -> assertThat(alert.getSeverity()).isEqualTo(AnomalySeverity.HIGH));

        mvc.perform(post("/api/admin/alerts/{id}/review", anomalies.findAll().get(0).getId())).andExpect(status().isOk());
        mvc.perform(get("/api/admin/requests")).andExpect(jsonPath("$.length()").value(0));
        mvc.perform(post("/api/admin/alerts/999999/review")).andExpect(status().isNotFound());
    }

    @Test // DET-4
    void aPingDoesNotLoadTheHistory() {
        highway();
        for (int i = 0; i < 100; i++) at(10.1 + 0.001 * i, 78, T0.plusSeconds(10 * i));
        Statistics statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        statistics.setStatisticsEnabled(true);
        statistics.clear();
        at(10.3, 78, T0.plusMinutes(30));
        assertThat(statistics.getEntityLoadCount()).isLessThan(10);
        statistics.setStatisticsEnabled(false);
    }

    // ---- Roads ----

    @Test
    void placesCountFromTheStartInBothDirections() {
        // 111 km north, and back beside it
        Road road = new Road(List.of(List.of(new double[] { 10, 78 }, new double[] { 11, 78 }),
                List.of(new double[] { 11, 78.001 }, new double[] { 10, 78.001 })));
        assertThat(road.kmFromStart(10.25, 78).orElseThrow()).isCloseTo(27.8, within(0.1));
        assertThat(road.kmFromStart(10.25, 78.001).orElseThrow()).isCloseTo(27.8, within(0.1));
        assertThat(road.kmFromStart(10.25, 78.5)).isEmpty();
    }

    @Test
    void addingAHighwayFindsItsRoadOrSaysItIsAStraightLine() throws Exception {
        postJson("/api/highways", """
                {"highwayName":"Mumbai-Pune","startLatitude":19.076,"startLongitude":72.8777,"endLatitude":18.5204,
                 "endLongitude":73.8567,"ratePerKmForCar":3,"ratePerKmForBike":1.5,"ratePerKmForTruck":8,
                 "ratePerKmForBus":7,"roadLengthKm":1}""")
                .andExpect(status().isCreated()).andExpect(jsonPath("$.roadLengthKm").value(org.hamcrest.Matchers.closeTo(144.7, 1)));
        Highway known = highways.findAll().get(0);
        mvc.perform(get("/api/highways/{id}/road", known.getHighwayId())).andExpect(jsonPath("$.lines.length()").value(2));

        postJson("/api/highways", """
                {"highwayName":"Unknown road","startLatitude":10,"startLongitude":78,"endLatitude":11,"endLongitude":78,
                 "ratePerKmForCar":3,"ratePerKmForBike":1.5,"ratePerKmForTruck":8,"ratePerKmForBus":7}""")
                .andExpect(status().isCreated()).andExpect(jsonPath("$.roadUpdatedAt").isEmpty());
        Highway unknown = highways.findByHighwayName("Unknown road").orElseThrow();
        mvc.perform(get("/api/highways/{id}/road", unknown.getHighwayId())).andExpect(jsonPath("$.lines[0].length()").value(2));
        mvc.perform(post("/api/highways/{id}/road", unknown.getHighwayId())).andExpect(status().isBadGateway());
    }

    @Test
    void roadComesFromTheRouteServer() throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        List<String> asked = new ArrayList<>();
        server.createContext("/", exchange -> {
            asked.add(exchange.getRequestURI().getPath());
            byte[] body = """
                    {"waypoints":[{"distance":5},{"distance":%d}],
                     "routes":[{"geometry":{"coordinates":[[78.0,10.0],[78.1,10.5],[78.0,11.0]]}}]}"""
                    .formatted(asked.size() > 2 ? 90000 : 5).getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.start();
        try {
            RoadFinder finder = new RoadFinder("http://127.0.0.1:" + server.getAddress().getPort(), json, new RestTemplateBuilder());
            Highway highway = new Highway("New", 10.0, 78.0, 11.0, 78.0, 2.0, 1.0, 4.0);
            assertThat(finder.find(highway).orElseThrow().distanceMeters(10.5, 78.1)).isLessThan(1);
            assertThat(asked).containsExactly("/route/v1/driving/78.0,10.0;78.0,11.0", "/route/v1/driving/78.0,11.0;78.0,10.0");
            assertThat(finder.find(highway)).as("end point far from any road").isEmpty();
        } finally {
            server.stop(0);
        }
        assertThat(new RoadFinder("http://127.0.0.1:1", json, new RestTemplateBuilder())
                .find(new Highway("Off", 10.0, 78.0, 11.0, 78.0, 2.0, 1.0, 4.0))).isEmpty();
    }

    @Test
    void roadsSurviveBeingStored() {
        Road road = roadFinder.findKnown(new Highway("x", 19.076, 72.8777, 18.5204, 73.8567, 1.0, 1.0, 1.0)).orElseThrow();
        Road copy = Road.decode(road.encode());
        assertThat(copy.encode()).isEqualTo(road.encode());
        assertThat(copy.lengthKm()).isCloseTo(road.lengthKm(), within(0.001));
        assertThat(new Road(List.of(List.of(new double[] { -33.5, -70.123456 }, new double[] { 10, 78 }))).encode())
                .satisfies(text -> assertThat(Road.decode(text).lines().get(0).get(0)).containsExactly(new double[] { -33.5, -70.12346 }, within(1e-9)));
    }

    // ---- Existing data ----

    @Test
    void oldOpenTripsAndAlertsAreTidiedOnce() {
        Highway highway = highway();
        HighwayUsage open = usage.save(new HighwayUsage(car, highway, T0, 10.5, 78.0));
        LocationTracking last = new LocationTracking(car.getVehicleId(), 10.6, 78.0, T0.plusMinutes(8));
        last.setHighwayId(highway.getHighwayId());
        locations.save(last);
        anomalies.save(new DataAnomaly(car.getVehicleId(), AnomalyType.REPEATED_PATTERN, "old", AnomalySeverity.HIGH));
        jdbc.update("UPDATE data_anomalies SET occurrences = NULL, last_seen_at = NULL");

        upgrade.run(null);
        assertThat(usage.findById(open.getId()).orElseThrow().getExitTimestamp()).isEqualTo(T0.plusMinutes(8));
        assertThat(anomalies.findTop200ByReviewedAtIsNullOrderByLastSeenAtDesc()).isEmpty();
        assertThat(anomalies.count()).isEqualTo(1);

        at(10.50, 78, T0.plusDays(1));
        at(10.52, 78, T0.plusDays(1).plusMinutes(2));
        upgrade.run(null);
        assertThat(usage.findActiveSessionByVehicleId(car.getVehicleId())).as("a current trip stays open").isPresent();
    }
}
