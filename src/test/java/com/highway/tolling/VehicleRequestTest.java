package com.highway.tolling;

import com.highway.tolling.config.DatabaseUpgrade;
import com.highway.tolling.model.User;
import com.highway.tolling.model.UserNotification;
import com.highway.tolling.model.UserRole;
import com.highway.tolling.model.Vehicle;
import com.highway.tolling.model.VehicleType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.ResultActions;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Users ask for changes to their vehicles; an approval carries them out. */
class VehicleRequestTest extends ApiTest {

    @Autowired private DatabaseUpgrade upgrade;
    @Autowired private JdbcTemplate jdbc;

    private User asha;
    private User ben;
    private Vehicle car;

    @BeforeEach
    void setUp() {
        asha = user("Asha");
        ben = user("Ben");
        car = car("TN45AB1234", asha);
    }

    /** `more` is a further field, such as "newOwnerEmail": "..." */
    private ResultActions ask(String type, String more) throws Exception {
        return postJson("/api/vehicle-requests", """
                {"userId": "%d", "requestType": "%s", "vehicleId": "%s"%s}
                """.formatted(asha.getUserId(), type, type.equals("ADD") ? "" : car.getVehicleId(),
                more.isEmpty() ? "" : ", " + more));
    }

    private void decide(String decision) throws Exception {
        Long id = vehicleRequests.findAll().stream().mapToLong(request -> request.getId()).max().orElseThrow();
        mvc.perform(put("/api/vehicle-requests/{id}/{decision}", id, decision)).andExpect(status().isOk());
    }

    private Vehicle reload() {
        return vehicles.findById(car.getVehicleId()).orElseThrow();
    }

    private List<String> told(User user) {
        return notifications.findByUserIdOrderByCreatedAtDesc(user.getUserId()).stream()
                .map(UserNotification::getMessage).toList();
    }

    @Test
    void vehicleIsSoldToTheUserWithThatEmail() throws Exception {
        ask("SELL", "\"newOwnerEmail\": \" BEN@example.test \"").andExpect(status().isOk());
        assertThat(reload().getOwnerId()).isEqualTo(asha.getUserId());

        decide("approve");
        assertThat(reload().getOwnerId()).isEqualTo(ben.getUserId());
        assertThat(told(asha)).containsExactly("TN45AB1234 belongs to ben@example.test now.");
        assertThat(told(ben)).singleElement().asString().startsWith("TN45AB1234 was transferred to you.");
    }

    @ParameterizedTest
    @ValueSource(strings = { "nobody@example.test", "", "asha@example.test", "boss@example.test" })
    void vehicleCanOnlyBeSoldToAnotherUser(String email) throws Exception {
        User admin = new User("Boss", "boss@example.test", "9000000009");
        admin.setRole(UserRole.ADMIN);
        users.save(admin);
        ask("SELL", "\"newOwnerEmail\": \"" + email + "\"").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").isNotEmpty());
        ask("SELL", "\"newOwnerUserId\": \"" + ben.getUserId() + "\"").andExpect(status().isBadRequest());
        assertThat(vehicleRequests.count()).isZero();
    }

    @Test
    void numbersAreKeptWithoutSpacesSoThatNoVehicleIsAddedTwice() throws Exception {
        ask("ADD", "\"requestedVehicleNumber\": \" ka 03-cc 9012\", \"requestedVehicleType\": \"BUS\"").andExpect(status().isOk());
        decide("approve");
        assertThat(vehicles.findByVehicleNumber("KA03CC9012")).get()
                .satisfies(added -> assertThat(added.getVehicleType()).isEqualTo(VehicleType.BUS));

        ask("ADD", "\"requestedVehicleNumber\": \"tn45 ab 1234\", \"requestedVehicleType\": \"CAR\"")
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").value(containsString("already registered")));
        ask("MODIFY", "\"requestedVehicleNumber\": \"KA 03 CC 9012\"").andExpect(status().isBadRequest());
    }

    @ParameterizedTest
    @ValueSource(strings = { "", "12", "MYCAR", "TN45AB1234<b>", "TN45AB1234567890" })
    void numberMustLookLikeOne(String number) throws Exception {
        ask("ADD", "\"requestedVehicleNumber\": \"" + number + "\", \"requestedVehicleType\": \"CAR\"")
                .andExpect(status().isBadRequest());
    }

    @Test
    void numberAndTypeCanBeCorrected() throws Exception {
        ask("MODIFY", "\"requestedVehicleNumber\": \"TN45 AB 1235\", \"requestedVehicleType\": \"TRUCK\"").andExpect(status().isOk());
        decide("approve");
        assertThat(reload().getVehicleNumber()).isEqualTo("TN45AB1235");
        assertThat(reload().getVehicleType()).isEqualTo(VehicleType.TRUCK);
    }

    @Test
    void pausedVehicleCanBeUsedAgain() throws Exception {
        ask("DEACTIVATE", "").andExpect(status().isOk());
        decide("approve");
        assertThat(reload().getStatus()).isEqualTo("INACTIVE");
        ask("ACTIVATE", "").andExpect(status().isOk());
        decide("approve");
        assertThat(reload().getStatus()).isEqualTo("ACTIVE");
    }

    @Test
    void olderDemoDatabaseAcceptsTheNewKindOfRequest() throws Exception {
        String database = jdbc.execute((ConnectionCallback<String>) c -> c.getMetaData().getDatabaseProductName());
        assumeTrue("H2".equals(database), "only demo databases list the values in a check");
        jdbc.execute("ALTER TABLE vehicle_requests ADD CONSTRAINT old_list "
                + "CHECK (request_type IN ('ADD', 'DEACTIVATE', 'SELL', 'SCRAP', 'MODIFY'))");
        upgrade.run(null);
        ask("ACTIVATE", "").andExpect(status().isOk());
    }

    @Test
    void scrappedVehicleStaysScrapped() throws Exception {
        ask("SCRAP", "").andExpect(status().isOk());
        decide("approve");
        for (String type : List.of("ACTIVATE", "DEACTIVATE", "SCRAP", "MODIFY")) {
            ask(type, "").andExpect(status().isBadRequest());
        }
        ask("SELL", "\"newOwnerEmail\": \"ben@example.test\"").andExpect(status().isBadRequest());
        assertThat(reload().getStatus()).isEqualTo("SCRAPPED");
    }

    @Test
    void declinedRequestChangesNothingAndSaysWhatWasDeclined() throws Exception {
        ask("DEACTIVATE", "").andExpect(status().isOk());
        decide("reject");
        assertThat(reload().getStatus()).isEqualTo("ACTIVE");
        assertThat(told(asha)).containsExactly("An admin declined your request to pause TN45AB1234.");
    }

    @Test
    void unknownKindOfRequestIsRefused() throws Exception {
        ask("PAINT", "").andExpect(status().isBadRequest());
    }
}
