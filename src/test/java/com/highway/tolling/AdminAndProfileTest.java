package com.highway.tolling;

import com.highway.tolling.model.*;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

import java.time.LocalDateTime;
import java.time.YearMonth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.closeTo;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** The requests the frontend sends for profiles, vehicles, billing and reports. */
class AdminAndProfileTest extends ApiTest {

    private void trip(Vehicle vehicle, Highway highway, LocalDateTime entry, double km) {
        HighwayUsage trip = new HighwayUsage(vehicle.getVehicleId(), highway.getHighwayId(), entry, 10.0, 78.0);
        trip.setDistanceTraveled(km);
        trip.setExitTimestamp(entry.plusMinutes(30));
        usage.save(trip);
    }

    private Vehicle reload(Vehicle vehicle) {
        return vehicles.findById(vehicle.getVehicleId()).orElseThrow();
    }

    @Test // FUN-1
    void approvedProfileRequestChangesTheUser() throws Exception {
        User asha = user("Asha");
        postJson("/api/profile-requests", """
                {"userId": %d, "requestedName": "Asha K", "requestedEmail": "", "requestedPhone": ""}
                """.formatted(asha.getUserId())).andExpect(status().isOk());
        Long id = profileRequests.findAll().get(0).getId();

        mvc.perform(put("/api/profile-requests/{id}/approve", id)).andExpect(status().isOk());

        User saved = users.findById(asha.getUserId()).orElseThrow();
        assertThat(saved.getName()).isEqualTo("Asha K");
        assertThat(saved.getEmail()).isEqualTo("asha@example.test");
    }

    @Test // FUN-2
    void browserMayToggleAVehicle() throws Exception {
        Vehicle car = car("TEST-1", user("Asha"));
        mvc.perform(options("/api/vehicles/{id}/toggle-status", car.getVehicleId())
                .header("Origin", "http://localhost:3000")
                .header("Access-Control-Request-Method", "PATCH"))
                .andExpect(status().isOk());

        mvc.perform(patch("/api/vehicles/{id}/toggle-status", car.getVehicleId())
                .header("Origin", "http://localhost:3000"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("INACTIVE"));
    }

    @Test // FUN-10
    void scrappedVehicleCannotBeReactivated() throws Exception {
        Vehicle car = car("TEST-1", user("Asha"));
        car.setStatus("SCRAPED"); // spelling used by earlier versions
        vehicles.save(car);

        mvc.perform(patch("/api/vehicles/{id}/toggle-status", car.getVehicleId()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").isNotEmpty());
        assertThat(reload(car).getStatus()).isEqualTo("SCRAPPED");
    }

    @Test // FUN-3
    void editingAVehicleSavesNumberAndTypeAndKeepsTheOwner() throws Exception {
        User asha = user("Asha");
        Vehicle car = car("TEST-1", asha);

        mvc.perform(put("/api/vehicles/{id}", car.getVehicleId()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"vehicleNumber\": \"test-2\", \"vehicleType\": \"BUS\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ownerId").value(asha.getUserId()));

        assertThat(reload(car).getVehicleNumber()).isEqualTo("TEST-2");
        assertThat(reload(car).getVehicleType()).isEqualTo(VehicleType.BUS);
    }

    @Test // FUN-3
    void vehicleNumberAlreadyInUseIsRefused() throws Exception {
        User asha = user("Asha");
        Vehicle car = car("TEST-1", asha);
        car("TEST-2", asha);

        mvc.perform(put("/api/vehicles/{id}", car.getVehicleId()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"vehicleNumber\": \"TEST-2\", \"vehicleType\": \"CAR\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Vehicle number TEST-2 is already registered."));
        assertThat(reload(car).getVehicleNumber()).isEqualTo("TEST-1");
    }

    @Test // FUN-5
    void reportCanLoadLocationHistory() throws Exception {
        Vehicle car = car("TEST-1", user("Asha"));
        ping(car, 10.5, 78.0, LocalDateTime.now().minusMinutes(5));
        mvc.perform(get("/api/locations/vehicle/{id}/history", car.getVehicleId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));
    }

    @Test // FUN-7
    void notificationsReportWhetherTheyWereRead() throws Exception {
        User asha = user("Asha");
        Long id = notifications.save(new UserNotification(asha.getUserId(), "Hello", "Text")).getId();
        mvc.perform(put("/api/notifications/{id}/read", id)).andExpect(status().isOk());
        mvc.perform(get("/api/notifications/user/{id}", asha.getUserId()))
                .andExpect(jsonPath("$[0].read").value(true));
    }

    @Test // FUN-8
    void tollThisMonthComesFromThisMonthsTripsOnly() throws Exception {
        User asha = user("Asha");
        Vehicle car = car("TEST-1", asha);
        Highway highway = highway();
        LocalDateTime firstOfMonth = YearMonth.now().atDay(1).atStartOfDay();
        trip(car, highway, firstOfMonth, 10);
        trip(car, highway, firstOfMonth.minusDays(1), 99);

        mvc.perform(get("/api/highway-usage/user/{id}/current-month", asha.getUserId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.month").value(YearMonth.now().toString()))
                .andExpect(jsonPath("$.totalAmount").value(closeTo(20.0, 0.001)));
    }

    @Test // FUN-10
    void billingButtonsExplainWhatHappened() throws Exception {
        User asha = user("Asha");
        String url = "/api/admin/generate-bill/user/" + asha.getUserId();
        mvc.perform(post(url)).andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").isNotEmpty());

        trip(car("TEST-1", asha), highway(), YearMonth.now().minusMonths(1).atDay(5).atTime(9, 0), 10);

        mvc.perform(post("/api/admin/generate-bills")).andExpect(status().isOk())
                .andExpect(jsonPath("$.billsGenerated").value(1))
                .andExpect(jsonPath("$.message").value("1 bill created for last month."));
    }

    @Test // FUN-10
    void adminVehicleListShowsTheRealStatus() throws Exception {
        Vehicle car = car("TEST-1", user("Asha"));
        car.setStatus("INACTIVE");
        vehicles.save(car);
        mvc.perform(get("/api/admin/vehicles")).andExpect(jsonPath("$[0].status").value("INACTIVE"));
    }

    @Test
    void approvedScrapRequestUsesTheCorrectSpelling() throws Exception {
        User asha = user("Asha");
        Vehicle car = car("TEST-1", asha);
        postJson("/api/vehicle-requests", """
                {"userId": "%d", "requestType": "SCRAP", "vehicleId": "%d", "reason": "Old"}
                """.formatted(asha.getUserId(), car.getVehicleId())).andExpect(status().isOk());
        Long id = vehicleRequests.findAll().get(0).getId();
        mvc.perform(put("/api/vehicle-requests/{id}/approve", id)).andExpect(status().isOk());
        assertThat(reload(car).getStatus()).isEqualTo("SCRAPPED");
    }
}
