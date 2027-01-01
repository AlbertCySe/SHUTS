package com.highway.tolling;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.highway.tolling.demo.DemoData;
import com.highway.tolling.model.Bill;
import com.highway.tolling.model.BillStatus;
import com.highway.tolling.model.HighwayUsage;
import com.highway.tolling.model.User;
import com.highway.tolling.model.Vehicle;
import com.highway.tolling.repository.*;
import com.highway.tolling.service.TripService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** What someone finds who starts the demo for the first time. Only the place of the database differs. */
@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:demo;MODE=MySQL;DB_CLOSE_DELAY=-1")
@ActiveProfiles("demo")
class DemoDataTest {

    @Autowired private WebApplicationContext context;
    @Autowired private ObjectMapper json;
    @Autowired private DemoData demo;
    @Autowired private UserRepository users;
    @Autowired private HighwayRepository highways;
    @Autowired private VehicleRepository vehicles;
    @Autowired private BillRepository bills;
    @Autowired private HighwayUsageRepository usage;
    @Autowired private TripService trips;

    private MockMvc web;

    @BeforeEach
    void setUp() {
        web = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    private MockHttpSession login(DemoData.Account account) throws Exception {
        return (MockHttpSession) web.perform(post("/api/auth/login").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("email", account.email(), "password", account.password()))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.role").value(account.role()))
                .andReturn().getRequest().getSession(false);
    }

    @Test
    void loginPageGetsLoginsThatWork() throws Exception {
        web.perform(get("/api/auth/demo")).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].email").value(DemoData.USER.email()))
                .andExpect(jsonPath("$[1].password").value(DemoData.ADMIN.password()));
        login(DemoData.USER);
        web.perform(get("/api/admin/stats").session(login(DemoData.ADMIN))).andExpect(status().isOk());
    }

    @Test
    void demoUserIsNotAnAdmin() throws Exception {
        web.perform(get("/api/admin/stats").session(login(DemoData.USER))).andExpect(status().isForbidden());
    }

    @Test
    void everyPageHasSomethingToShow() throws Exception {
        assertThat(highways.findAll()).hasSize(25).allSatisfy(h -> assertThat(h.getRoadLengthKm()).isPositive());
        assertThat(vehicles.findAll()).extracting(Vehicle::getStatus).contains("ACTIVE", "INACTIVE");

        User asha = users.findByEmailIgnoreCase(DemoData.USER.email()).orElseThrow();
        assertThat(trips.latest(asha.getUserId(), 50)).hasSizeGreaterThan(4)
                .allSatisfy(trip -> assertThat(trip.fromKm()).as("place of " + trip).isNotNull());
        assertThat(bills.findByUserId(asha.getUserId())).extracting(Bill::getStatus)
                .containsExactlyInAnyOrder(BillStatus.PAID, BillStatus.PENDING);
        assertThat(usage.findAll()).filteredOn(trip -> trip.getBillId() == null).extracting(HighwayUsage::getUserId)
                .as("trips left for the admin to bill").anyMatch(id -> !id.equals(asha.getUserId()));

        MockHttpSession admin = login(DemoData.ADMIN);
        for (String list : List.of("/api/admin/wallets/recharge-requests", "/api/admin/alerts")) {
            web.perform(get(list).session(admin)).andExpect(status().isOk()).andExpect(jsonPath("$[0]").exists());
        }
        web.perform(get("/api/vehicle-requests/pending/count").session(admin)).andExpect(jsonPath("$.count").value(1));
        web.perform(get("/api/profile-requests/pending/count").session(admin)).andExpect(jsonPath("$.count").value(1));
    }

    @Test
    void secondStartAddsNothing() {
        long before = users.count();
        demo.run(null);
        assertThat(users.count()).isEqualTo(before);
    }

    @Test
    void refusesToRunWhereOthersCouldLogIn() {
        for (String address : List.of("", "0.0.0.0", "192.0.2.1")) {
            assertThatThrownBy(() -> start(address, "jdbc:h2:mem:x")).as(address).isInstanceOf(IllegalStateException.class);
        }
        assertThatThrownBy(() -> start("127.0.0.1", "jdbc:mysql://localhost/tolling_system"))
                .isInstanceOf(IllegalStateException.class);
    }

    private static DemoData start(String address, String database) throws Exception {
        return new DemoData(address, database, null, null, null, null, null, null, null, null, null, null, null, null, null);
    }
}
