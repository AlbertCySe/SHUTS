package com.highway.tolling;

import com.highway.tolling.model.AnomalySeverity;
import com.highway.tolling.model.AnomalyType;
import com.highway.tolling.model.Bill;
import com.highway.tolling.model.BillStatus;
import com.highway.tolling.model.Highway;
import com.highway.tolling.model.HighwayUsage;
import com.highway.tolling.model.User;
import com.highway.tolling.model.UserNotification;
import com.highway.tolling.model.Vehicle;
import com.highway.tolling.model.WalletRechargeRequest;
import com.highway.tolling.service.AlertService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.ResultActions;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The list on the admin's first page, and reminders for unpaid bills. */
class AdminRequestTest extends ApiTest {

    @Autowired private AlertService alerts;
    @Autowired private JdbcTemplate jdbc;

    private User asha;
    private User ben;
    private Vehicle car;

    @BeforeEach
    void setUp() {
        asha = user("Asha");
        ben = user("Ben");
        car = car("TN45AB1234", asha);
        wallet(asha, 100);
    }

    private ResultActions waiting() throws Exception {
        return mvc.perform(get("/api/admin/requests")).andExpect(status().isOk());
    }

    private void nothingWaits() throws Exception {
        waiting().andExpect(jsonPath("$.length()").value(0));
    }

    /** 50 km at ₹2 */
    private HighwayUsage trip(Highway highway) {
        HighwayUsage trip = new HighwayUsage(car, highway, LocalDateTime.now().minusDays(40), 10.0, 78.0);
        trip.setDistanceTraveled(50.0);
        return usage.save(trip);
    }

    /** A bill of ₹1,204 for a trip in November 2026 */
    private Bill bill(BillStatus status, boolean tried) {
        Bill bill = new Bill(asha.getUserId(), 50.0, new BigDecimal("1204.00"), "2026-11", LocalDate.of(2026, 12, 16));
        bill.setStatus(status);
        bill.setAutoDeductAttempted(tried);
        bills.save(bill);
        Long tripId = trip(highway()).getId();
        jdbc.update("UPDATE highway_usage SET bill_id = ? WHERE id = ?", bill.getBillId(), tripId);
        return bill;
    }

    private ResultActions remind(Bill bill) throws Exception {
        return mvc.perform(post("/api/admin/bills/{id}/remind", bill.getBillId()));
    }

    private List<String> told(User user) {
        return notifications.findByUserIdOrderByCreatedAtDesc(user.getUserId()).stream()
                .map(UserNotification::getMessage).toList();
    }

    @Test
    void emptyWhenNothingWaits() throws Exception {
        nothingWaits();
    }

    @Test
    void everyKindIsListedWithWhatTheAdminNeedsToKnow() throws Exception {
        bill(BillStatus.OVERDUE, true);
        alerts.raise(car.getVehicleId(), AnomalyType.SUSPICIOUS_DISTANCE, AnomalySeverity.MEDIUM, "Jumped 30.0 km.");
        postJson("/api/profile-requests", "{\"userId\": \"" + asha.getUserId() + "\", \"requestedPhone\": \"9876501201\"}");
        postJson("/api/vehicle-requests", """
                {"userId": "%d", "requestType": "ADD", "requestedVehicleNumber": "TN45 CX 2210", "requestedVehicleType": "TRUCK"}
                """.formatted(asha.getUserId()));
        recharges.save(new WalletRechargeRequest(asha, new BigDecimal("500"), "UPI-1"));

        waiting().andExpect(jsonPath("$[*].kind", contains("RECHARGE", "VEHICLE", "PROFILE", "ALERT", "PAYMENT")))
                .andExpect(jsonPath("$[*].userName", contains("Asha", "Asha", "Asha", "Asha", "Asha")))
                .andExpect(jsonPath("$[0].details.amount").value(500.0))
                .andExpect(jsonPath("$[0].details.balance").value(100.0))
                .andExpect(jsonPath("$[0].details.upiReference").value("UPI-1"))
                .andExpect(jsonPath("$[1].details.type").value("ADD"))
                .andExpect(jsonPath("$[1].details.newNumber").value("TN45CX2210"))
                .andExpect(jsonPath("$[1].details.vehicles").value(1))
                .andExpect(jsonPath("$[2].details.requestedPhone").value("9876501201"))
                .andExpect(jsonPath("$[3].details.vehicleNumber").value("TN45AB1234"))
                .andExpect(jsonPath("$[3].details.description").value("Jumped 30.0 km."))
                .andExpect(jsonPath("$[4].details.amount").value(1204.0))
                .andExpect(jsonPath("$[4].details.overdue").value(true))
                .andExpect(jsonPath("$[4].details.balance").value(100.0));
    }

    @Test
    void saleShowsTheBuyerAndWhatTheSellerStillOwes() throws Exception {
        trip(highway());
        postJson("/api/vehicle-requests", """
                {"userId": "%d", "requestType": "SELL", "vehicleId": "%d", "newOwnerEmail": "%s"}
                """.formatted(asha.getUserId(), car.getVehicleId(), ben.getEmail())).andExpect(status().isOk());

        waiting().andExpect(jsonPath("$[0].details.vehicleNumber").value("TN45AB1234"))
                .andExpect(jsonPath("$[0].details.newOwner").value("Ben"))
                .andExpect(jsonPath("$[0].details.notBilled").value(100.0));
    }

    @Test
    void decidedRequestsLeaveTheList() throws Exception {
        postJson("/api/vehicle-requests", "{\"userId\": \"%d\", \"requestType\": \"SCRAP\", \"vehicleId\": \"%d\"}"
                .formatted(asha.getUserId(), car.getVehicleId()));
        postJson("/api/profile-requests", "{\"userId\": \"" + asha.getUserId() + "\", \"requestedName\": \"Asha K\"}");
        Long recharge = recharges.save(new WalletRechargeRequest(asha, new BigDecimal("500"), "UPI-1")).getRequestId();
        alerts.raise(car.getVehicleId(), AnomalyType.SUDDEN_DISCONNECTION, AnomalySeverity.MEDIUM, "No data.");

        mvc.perform(put("/api/vehicle-requests/{id}/approve", vehicleRequests.findAll().get(0).getId()));
        mvc.perform(put("/api/profile-requests/{id}/reject", profileRequests.findAll().get(0).getId()));
        mvc.perform(post("/api/admin/wallets/recharge-requests/{id}/approve", recharge));
        mvc.perform(post("/api/admin/alerts/{id}/review", anomalies.findAll().get(0).getId()));
        nothingWaits();
    }

    @Test
    void decidingTwiceSaysWhy() throws Exception {
        postJson("/api/vehicle-requests", "{\"userId\": \"%d\", \"requestType\": \"SCRAP\", \"vehicleId\": \"%d\"}"
                .formatted(asha.getUserId(), car.getVehicleId()));
        Long id = vehicleRequests.findAll().get(0).getId();
        mvc.perform(put("/api/vehicle-requests/{id}/approve", id)).andExpect(status().isOk());
        mvc.perform(put("/api/vehicle-requests/{id}/approve", id)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("This request was already approved."));
    }

    @Test
    void requestOfADeletedUserOrVehicleDoesNotBreakTheList() throws Exception {
        postJson("/api/profile-requests", "{\"userId\": \"" + ben.getUserId() + "\", \"requestedName\": \"Ben T\"}");
        users.delete(ben);
        alerts.raise(999_999L, AnomalyType.SUDDEN_DISCONNECTION, AnomalySeverity.MEDIUM, "No data.");

        waiting().andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].userName").doesNotExist())
                .andExpect(jsonPath("$[1].details.vehicleNumber").doesNotExist());
        mvc.perform(put("/api/profile-requests/{id}/approve", profileRequests.findAll().get(0).getId()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("This user has no account any more."));
    }

    @Test
    void onlyPaymentsThatFailedAreListed() throws Exception {
        Bill bill = bill(BillStatus.PENDING, false); // its automatic payment is still to come
        nothingWaits();

        bill.setAutoDeductAttempted(true);
        bills.save(bill);
        waiting().andExpect(jsonPath("$[0].kind").value("PAYMENT")).andExpect(jsonPath("$[0].details.overdue").value(false));

        bill.setStatus(BillStatus.PAID);
        bills.save(bill);
        nothingWaits();

        // A duplicate without trips cannot be paid, so nobody is reminded of it
        bill.setStatus(BillStatus.OVERDUE);
        bills.save(bill);
        usage.deleteAll();
        nothingWaits();
        remind(bill).andExpect(status().isBadRequest());
    }

    @Test
    void reminderTellsTheUserOnceAndComesBackAfterAWeek() throws Exception {
        Bill bill = bill(BillStatus.OVERDUE, true);
        remind(bill).andExpect(status().isOk());
        assertThat(told(asha)).containsExactly("Your bill of ₹1204.00 for November 2026 was due on 16 December 2026. "
                + "Your wallet holds ₹100.00, so add ₹1104.00 first.");
        nothingWaits();

        remind(bill).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("A reminder was already sent in the last 24 hours."));
        assertThat(told(asha)).hasSize(1);

        Bill later = bills.findById(bill.getBillId()).orElseThrow();
        later.setRemindedAt(LocalDateTime.now().minusDays(8));
        bills.save(later);
        waiting().andExpect(jsonPath("$[0].id").value(bill.getBillId()));
    }

    @Test
    void reminderKnowsWhenTheWalletHoldsEnough() throws Exception {
        Bill bill = bill(BillStatus.OVERDUE, true);
        postJson("/api/admin/wallets/user/" + asha.getUserId() + "/topup", "{\"amount\": 2000}");
        remind(bill).andExpect(status().isOk());
        assertThat(told(asha).get(0)).endsWith("Your wallet holds enough money to pay it.");
    }

    @Test
    void paidOrUnknownBillsGetNoReminder() throws Exception {
        remind(bill(BillStatus.PAID, true)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Bill is already paid."));
        mvc.perform(post("/api/admin/bills/999999/remind")).andExpect(status().isNotFound());
        assertThat(told(asha)).isEmpty();
    }
}
