package com.highway.tolling;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.highway.tolling.demo.DemoData;
import com.highway.tolling.model.*;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Logins, and who may see or change what. Uses real logins, unlike the other tests, which run as an admin. */
class AccessTest extends ApiTest {

    private static final String PASSWORD = "correct-horse";

    @Autowired private PasswordEncoder encoder;
    @Autowired private ObjectMapper json;
    @Autowired private RequestMappingHandlerMapping requestMappingHandlerMapping;

    private MockMvc web;
    private User asha;
    private User ben;
    private Vehicle bensCar;

    @BeforeEach
    void setUp() {
        web = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        asha = account("Asha", UserRole.USER);
        ben = account("Ben", UserRole.USER);
        account("Root", UserRole.ADMIN);
        bensCar = car("BEN1", ben);
        wallet(ben, 100);
    }

    private User account(String name, UserRole role) {
        User user = new User(name, name.toLowerCase() + "@example.test", "90000000" + name.length() + role.ordinal());
        user.setRole(role);
        user.setPasswordHash(encoder.encode(PASSWORD));
        return users.save(user);
    }

    private ResultActions tryLogin(String email, String password) throws Exception {
        return send(null, HttpMethod.POST, "/api/auth/login", Map.of("email", email, "password", password));
    }

    private MockHttpSession login(String name) throws Exception {
        MvcResult result = tryLogin(name + "@example.test", PASSWORD).andExpect(status().isOk()).andReturn();
        return (MockHttpSession) result.getRequest().getSession(false);
    }

    private ResultActions send(MockHttpSession session, HttpMethod method, String url, Object body) throws Exception {
        MockHttpServletRequestBuilder call = request(method, url).with(csrf());
        if (session != null) call.session(session);
        if (body != null) call.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body));
        return web.perform(call);
    }

    /** Every endpoint in the app as "METHOD /path", so a new one cannot be forgotten here. */
    private List<String> endpoints() {
        List<String> found = new ArrayList<>();
        requestMappingHandlerMapping.getHandlerMethods().forEach((info, handler) -> {
            if (!handler.getBeanType().getName().startsWith("com.highway")) return;
            for (String path : info.getPatternValues()) {
                for (RequestMethod method : info.getMethodsCondition().getMethods()) found.add(method + " " + path);
            }
        });
        assertTrue(found.size() > 45, "only found " + found.size());
        return found;
    }

    @Test
    void guestsGet401Everywhere() throws Exception {
        List<String> open = new ArrayList<>();
        for (String endpoint : endpoints()) {
            String path = endpoint.split(" ")[1].replaceAll("\\{[^}]+}", "1");
            if (path.startsWith("/api/auth/")) continue;
            int status = send(null, HttpMethod.valueOf(endpoint.split(" ")[0]), path, Map.of())
                    .andReturn().getResponse().getStatus();
            if (status != 401) open.add(endpoint + " -> " + status);
        }
        assertEquals(List.of(), open);
    }

    @Test
    void usersGet403OnEverythingThatIsNotTheirs() throws Exception {
        Bill bill = bills.save(new Bill(ben.getUserId(), 10.0, new java.math.BigDecimal("20.00"), "2026-11", LocalDate.now()));
        UserNotification note = notifications.save(new UserNotification(ben.getUserId(), "Hi", "Private"));
        MockHttpSession session = login("asha");

        List<String> open = new ArrayList<>();
        for (String endpoint : endpoints()) {
            String path = endpoint.split(" ")[1];
            if (path.startsWith("/api/auth/") || endpoint.startsWith("GET /api/highways")) continue;
            String url = path.replace("{userId}", ben.getUserId().toString())
                    .replace("{vehicleId}", bensCar.getVehicleId().toString())
                    .replace("{billId}", bill.getBillId().toString())
                    .replace("{id}", path.startsWith("/api/notifications") ? note.getId().toString() : "1")
                    .replaceAll("\\{[^}]+}", "1");
            int status = send(session, HttpMethod.valueOf(endpoint.split(" ")[0]), url,
                    Map.of("userId", ben.getUserId().toString(), "amount", 5)).andReturn().getResponse().getStatus();
            if (status != 403) open.add(endpoint + " -> " + status);
        }
        assertEquals(List.of(), open);
    }

    @Test
    void usersCanReachTheirOwnData() throws Exception {
        MockHttpSession session = login("ben");
        long id = ben.getUserId();
        long car = bensCar.getVehicleId();
        for (String url : List.of("/api/users/" + id, "/api/users/" + id + "/vehicles", "/api/wallets/user/" + id,
                "/api/wallets/user/" + id + "/recharge-requests", "/api/wallets/user/" + id + "/transactions", "/api/bills/user/" + id,
                "/api/highway-usage/user/" + id + "/current-month", "/api/highway-usage/user/" + id + "/trips",
                "/api/highway-usage/user/" + id + "/trips/months",
                "/api/highway-usage/summary/" + car,
                "/api/locations/vehicle/" + car + "/history", "/api/notifications/user/" + id,
                "/api/notifications/user/" + id + "/unread-count", "/api/profile-requests/user/" + id,
                "/api/vehicle-requests/user/" + id, "/api/highways")) {
            assertEquals(200, send(session, HttpMethod.GET, url, null).andReturn().getResponse().getStatus(), url);
        }
        send(session, HttpMethod.POST, "/api/wallets/user/" + id + "/recharge-request", Map.of("amount", 50))
                .andExpect(status().isOk());
        send(session, HttpMethod.PUT, "/api/notifications/user/" + id + "/read-all", null).andExpect(status().isOk());
    }

    @Test
    void demoLoginsOnlyExistInDemoMode() throws Exception {
        send(null, HttpMethod.GET, "/api/auth/demo", null).andExpect(status().isNoContent());
        assertTrue(context.getBeansOfType(DemoData.class).isEmpty());
    }

    @Test
    void wrongPasswordAndUnknownEmailLookTheSame() throws Exception {
        String wrong = tryLogin("asha@example.test", "not-the-password")
                .andExpect(status().isUnauthorized()).andReturn().getResponse().getContentAsString();
        String unknown = tryLogin("nobody@example.test", PASSWORD)
                .andExpect(status().isUnauthorized()).andReturn().getResponse().getContentAsString();
        assertEquals(wrong, unknown);
    }

    @Test
    void phoneNumberIsNoLongerAPassword() throws Exception {
        User old = users.save(new User("Old", "old@example.test", "9000000009"));
        tryLogin(old.getEmail(), old.getPhoneNumber()).andExpect(status().isUnauthorized());
    }

    @Test
    void registeringNeverMakesAnAdmin() throws Exception {
        send(null, HttpMethod.POST, "/api/auth/register", Map.of("name", "Eve", "email", "Eve@example.test",
                "phoneNumber", "9111111111", "password", PASSWORD, "role", "ADMIN", "userId", asha.getUserId()))
                .andExpect(status().isCreated());
        User eve = users.findByEmailIgnoreCase("eve@example.test").orElseThrow();
        assertEquals(UserRole.USER, eve.getRole());
        assertNotEquals(asha.getUserId(), eve.getUserId());
        send(login("eve"), HttpMethod.GET, "/api/users", null).andExpect(status().isForbidden());
    }

    @Test
    void badRegistrationsAreExplained() throws Exception {
        for (Map<String, String> form : List.of(
                Map.of("name", "", "email", "x@example.test", "phoneNumber", "9111111111", "password", PASSWORD),
                Map.of("name", "X", "email", "not-an-email", "phoneNumber", "9111111111", "password", PASSWORD),
                Map.of("name", "X", "email", "x@example.test", "phoneNumber", "abc", "password", PASSWORD),
                Map.of("name", "X", "email", "x@example.test", "phoneNumber", "9111111111", "password", "short"),
                Map.of("name", "X", "email", "ASHA@example.test", "phoneNumber", "9111111111", "password", PASSWORD))) {
            send(null, HttpMethod.POST, "/api/auth/register", form)
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").isNotEmpty());
        }
    }

    @Test
    void passwordHashIsNeverSent() throws Exception {
        String list = send(login("root"), HttpMethod.GET, "/api/users", null).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertTrue(list.contains("ben@example.test"));
        assertFalse(list.contains("passwordHash") || list.contains("$2a$"));
    }

    @Test
    void logoutEndsTheSession() throws Exception {
        MockHttpSession session = login("asha");
        send(session, HttpMethod.GET, "/api/auth/me", null).andExpect(jsonPath("$.name").value("Asha"));
        send(session, HttpMethod.POST, "/api/auth/logout", null).andExpect(status().isNoContent());
        assertTrue(session.isInvalid());
    }

    @Test
    void changesNeedACsrfToken() throws Exception {
        web.perform(put("/api/notifications/user/{id}/read-all", asha.getUserId()).session(login("asha")))
                .andExpect(status().isForbidden());
    }

    @Test
    void passwordLinkWorksOnceAndEndsOldSessions() throws Exception {
        MockHttpSession before = login("asha");
        String body = send(login("root"), HttpMethod.POST, "/api/admin/users/" + asha.getUserId() + "/password-link", null)
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String link = JsonPath.read(body, "$.link");
        String token = link.substring(link.indexOf('#') + 1);

        send(null, HttpMethod.POST, "/api/auth/set-password", Map.of("token", token, "password", "short"))
                .andExpect(status().isBadRequest());
        send(null, HttpMethod.POST, "/api/auth/set-password", Map.of("token", token, "password", "brand-new-pass"))
                .andExpect(status().isOk());
        send(null, HttpMethod.POST, "/api/auth/set-password", Map.of("token", token, "password", "another-pass"))
                .andExpect(status().isBadRequest());

        tryLogin("asha@example.test", "brand-new-pass").andExpect(status().isOk());
        tryLogin("asha@example.test", PASSWORD).andExpect(status().isUnauthorized());
        send(before, HttpMethod.GET, "/api/users/" + asha.getUserId(), null).andExpect(status().isUnauthorized());
    }

    @Test
    void expiredPasswordLinkIsRefused() throws Exception {
        String hash = java.util.HexFormat.of().formatHex(
                java.security.MessageDigest.getInstance("SHA-256").digest("old-token".getBytes()));
        passwordTokens.save(new PasswordToken(asha.getUserId(), hash, LocalDateTime.now().minusMinutes(1)));
        send(null, HttpMethod.POST, "/api/auth/set-password", Map.of("token", "old-token", "password", "brand-new-pass"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void forgotPasswordDoesNotRevealWhoIsRegistered() throws Exception {
        String known = send(null, HttpMethod.POST, "/api/auth/forgot-password", Map.of("email", "asha@example.test"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String unknown = send(null, HttpMethod.POST, "/api/auth/forgot-password", Map.of("email", "nobody@example.test"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertEquals(json.readTree(known), json.readTree(unknown));
    }

    @Test
    void onlyADeviceWithTheKeyMaySendGpsData() throws Exception {
        String body = """
                {"vehicleId": %d, "latitude": 10.5, "longitude": 78.0, "timestamp": "%s"}
                """.formatted(bensCar.getVehicleId(), LocalDateTime.now().withNano(0));
        for (String key : List.of("", "wrong")) {
            web.perform(post("/api/iot/data").header("X-Device-Key", key)
                    .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isUnauthorized());
        }
        web.perform(post("/api/iot/data").header("X-Device-Key", DEVICE_KEY)
                .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isCreated());
        web.perform(get("/api/vehicles").header("X-Device-Key", DEVICE_KEY)).andExpect(status().isOk());
        // The key opens nothing else
        web.perform(get("/api/users").header("X-Device-Key", DEVICE_KEY)).andExpect(status().isForbidden());
        web.perform(get("/api/locations/vehicle/{id}/history", bensCar.getVehicleId()).header("X-Device-Key", DEVICE_KEY))
                .andExpect(status().isForbidden());
    }

    private Map<String, String> sale(User from, User to) {
        return Map.of("userId", from.getUserId().toString(), "requestType", "SELL",
                "vehicleId", bensCar.getVehicleId().toString(), "newOwnerUserId", to.getUserId().toString());
    }

    @Test
    void nobodyCanSellSomeoneElsesVehicle() throws Exception {
        MockHttpSession session = login("asha");
        send(session, HttpMethod.POST, "/api/vehicle-requests", sale(asha, asha)).andExpect(status().isBadRequest());
        send(session, HttpMethod.POST, "/api/vehicle-requests", sale(ben, asha)).andExpect(status().isForbidden());
        assertEquals(0, vehicleRequests.count());
    }

    @Test
    void rejectedVehicleRequestCannotBeApproved() throws Exception {
        send(login("ben"), HttpMethod.POST, "/api/vehicle-requests", sale(ben, asha)).andExpect(status().isOk());
        String url = "/api/vehicle-requests/" + vehicleRequests.findAll().get(0).getId();
        MockHttpSession admin = login("root");
        send(admin, HttpMethod.PUT, url + "/reject", null).andExpect(status().isOk());
        send(admin, HttpMethod.PUT, url + "/approve", null).andExpect(status().isBadRequest());
        assertEquals(ben.getUserId(), vehicles.findById(bensCar.getVehicleId()).orElseThrow().getOwnerId());
    }

    @Test
    void saleIsRefusedWhenTheVehicleWasSoldInTheMeantime() throws Exception {
        MockHttpSession session = login("ben");
        send(session, HttpMethod.POST, "/api/vehicle-requests", sale(ben, asha)).andExpect(status().isOk());
        send(session, HttpMethod.POST, "/api/vehicle-requests", sale(ben, asha)).andExpect(status().isOk());
        MockHttpSession admin = login("root");
        List<VehicleRequest> both = vehicleRequests.findAll();
        send(admin, HttpMethod.PUT, "/api/vehicle-requests/" + both.get(0).getId() + "/approve", null)
                .andExpect(status().isOk());
        send(admin, HttpMethod.PUT, "/api/vehicle-requests/" + both.get(1).getId() + "/approve", null)
                .andExpect(status().isBadRequest());
    }

    @Test
    void decidedProfileRequestCannotBeDecidedAgain() throws Exception {
        send(login("asha"), HttpMethod.POST, "/api/profile-requests", Map.of("userId", asha.getUserId().toString(),
                "requestedName", "Changed")).andExpect(status().isOk());
        String url = "/api/profile-requests/" + profileRequests.findAll().get(0).getId();
        MockHttpSession admin = login("root");
        send(admin, HttpMethod.PUT, url + "/reject", null).andExpect(status().isOk());
        send(admin, HttpMethod.PUT, url + "/approve", null).andExpect(status().isBadRequest());
        assertEquals("Asha", users.findById(asha.getUserId()).orElseThrow().getName());
    }
}
