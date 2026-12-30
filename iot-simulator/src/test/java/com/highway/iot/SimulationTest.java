package com.highway.iot;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.highway.iot.model.Ping;
import com.highway.iot.model.VehicleSimulator;
import com.highway.iot.model.VehicleSimulator.Status;
import com.highway.iot.repository.VehicleEntityRepository;
import com.highway.iot.service.PingSender;
import com.highway.iot.service.SimulationService;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.SpringApplication;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.boot.test.web.client.TestRestTemplate;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/** The whole simulator against a small stand-in for the main backend. */
class SimulationTest {

    private static final String KEY = "key";
    /** Two highways that meet at 11, 78 */
    private static final String HIGHWAYS = """
            [{"highwayId":1,"highwayName":"South","startLatitude":10,"startLongitude":78,"endLatitude":11,"endLongitude":78,"roadUpdatedAt":"a","ratePerKmForCar":2},
             {"highwayId":2,"highwayName":"North","startLatitude":11,"startLongitude":78,"endLatitude":12,"endLongitude":78,"roadUpdatedAt":null}]""";

    @TempDir Path folder;
    private final ObjectMapper json = new ObjectMapper();
    private final TestRestTemplate http = new TestRestTemplate();
    private final List<JsonNode> received = new CopyOnWriteArrayList<>();
    private final AtomicInteger answer = new AtomicInteger(201);
    private volatile String vehicles = """
            [{"vehicleId":3,"vehicleNumber":"TN1","vehicleType":"CAR","ownerId":5,"status":"ACTIVE"},
             {"vehicleId":4,"vehicleNumber":"TN2","vehicleType":"BUS","ownerId":6,"status":"SCRAPPED"}]""";
    private volatile String highways = HIGHWAYS;
    private HttpServer backend;
    private int port;
    private ConfigurableApplicationContext app;

    @BeforeEach
    void startBackend() throws IOException {
        backend = HttpServer.create(new InetSocketAddress("127.0.0.1", port), 0);
        port = backend.getAddress().getPort();
        backend.createContext("/", exchange -> {
            String path = exchange.getRequestURI().getPath();
            byte[] body = exchange.getRequestBody().readAllBytes();
            int status = 200;
            String reply = "{}";
            if (!KEY.equals(exchange.getRequestHeaders().getFirst("X-Device-Key"))) {
                status = 401;
            } else if (path.equals("/api/iot/data")) {
                status = answer.get();
                if (status == 201) {
                    received.add(json.readTree(body));
                }
            } else if (path.equals("/api/vehicles")) {
                reply = vehicles;
            } else if (path.equals("/api/highways")) {
                reply = highways;
            } else if (path.equals("/api/highways/1/road")) {
                reply = "{\"lengthKm\":111.2,\"lines\":[[[10,78],[10.5,78.0001],[11,78]],[[11,78.0002],[10,78.0002]]]}";
            } else {
                reply = "{\"lengthKm\":111.2,\"lines\":[[[11,78],[12,78]]]}";
            }
            byte[] bytes = reply.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        backend.start();
    }

    @AfterEach
    void stop() {
        if (app != null) {
            app.close();
        }
        backend.stop(0);
    }

    private void startSimulator(boolean schedule, String key) {
        if (app != null) {
            app.close();
        }
        app = SpringApplication.run(IoTApplication.class, "--server.port=0", "--iot.api-key=" + key,
                "--core.api.base=http://127.0.0.1:" + port, "--simulator.schedule=" + schedule,
                "--simulator.state-file=" + folder.resolve("data/state.json"),
                "--spring.datasource.url=jdbc:h2:file:" + folder.resolve("db").toString().replace('\\', '/'),
                "--spring.config.import=");
    }

    private SimulationService simulation() {
        return app.getBean(SimulationService.class);
    }

    private PingSender sender() {
        return app.getBean(PingSender.class);
    }

    private static void waitFor(BooleanSupplier condition, int seconds) throws InterruptedException {
        long end = System.nanoTime() + seconds * 1_000_000_000L;
        while (!condition.getAsBoolean()) {
            assertThat(System.nanoTime()).as("timed out").isLessThan(end);
            Thread.sleep(50);
        }
    }

    private String url(String path) {
        return "http://127.0.0.1:" + app.getEnvironment().getProperty("local.server.port") + path;
    }

    // ---- Vehicles and roads from the backend ----

    @Test // SIM-1
    void drivesActiveVehiclesOnTheHighwaysOfTheBackend() {
        startSimulator(false, KEY);
        simulation().sync();
        VehicleSimulator car = simulation().vehicle(3);
        assertThat(car.status()).isEqualTo(Status.RUNNING);
        assertThat(car.route().distanceKmTo(car.position())).isLessThan(0.001);
        assertThat(simulation().vehicle(4).status()).as("scrapped").isEqualTo(Status.PARKED);
        assertThat(app.getBean(VehicleEntityRepository.class).findByCoreVehicleId(4L).orElseThrow().getOwnerName()).isEqualTo("User #6");
        assertThat(simulation().problem()).isNull();
    }

    @Test
    void followsChangesInTheBackend() {
        startSimulator(false, KEY);
        simulation().sync();
        vehicles = """
                [{"vehicleId":4,"vehicleNumber":"TN2","vehicleType":"BUS","ownerId":6,"status":"ACTIVE"},
                 {"vehicleId":9,"vehicleNumber":"TN9","vehicleType":"CAR","ownerId":6,"status":"ACTIVE"}]""";
        simulation().sync();
        assertThat(simulation().vehicle(3)).as("deleted").isNull();
        assertThat(simulation().vehicle(9).status()).as("new").isEqualTo(Status.RUNNING);
        assertThat(app.getBean(VehicleEntityRepository.class).count()).isEqualTo(2);

        vehicles = vehicles.replace("ACTIVE", "INACTIVE");
        simulation().sync();
        assertThat(simulation().vehicle(9).status()).as("deactivated").isEqualTo(Status.PARKED);
        assertThat(simulation().start(9, "By hand.")).isTrue();
        simulation().sync();
        assertThat(simulation().vehicle(9).status()).as("started by hand, to show the alert").isEqualTo(Status.RUNNING);

        highways = HIGHWAYS.replaceAll("(?s),\\s*\\{\"highwayId\":2.*", "]");
        simulation().sync();
        assertThat(simulation().vehicles()).allMatch(v -> v.route().highwayId() == 1);
        highways = "[]";
        simulation().sync();
        assertThat(simulation().problem()).contains("no highways");
    }

    @Test // SIM-2
    void nextTripStartsWhereTheLastOneEnded() {
        startSimulator(false, KEY);
        simulation().sync();
        VehicleSimulator car = simulation().vehicle(3);
        boolean changedHighway = false;
        for (int trip = 0; trip < 60; trip++) {
            car.changeRoute(car.route(), car.route().lengthKm());
            double[] end = car.position();
            long highway = car.route().highwayId();
            simulation().move();
            assertThat(car.status()).isEqualTo(Status.PARKED);
            assertThat(simulation().start(3, "Again.")).isTrue();
            assertThat(com.highway.iot.model.Route.distanceKm(end, car.position())).isLessThan(0.1);
            changedHighway |= car.route().highwayId() != highway;
        }
        assertThat(changedHighway).as("drives on to the connected highway sometimes").isTrue();
    }

    @Test // SIM-2
    void continuesAtTheSamePlaceAfterARestart() throws Exception {
        startSimulator(false, KEY);
        simulation().sync();
        VehicleSimulator car = simulation().vehicle(3);
        car.changeRoute(car.route(), 42.5);
        double[] before = car.position();
        String route = car.route().name();
        simulation().savePositions();

        startSimulator(false, KEY);
        simulation().sync();
        assertThat(simulation().vehicle(3).route().name()).isEqualTo(route);
        assertThat(simulation().vehicle(3).position()).containsExactly(before, within(1e-9));

        // A file from an older version has no route, so the position means nothing
        Files.writeString(folder.resolve("data/state.json"), "[{\"waypointIndex\":201,\"progress\":0.7,\"vehicleId\":3}]");
        startSimulator(false, KEY);
        simulation().sync();
        assertThat(simulation().vehicle(3).status()).isEqualTo(Status.RUNNING);
    }

    // ---- Sending ----

    @Test // SIM-3
    void pingsWaitWhileTheBackendIsDownAndArriveInOrder() throws Exception {
        startSimulator(false, KEY);
        simulation().sync();
        simulation().recordPings();
        sender().sendWaiting();
        assertThat(received).hasSize(1);
        assertThat(received.get(0).fieldNames()).toIterable().containsExactlyInAnyOrder("vehicleId", "latitude", "longitude",
                "timestamp", "speedKmH", "status", "routeName");

        backend.stop(0);
        for (int i = 0; i < 5; i++) {
            sender().addAlways(new Ping(3, 10 + i, 78, "t" + i, 60, "DRIVING", "South"));
        }
        sender().sendWaiting();
        simulation().recordPings();
        simulation().recordPings();
        assertThat(sender().waiting()).as("one ping every 10 seconds while offline").isEqualTo(5);
        assertThat(simulation().problem()).contains("cannot be reached");

        startBackend();
        Thread.sleep(5100);
        sender().sendWaiting();
        assertThat(received.stream().skip(1).map(p -> p.get("timestamp").asText())).containsExactly("t0", "t1", "t2", "t3", "t4");
        assertThat(simulation().problem()).isNull();
    }

    @Test
    void refusedPingDoesNotBlockTheOthers() {
        startSimulator(false, KEY);
        answer.set(400);
        sender().add(new Ping(99, 10, 78, "t", 60, "DRIVING", "South"));
        sender().sendWaiting();
        assertThat(sender().waiting()).isZero();
        assertThat(sender().problem()).isNull();
        answer.set(500);
        sender().add(new Ping(3, 10, 78, "t", 60, "DRIVING", "South"));
        sender().sendWaiting();
        assertThat(sender().waiting()).as("kept after a server error").isEqualTo(1);
    }

    @Test
    void wrongKeyIsExplained() {
        startSimulator(false, "wrong");
        simulation().sync();
        assertThat(http.getForObject(url("/api/simulation/status"), JsonNode.class).get("problem").asText()).contains("IOT_API_KEY");
    }

    // ---- Controls ----

    @Test
    void scenariosWorkFromTheDashboard() {
        startSimulator(false, KEY);
        simulation().sync();
        VehicleSimulator car = simulation().vehicle(3);
        car.changeRoute(car.route(), 20);

        assertThat(control(3, "jump").getStatusCode().value()).isEqualTo(200);
        assertThat(car.km()).isEqualTo(50);
        control(3, "detour");
        assertThat(car.isOnDetour()).isTrue();
        control(3, "lose-signal");
        simulation().recordPings();
        assertThat(sender().waiting()).isZero();
        assertThat(http.getForObject(url("/api/iot/live-locations"), JsonNode.class)).isEmpty();
        control(3, "restore-signal");
        simulation().recordPings();
        assertThat(sender().waiting()).isEqualTo(1);
        control(3, "stop");
        assertThat(sender().waiting()).as("one last ping beside the road").isEqualTo(2);
        assertThat(control(3, "jump").getStatusCode().value()).isEqualTo(400);
        assertThat(control(77, "start").getStatusCode().value()).isEqualTo(404);
        assertThat(control(3, "explode").getStatusCode().value()).isEqualTo(404);

        assertThat(http.postForObject(url("/api/simulation/start-all"), null, JsonNode.class).get("started").asInt()).isEqualTo(2);
        JsonNode rows = http.getForObject(url("/api/simulation/vehicles"), JsonNode.class);
        assertThat(rows.get(0).get("vehicleNumber").asText()).isEqualTo("TN1");
        assertThat(rows.get(0).get("iotStatus").asText()).isEqualTo("RUNNING");
        assertThat(http.postForObject(url("/api/simulation/stop-all"), null, JsonNode.class).get("stopped").asInt()).isEqualTo(2);
    }

    private ResponseEntity<String> control(long id, String action) {
        return http.postForEntity(url("/api/simulation/vehicles/" + id + "/" + action), null, String.class);
    }

    @Test // SIM-4, SIM-5
    void startsWithoutTheBackendAndUsesNewSettingsAtOnce() throws Exception {
        backend.stop(0);
        startSimulator(true, KEY);
        waitFor(() -> simulation().problem() != null && simulation().problem().contains("cannot be reached"), 20);
        startBackend();
        waitFor(() -> received.size() >= 2, 30);

        JsonNode settings = http.getForObject(url("/api/iot/settings"), JsonNode.class);
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        String faster = settings.toString().replace("\"sendMs\":2000", "\"sendMs\":100");
        assertThat(http.exchange(url("/api/iot/settings"), HttpMethod.PUT, new HttpEntity<>(faster, headers), String.class)
                .getStatusCode().value()).isEqualTo(200);
        Thread.sleep(2500); // the interval that was already running
        int before = received.size();
        Thread.sleep(3000);
        assertThat(received.size() - before).as("pings in 3 seconds").isGreaterThan(8);

        ResponseEntity<JsonNode> refused = http.exchange(url("/api/iot/settings"), HttpMethod.PUT,
                new HttpEntity<>(faster.replace("\"maxKmH\":80", "\"maxKmH\":900"), headers), JsonNode.class);
        assertThat(refused.getStatusCode().value()).isEqualTo(400);
        assertThat(refused.getBody().get("message").asText()).contains("Driving speed");
        assertThat(received).allSatisfy(p -> assertThat(p.get("longitude").asDouble()).isCloseTo(78, within(0.01)));
    }
}
