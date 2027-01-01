package com.highway.tolling;

import com.highway.tolling.model.Bill;
import com.highway.tolling.model.BillStatus;
import com.highway.tolling.model.Highway;
import com.highway.tolling.model.HighwayUsage;
import com.highway.tolling.model.User;
import com.highway.tolling.model.UserNotification;
import com.highway.tolling.model.Vehicle;
import com.highway.tolling.scheduler.BillDeductionScheduler;
import com.highway.tolling.service.BillService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.ResultActions;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.nullValue;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The admin's Billing page: bills by month and by user, the preview, creating, collecting and cancelling. */
class AdminBillTest extends ApiTest {

    private static final YearMonth MONTH = YearMonth.now().minusMonths(1);

    @Autowired private BillService billService;
    @Autowired private BillDeductionScheduler deduction;

    private Highway highway;
    private User asha;
    private User ben;
    private Vehicle car;
    private Vehicle second;
    private Vehicle bensCar;

    @BeforeEach
    void setUp() {
        highway = highway();
        ben = user("Ben");
        asha = user("Asha");
        car = car("TEST-1", asha);
        second = car("TEST-2", asha);
        bensCar = car("TEST-3", ben);
    }

    /** At ₹2 per kilometre */
    private HighwayUsage trip(Vehicle vehicle, Highway on, YearMonth month, double km) {
        HighwayUsage trip = new HighwayUsage(vehicle, on, month.atDay(5).atTime(9, 0), 10.0, 78.0);
        trip.setDistanceTraveled(km);
        trip.setExitTimestamp(trip.getEntryTimestamp().plusMinutes(30));
        return usage.save(trip);
    }

    private Bill bill(User user) {
        return billService.billUser(user.getUserId(), MONTH).orElseThrow();
    }

    private Bill duplicate(User user) {
        return bills.save(new Bill(user.getUserId(), 10.0, new BigDecimal("20.00"), MONTH.toString(), LocalDate.now().plusDays(5)));
    }

    private ResultActions month(YearMonth month) throws Exception {
        return mvc.perform(get("/api/admin/bills").param("month", month.toString())).andExpect(status().isOk());
    }

    private ResultActions unbilled(YearMonth month) throws Exception {
        return mvc.perform(get("/api/admin/bills/unbilled").param("month", month.toString())).andExpect(status().isOk());
    }

    private ResultActions create(Object month, boolean perVehicle) throws Exception {
        return postJson("/api/admin/bills", "{\"month\": \"%s\", \"perVehicle\": %s}".formatted(month, perVehicle));
    }

    private ResultActions act(Bill bill, String what) throws Exception {
        return mvc.perform(post("/api/admin/bills/{id}/{what}", bill.getBillId(), what));
    }

    private BigDecimal balance(User user) {
        return wallets.findByUser_UserId(user.getUserId()).orElseThrow().getBalance();
    }

    // ---- The list ----

    @Test
    void monthShowsWhatAnAdminNeedsToKnowByName() throws Exception {
        Highway other = highways.save(new Highway("NH Other", 12.0, 78.0, 13.0, 78.0, 3.0, 1.0, 4.0));
        wallet(asha, 500);
        trip(car, highway, MONTH, 10);
        trip(second, highway, MONTH, 5);
        trip(car, other, MONTH, 20);
        trip(bensCar, highway, MONTH, 1);
        bill(ben);
        Bill bill = bill(asha);

        month(MONTH).andExpect(jsonPath("$.month").value(MONTH.toString()))
                .andExpect(jsonPath("$.bills[*].userName", contains("Asha", "Ben")))
                .andExpect(jsonPath("$.bills[0].billId").value(bill.getBillId()))
                .andExpect(jsonPath("$.bills[0].amount").value(90.0))
                .andExpect(jsonPath("$.bills[0].balance").value(500.0))
                .andExpect(jsonPath("$.bills[0].status").value("PENDING"))
                .andExpect(jsonPath("$.bills[0].duplicate").value(false))
                .andExpect(jsonPath("$.bills[0].vehicleNumber").value(nullValue()))
                .andExpect(jsonPath("$.bills[0].highways[*].highwayName", contains("NH Other", "NH Test")))
                .andExpect(jsonPath("$.bills[0].highways[*].km", contains(20.0, 15.0)))
                .andExpect(jsonPath("$.bills[0].highways[*].amount", contains(60.0, 30.0)))
                .andExpect(jsonPath("$.bills[1].balance").value(0)); // no wallet yet
    }

    @Test
    void withoutAMonthItIsTheLastOne() throws Exception {
        mvc.perform(get("/api/admin/bills")).andExpect(status().isOk())
                .andExpect(jsonPath("$.month").value(MONTH.toString()))
                .andExpect(jsonPath("$.months", contains(MONTH.toString())))
                .andExpect(jsonPath("$.bills.length()").value(0));
        mvc.perform(get("/api/admin/bills").param("month", "2026-13")).andExpect(status().isBadRequest());
    }

    @Test
    void monthsAreThoseWithBillsOrSomethingToBill() throws Exception {
        trip(car, highway, MONTH.minusMonths(5), 10); // never billed
        trip(car, highway, YearMonth.now(), 10); // not over yet
        trip(bensCar, highway, MONTH.minusMonths(2), 10);
        billService.billUser(ben.getUserId(), MONTH.minusMonths(2));
        month(MONTH).andExpect(jsonPath("$.months",
                contains(MONTH.toString(), MONTH.minusMonths(2).toString(), MONTH.minusMonths(5).toString())));
    }

    @Test
    void userSeesAllTheirBillsNewestFirst() throws Exception {
        trip(car, highway, MONTH.minusMonths(3), 1);
        billService.billUser(asha.getUserId(), MONTH.minusMonths(3));
        trip(car, highway, MONTH, 10);
        billService.billVehicle(car.getVehicleId(), MONTH);
        Bill cancelled = duplicate(asha);
        act(cancelled, "void").andExpect(status().isOk());
        trip(bensCar, highway, MONTH, 10);
        bill(ben);

        mvc.perform(get("/api/admin/users/{id}/bills", asha.getUserId())).andExpect(status().isOk())
                .andExpect(jsonPath("$.userName").value("Asha"))
                .andExpect(jsonPath("$.bills[*].month", contains(MONTH.toString(), MONTH.toString(), MONTH.minusMonths(3).toString())))
                .andExpect(jsonPath("$.bills[*].status", contains("VOID", "PENDING", "PENDING")))
                .andExpect(jsonPath("$.bills[1].vehicleNumber").value("TEST-1"));
        month(MONTH).andExpect(jsonPath("$.bills[*].userName", contains("Asha", "Ben"))); // without the cancelled one
        mvc.perform(get("/api/admin/users/999999/bills")).andExpect(status().isNotFound());
    }

    @Test
    void billOfADeletedUserDoesNotBreakTheList() throws Exception {
        trip(bensCar, highway, MONTH, 10);
        bill(ben);
        trip(bensCar, highway, MONTH, 1);
        vehicles.delete(bensCar);
        users.delete(ben);
        month(MONTH).andExpect(jsonPath("$.bills[0].userName").value(nullValue()));
        unbilled(MONTH).andExpect(jsonPath("$[0].userName").value(nullValue()))
                .andExpect(jsonPath("$[0].vehicles[0].number").value(nullValue()));
    }

    /** What the page promises must be what the scheduler does. */
    @Test
    void onlyBillsTheWalletCoversTogetherAreAnnouncedAsPaidByItself() throws Exception {
        wallet(asha, 100);
        trip(car, highway, MONTH, 35);
        trip(second, highway, MONTH, 30);
        Bill first = billService.billVehicle(car.getVehicleId(), MONTH).get(0); // 70
        Bill next = billService.billVehicle(second.getVehicleId(), MONTH).get(0); // 60
        month(MONTH).andExpect(jsonPath("$.bills[*].billId", contains(first.getBillId().intValue(), next.getBillId().intValue())))
                .andExpect(jsonPath("$.bills[0].paysAt", startsWith(LocalDate.now().plusDays(1).toString())))
                .andExpect(jsonPath("$.bills[1].paysAt").value(nullValue()))
                .andExpect(jsonPath("$.bills[1].tried").value(false));

        for (Bill bill : bills.findAll()) {
            bill.setCreatedAt(LocalDateTime.now().minusHours(25));
            bills.save(bill);
        }
        deduction.processDelayedAutoDeductions();
        month(MONTH).andExpect(jsonPath("$.bills[*].status", contains("PAID", "PENDING")))
                .andExpect(jsonPath("$.bills[0].paidAt", startsWith(LocalDate.now().toString())))
                .andExpect(jsonPath("$.bills[1].paysAt").value(nullValue()))
                .andExpect(jsonPath("$.bills[1].tried").value(true));
    }

    // ---- Creating ----

    @Test
    void previewIsWhatIsBilledThen() throws Exception {
        trip(car, highway, MONTH, 10);
        trip(second, highway, MONTH, 20);
        trip(bensCar, highway, MONTH, 1);
        trip(bensCar, highway, YearMonth.now(), 500);
        unbilled(MONTH).andExpect(jsonPath("$[*].userName", contains("Asha", "Ben")))
                .andExpect(jsonPath("$[*].amount", contains(60.0, 2.0)))
                .andExpect(jsonPath("$[0].vehicles[*].number", contains("TEST-1", "TEST-2")))
                .andExpect(jsonPath("$[0].vehicles[*].amount", contains(20.0, 40.0)));

        create(MONTH, false).andExpect(status().isOk()).andExpect(jsonPath("$.created").value(2))
                .andExpect(jsonPath("$.amount").value(62.0)).andExpect(jsonPath("$.failed").value(0));
        unbilled(MONTH).andExpect(jsonPath("$.length()").value(0));
        create(MONTH, true).andExpect(jsonPath("$.created").value(0));
        assertThat(bills.count()).isEqualTo(2);
    }

    @Test
    void oneBillForEachVehicle() throws Exception {
        trip(car, highway, MONTH, 10);
        trip(second, highway, MONTH, 20);
        create(MONTH, true).andExpect(jsonPath("$.created").value(2)).andExpect(jsonPath("$.amount").value(60.0));
        month(MONTH).andExpect(jsonPath("$.bills[*].vehicleNumber", contains("TEST-1", "TEST-2")));
    }

    @Test
    void forgottenMonthCanStillBeBilled() throws Exception {
        trip(car, highway, MONTH.minusMonths(4), 10);
        create(MONTH.minusMonths(4), false).andExpect(jsonPath("$.created").value(1));
        month(MONTH.minusMonths(4)).andExpect(jsonPath("$.bills[0].amount").value(20.0));
    }

    @Test
    void monthThatIsNotOverIsNotBilled() throws Exception {
        trip(car, highway, YearMonth.now(), 10);
        create(YearMonth.now(), false).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("A month can be billed when it is over."));
        create("soon", false).andExpect(status().isBadRequest());
        postJson("/api/admin/bills", "{}").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Choose a month."));
        assertThat(bills.count()).isZero();
    }

    // ---- Collecting and cancelling ----

    @Test
    void collectingTakesTheMoneyOnceAndTellsTheUser() throws Exception {
        wallet(asha, 100);
        trip(car, highway, MONTH, 10);
        Bill bill = bill(asha);
        act(bill, "collect").andExpect(status().isOk());
        act(bill, "collect").andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").value("Bill is already paid."));

        assertThat(balance(asha)).isEqualByComparingTo("80");
        assertThat(notifications.findByUserIdOrderByCreatedAtDesc(asha.getUserId())).extracting(UserNotification::getMessage)
                .singleElement().asString().startsWith("An admin collected your bill of ₹20.00 for ").endsWith("It now holds ₹80.00.");
        month(MONTH).andExpect(jsonPath("$.bills[0].status").value("PAID"))
                .andExpect(jsonPath("$.bills[0].paidAt", startsWith(LocalDate.now().toString())));
    }

    @Test
    void collectingWithoutEnoughMoneyChangesNothing() throws Exception {
        wallet(asha, 19.99);
        trip(car, highway, MONTH, 10);
        Bill bill = bill(asha);
        act(bill, "collect").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Insufficient wallet balance."));
        assertThat(balance(asha)).isEqualByComparingTo("19.99");
        assertThat(notifications.count()).isZero();
        assertThat(bills.findById(bill.getBillId()).orElseThrow().getStatus()).isEqualTo(BillStatus.PENDING);
    }

    @Test
    void duplicateIsNeverCollectedButCanBeCancelled() throws Exception {
        wallet(asha, 100);
        trip(car, highway, MONTH, 10);
        Bill real = bill(asha);
        Bill duplicate = duplicate(asha);
        month(MONTH).andExpect(jsonPath("$.bills[*].duplicate", contains(false, true)))
                .andExpect(jsonPath("$.bills[1].paysAt").value(nullValue()));
        act(duplicate, "collect").andExpect(status().isBadRequest());
        act(duplicate, "void").andExpect(status().isOk());
        act(real, "void").andExpect(status().isBadRequest());
        month(MONTH).andExpect(jsonPath("$.bills[*].billId", contains(real.getBillId().intValue())));
        assertThat(balance(asha)).isEqualByComparingTo("100");
        for (String what : List.of("collect", "void")) {
            mvc.perform(post("/api/admin/bills/999999/" + what)).andExpect(status().isNotFound());
        }
    }
}
