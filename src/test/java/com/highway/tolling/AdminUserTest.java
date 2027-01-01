package com.highway.tolling;

import com.highway.tolling.model.AnomalySeverity;
import com.highway.tolling.model.AnomalyType;
import com.highway.tolling.model.Bill;
import com.highway.tolling.model.BillStatus;
import com.highway.tolling.model.HighwayUsage;
import com.highway.tolling.model.User;
import com.highway.tolling.model.UserNotification;
import com.highway.tolling.model.UserRole;
import com.highway.tolling.model.Vehicle;
import com.highway.tolling.security.PasswordService;
import com.highway.tolling.service.AlertService;
import com.highway.tolling.service.UserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The admin's Users page: the list, blocking, changing details and adding money. */
class AdminUserTest extends ApiTest {

    private static final String PASSWORD = "correct-horse";

    @Autowired private AlertService alerts;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private PasswordService passwords;
    @Autowired private UserService userService;
    @Autowired private TransactionTemplate transaction;

    private User asha;
    private User ben;

    @BeforeEach
    void setUp() {
        ben = users.save(new User("ben", "ben@example.test", "9000000002"));
        asha = users.save(new User("Asha", "asha@example.test", "9000000001"));
        asha.setPasswordHash(passwords.hash(PASSWORD));
        asha = users.save(asha);
        User root = new User("Root", "root@example.test", "9000000003");
        root.setRole(UserRole.ADMIN);
        users.save(root);
        wallet(asha, 120);
    }

    private ResultActions list() throws Exception {
        return mvc.perform(get("/api/admin/users")).andExpect(status().isOk());
    }

    private ResultActions change(User user, String name, String email, String phone) throws Exception {
        return mvc.perform(put("/api/users/{id}", user.getUserId()).contentType(MediaType.APPLICATION_JSON).content("""
                {"name": "%s", "email": "%s", "phoneNumber": "%s"}
                """.formatted(name, email, phone)));
    }

    private ResultActions block(User user, String way) throws Exception {
        return mvc.perform(post("/api/admin/users/{id}/{way}", user.getUserId(), way));
    }

    private User reload(User user) {
        return users.findById(user.getUserId()).orElseThrow();
    }

    private List<String> told(User user) {
        return notifications.findByUserIdOrderByCreatedAtDesc(user.getUserId()).stream()
                .map(UserNotification::getMessage).toList();
    }

    private HighwayUsage trip(Vehicle car, LocalDateTime end) {
        HighwayUsage trip = new HighwayUsage(car, highways.findAll().get(0), LocalDateTime.now().minusDays(40), 10.0, 78.0);
        trip.setDistanceTraveled(50.0);
        trip.setExitTimestamp(end);
        return usage.save(trip);
    }

    private void bill(Vehicle car, String month, String amount, BillStatus status) {
        Bill bill = new Bill(asha.getUserId(), 50.0, new BigDecimal(amount), month, LocalDate.of(2026, 12, 16));
        bill.setStatus(status);
        bills.save(bill);
        jdbc.update("UPDATE highway_usage SET bill_id = ? WHERE id = ?", bill.getBillId(), trip(car, LocalDateTime.now()).getId());
    }

    // ---- The list ----

    @Test
    void usersAreListedByNameWithoutAdmins() throws Exception {
        list().andExpect(jsonPath("$[*].name", contains("Asha", "ben")))
                .andExpect(jsonPath("$[0].balance").value(120.0)).andExpect(jsonPath("$[0].hasPassword").value(true))
                .andExpect(jsonPath("$[0].blocked").value(false))
                // Ben has neither a password nor a wallet
                .andExpect(jsonPath("$[1].balance").value(0)).andExpect(jsonPath("$[1].hasPassword").value(false))
                .andExpect(jsonPath("$[1].vehicles").isEmpty()).andExpect(jsonPath("$[1].unpaid").isEmpty());
    }

    @Test
    void onlyBillsThatMustBePaidAreListed() throws Exception {
        highway();
        Vehicle car = car("TEST-1", asha);
        bill(car, "2026-12", "62.40", BillStatus.PENDING);
        bill(car, "2026-11", "1204.00", BillStatus.OVERDUE);
        bill(car, "2026-10", "80.00", BillStatus.PAID);
        bills.save(new Bill(asha.getUserId(), 50.0, new BigDecimal("62.40"), "2026-12", LocalDate.now())); // repeats a bill

        list().andExpect(jsonPath("$[0].unpaid[*].month", contains("2026-11", "2026-12")))
                .andExpect(jsonPath("$[0].unpaid[*].amount", contains(1204.0, 62.4)))
                .andExpect(jsonPath("$[0].unpaid[*].overdue", contains(true, false)));
    }

    @Test
    void vehiclesShowWhatIsGoingOn() throws Exception {
        highway();
        trip(car("DRIVING", asha), null);
        alerts.raise(car("ALERT", asha).getVehicleId(), AnomalyType.SUSPICIOUS_DISTANCE, AnomalySeverity.MEDIUM, "Jumped.");
        Vehicle sold = car("SOLD", asha);
        postJson("/api/vehicle-requests", """
                {"userId": "%d", "requestType": "SELL", "vehicleId": "%d", "newOwnerEmail": "ben@example.test"}
                """.formatted(asha.getUserId(), sold.getVehicleId())).andExpect(status().isOk());
        postJson("/api/vehicle-requests", """
                {"userId": "%d", "requestType": "ADD", "requestedVehicleNumber": "TN45 CX 2210", "requestedVehicleType": "BUS"}
                """.formatted(asha.getUserId())).andExpect(status().isOk());

        list().andExpect(jsonPath("$[0].vehicles[*].number", contains("DRIVING", "ALERT", "SOLD", "TN45CX2210")))
                .andExpect(jsonPath("$[0].vehicles[*].driving", contains(true, false, false, false)))
                .andExpect(jsonPath("$[0].vehicles[*].gpsProblem", contains(false, true, false, false)))
                .andExpect(jsonPath("$[0].vehicles[2].requested").value("SELL"))
                .andExpect(jsonPath("$[0].vehicles[3].requested").value("ADD"))
                .andExpect(jsonPath("$[0].vehicles[3].type").value("BUS"))
                .andExpect(jsonPath("$[0].vehicles[3].vehicleId").doesNotExist());
    }

    // ---- Blocking ----

    private ResultActions login(MockMvc web, String password) throws Exception {
        return web.perform(post("/api/auth/login").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\": \"asha@example.test\", \"password\": \"" + password + "\"}"));
    }

    @Test
    void blockedUserIsLoggedOutAndCannotLogInUntilUnblocked() throws Exception {
        MockMvc web = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        MockHttpSession session = (MockHttpSession) login(web, PASSWORD).andExpect(status().isOk())
                .andReturn().getRequest().getSession(false);
        String own = "/api/wallets/user/" + asha.getUserId();
        web.perform(get(own).session(session)).andExpect(status().isOk());

        block(asha, "block").andExpect(status().isOk());
        list().andExpect(jsonPath("$[*].blocked", contains(true, false)));
        web.perform(get(own).session(session)).andExpect(status().isUnauthorized());
        login(web, PASSWORD).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("Your account is blocked. Please ask an admin."));
        // Whoever does not know the password learns nothing
        login(web, "not-the-password").andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Email or password is incorrect."));

        block(asha, "unblock").andExpect(status().isOk());
        login(web, PASSWORD).andExpect(status().isOk());
        web.perform(get(own).session(session)).andExpect(status().isUnauthorized()); // the old session stays closed
    }

    @Test
    void aNewPasswordDoesNotUndoABlock() throws Exception {
        String link = passwords.createLinkFor(asha.getUserId());
        block(asha, "block");
        passwords.setPassword(link.substring(link.indexOf('#') + 1), "brand-new-pass");
        login(mvc, "brand-new-pass").andExpect(status().isForbidden());
    }

    @Test
    void somethingSavedAtTheSameMomentDoesNotUndoABlock() {
        transaction.executeWithoutResult(status -> {
            User loadedBefore = reload(asha);
            Thread admin = new Thread(() -> userService.setBlocked(asha.getUserId(), true));
            admin.start();
            try {
                admin.join();
            } catch (InterruptedException e) {
                throw new IllegalStateException(e);
            }
            loadedBefore.setName("Asha K");
        });
        assertThat(reload(asha).getName()).isEqualTo("Asha K");
        assertThat(reload(asha).isBlocked()).isTrue();
    }

    @Test
    void adminsAndUnknownUsersCannotBeBlocked() throws Exception {
        User root = users.findByEmailIgnoreCase("root@example.test").orElseThrow();
        block(root, "block").andExpect(status().isNotFound()).andExpect(jsonPath("$.message").value("User not found."));
        assertThat(reload(root).isBlocked()).isFalse();
        mvc.perform(post("/api/admin/users/999999/block")).andExpect(status().isNotFound());
        change(root, "Root", "mine@example.test", "9000000003").andExpect(status().isNotFound());
    }

    // ---- Changing details ----

    @Test
    void userIsToldWhatAnAdminChanged() throws Exception {
        change(asha, " Asha K ", "Asha.K@example.test", "9000000001").andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("asha.k@example.test"));
        assertThat(reload(asha).getName()).isEqualTo("Asha K");
        assertThat(told(asha)).containsExactly(
                "An admin changed your details. Your name is now Asha K. Log in with asha.k@example.test from now on.");
        change(asha, "Asha K", "asha.k@example.test", "9000000001").andExpect(status().isOk());
        assertThat(told(asha)).hasSize(1);
    }

    @ParameterizedTest
    @CsvSource({ "Asha,BEN@example.test,9000000001", "Asha,asha@example.test,9000000002",
            "Asha,no-email,9000000001", "'',asha@example.test,9000000001", "Asha,asha@example.test,abc" })
    void detailsThatAreTakenOrWrongAreRefused(String name, String email, String phone) throws Exception {
        change(asha, name, email, phone).andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").isNotEmpty());
        assertThat(reload(asha).getEmail()).isEqualTo("asha@example.test");
        assertThat(reload(asha).getPhoneNumber()).isEqualTo("9000000001");
        assertThat(told(asha)).isEmpty();
    }

    // ---- Adding money ----

    @Test
    void userIsToldAboutMoneyFromAnAdmin() throws Exception {
        postJson("/api/admin/wallets/user/" + asha.getUserId() + "/topup", "{\"amount\": \"500\"}").andExpect(status().isOk());
        list().andExpect(jsonPath("$[0].balance").value(620.0));
        assertThat(told(asha)).containsExactly("An admin added ₹500.00 to your wallet.");
    }
}
