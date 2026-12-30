package com.highway.iot;

import com.highway.iot.model.Route;
import com.highway.iot.model.SimulatorSettings;
import com.highway.iot.model.VehicleSimulator;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

/** How one vehicle moves. */
class DrivingTest {

    private static final SimulatorSettings.Driving DRIVING = SimulatorSettings.defaults().driving();
    private static final SimulatorSettings.Driving NO_DETOURS = new SimulatorSettings.Driving(40, 80, 5, 30, 0.15, 0.05, 0);

    /** The recorded road from the backend's tests, 26 km with every bend. */
    static Route realRoad() throws Exception {
        JsonNode file = new ObjectMapper().readTree(new File("../src/test/resources/routes/bhubaneswar-cuttack.json"));
        return new Route(1, 0, "Test road", points(file.get("out")), List.of(points(file.get("out")), points(file.get("back"))));
    }

    private static List<double[]> points(JsonNode line) {
        List<double[]> points = new ArrayList<>();
        line.forEach(p -> points.add(new double[] { p.get(0).asDouble(), p.get(1).asDouble() }));
        return points;
    }

    private static VehicleSimulator driving(Route route, double km) {
        VehicleSimulator vehicle = new VehicleSimulator(7, route, km);
        vehicle.start();
        return vehicle;
    }

    @Test
    void routeKnowsLengthAndPlaces() throws Exception {
        Route route = realRoad();
        assertThat(route.lengthKm()).isCloseTo(26.2, within(0.1));
        assertThat(route.at(0)).containsExactly(route.start());
        for (double km = 0; km < route.lengthKm(); km += 0.37) {
            assertThat(route.distanceKmTo(route.at(km))).isLessThan(0.001);
        }
        assertThat(Route.distanceKm(route.at(5), route.at(5.1))).isLessThanOrEqualTo(0.1001);
    }

    @Test // SIM-2
    void drivesTheWholeRoadWithoutTeleporting() throws Exception {
        Route route = realRoad();
        VehicleSimulator vehicle = driving(route, 0);
        double[] before = vehicle.position();
        double seconds = 0;
        while (!vehicle.move(0.5, NO_DETOURS)) {
            double[] now = vehicle.position();
            assertThat(Route.distanceKm(before, now) * 7200).isLessThanOrEqualTo(80.5); // km/h
            assertThat(route.distanceKmTo(now)).isLessThan(0.001);
            before = now;
            seconds += 0.5;
        }
        assertThat(route.lengthKm() / (seconds / 3600)).as("average speed").isBetween(25.0, 80.0);
        assertThat(vehicle.isAtEnd()).isTrue();
    }

    @Test
    void detourLeavesTheHighwayAndReturnsSmoothly() throws Exception {
        Route route = realRoad();
        VehicleSimulator vehicle = driving(route, 10);
        assertThat(vehicle.startDetour()).isTrue();
        assertThat(vehicle.startDetour()).isFalse();
        double farthest = 0;
        double[] before = vehicle.position();
        while (vehicle.isOnDetour()) {
            vehicle.move(0.5, NO_DETOURS);
            double[] now = vehicle.position();
            assertThat(Route.distanceKm(before, now) * 7200).isLessThan(120);
            farthest = Math.max(farthest, route.distanceKmTo(now));
            before = now;
        }
        assertThat(farthest).isGreaterThan(0.25);
        assertThat(route.distanceKmTo(vehicle.position())).isLessThan(0.02);
    }

    @Test
    void parksClearlyOffTheRoadAndContinuesWhereItWas() throws Exception {
        Route route = realRoad();
        for (double km = 0; km <= route.lengthKm(); km += 0.5) {
            VehicleSimulator vehicle = driving(route, km);
            vehicle.park();
            assertThat(route.distanceKmTo(vehicle.position())).as("parked at km " + km).isGreaterThan(0.25);
            assertThat(vehicle.move(10, DRIVING)).isFalse();
            assertThat(vehicle.speedKmH()).isZero();
            vehicle.start();
            assertThat(vehicle.position()).containsExactly(route.at(km), within(1e-12));
        }
    }

    @Test
    void jumpIsFarAndStaysOnTheRoute() throws Exception {
        Route route = realRoad();
        for (double km : new double[] { 0, 12, 20, 26 }) {
            VehicleSimulator vehicle = driving(route, km);
            assertThat(vehicle.jump()).isTrue();
            assertThat(Math.abs(vehicle.km() - km)).isGreaterThan(8);
            assertThat(vehicle.km()).isBetween(0.0, route.lengthKm());
        }
        assertThat(new VehicleSimulator(1, route, 3).jump()).as("parked").isFalse();
    }

    @Test
    void wrongSettingsAreRefused() {
        assertThatThrownBy(() -> new SimulatorSettings.Driving(90, 80, 5, 30, 0.1, 0.1, 0)).hasMessageContaining("Driving speed");
        assertThatThrownBy(() -> new SimulatorSettings.Driving(40, 80, 5, 30, 0.8, 0.3, 0)).hasMessageContaining("together");
        assertThatThrownBy(() -> new SimulatorSettings.Intervals(0, 2000, 5000)).hasMessageContaining("Move interval");
        assertThatThrownBy(() -> new SimulatorSettings(null, null, null)).hasMessageContaining("incomplete");
    }
}
