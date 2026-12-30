package com.highway.tolling;

import com.highway.tolling.config.DatabaseUpgrade;
import com.highway.tolling.model.*;
import com.highway.tolling.scheduler.BillDeductionScheduler;
import com.highway.tolling.scheduler.MonthlyBillingScheduler;
import com.highway.tolling.service.HighwayUsageService;
import com.highway.tolling.service.UserService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Nobody pays twice for a trip, and every balance equals the sum of its movements. */
class MoneyTest extends ApiTest {

    private static final YearMonth MONTH = YearMonth.now().minusMonths(1);

    @Autowired private MonthlyBillingScheduler billing;
    @Autowired private BillDeductionScheduler deduction;
    @Autowired private HighwayUsageService usageService;
    @Autowired private UserService userService;
    @Autowired private DatabaseUpgrade upgrade;
    @Autowired private JdbcTemplate jdbc;

    private Highway highway;
    private User asha;
    private Vehicle car;

    @BeforeEach
    void setUp() {
        highway = highway();
        asha = user("Asha");
        car = car("TEST-1", asha);
    }

    /** Whatever a test did, the wallets must still add up. */
    @AfterEach
    void balancesMatchTheirMovements() {
        for (Wallet wallet : wallets.findAll()) {
            List<WalletTransaction> moves = transactions.findTop100ByUserIdOrderByIdDesc(wallet.getUser().getUserId());
            if (moves.isEmpty()) continue;
            // The opening row carries the starting balance
            BigDecimal sum = moves.stream().map(WalletTransaction::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
            assertThat(wallet.getBalance()).isEqualByComparingTo(sum);
        }
    }

    private HighwayUsage trip(Vehicle vehicle, int day, double km) {
        HighwayUsage trip = new HighwayUsage(vehicle, highway, MONTH.atDay(day).atTime(9, 0), 10.0, 78.0);
        trip.setDistanceTraveled(km);
        trip.setExitTimestamp(trip.getEntryTimestamp().plusMinutes(30));
        return usage.save(trip);
    }

    private Bill billFor(User user) {
        return billing.generateBillForUser(user.getUserId(), MONTH).orElseThrow();
    }

    private BigDecimal balance(User user) {
        return wallets.findByUser_UserId(user.getUserId()).orElseThrow().getBalance();
    }

    private BigDecimal totalBilled() {
        return bills.findAll().stream().map(Bill::getTotalAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private BillStatus statusOf(Bill bill) {
        return bills.findById(bill.getBillId()).orElseThrow().getStatus();
    }

    private int pay(Bill bill) throws Exception {
        return mvc.perform(post("/api/bills/{id}/pay", bill.getBillId())).andReturn().getResponse().getStatus();
    }

    private void makeOld(Bill bill) {
        bill.setCreatedAt(LocalDateTime.now().minusHours(25));
        bills.save(bill);
    }

    private static <T> List<T> atOnce(List<Callable<T>> calls) throws Exception {
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(calls.size());
        try {
            List<Future<T>> futures = new ArrayList<>();
            for (Callable<T> call : calls) {
                futures.add(pool.submit(() -> {
                    start.await();
                    return call.call();
                }));
            }
            start.countDown();
            List<T> results = new ArrayList<>();
            for (Future<T> future : futures) results.add(future.get());
            return results;
        } finally {
            pool.shutdownNow();
        }
    }

    // ---- Billing ----

    @Test // MON-2, MON-5
    void everyTripIsBilledOnceInAnyOrder() {
        Vehicle second = car("TEST-2", asha);
        trip(car, 3, 10);
        trip(car, 4, 5);
        trip(second, 5, 20);

        assertThat(billing.generateBillsForVehicle(car.getVehicleId(), MONTH)).hasSize(1);
        assertThat(billFor(asha).getTotalAmount()).isEqualByComparingTo("40"); // only the second car is left
        assertThat(billing.generateBillsForAllVehicles().created()).isZero();
        assertThat(billing.generateBillsForAllUsers()).isEqualTo(new MonthlyBillingScheduler.Result(0, 0));

        assertThat(totalBilled()).isEqualByComparingTo("70");
        assertThat(bills.count()).isEqualTo(2);
    }

    @Test // MON-2
    void billingRunsAtTheSameMomentCreateOneBill() throws Exception {
        trip(car, 3, 10);
        List<Callable<Integer>> runs = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            runs.add(() -> billing.generateBillsForAllUsers().created());
            runs.add(() -> billing.generateBillsForAllVehicles().created());
        }
        assertThat(atOnce(runs).stream().mapToInt(Integer::intValue).sum()).isEqualTo(1);
        assertThat(totalBilled()).isEqualByComparingTo("20");
        assertThat(bills.count()).isEqualTo(1);
    }

    @Test // MON-8
    void laterPriceChangeDoesNotAffectPastTrips() {
        trip(car, 3, 10);
        highway.setRatePerKmForCar(50.0);
        highways.save(highway);
        trip(car, 20, 1);
        assertThat(billFor(asha).getTotalAmount()).isEqualByComparingTo("70"); // 10 km at 2, 1 km at 50
    }

    @Test // MON-9
    void eachOwnerPaysForTheirOwnTrips() {
        User ben = users.save(new User("Ben", "ben@example.test", "9000000002"));
        trip(car, 3, 10);
        car.setUser(ben);
        vehicles.save(car);
        trip(car, 20, 100);

        List<Bill> created = billing.generateBillsForVehicle(car.getVehicleId(), MONTH);
        assertThat(created).hasSize(2);
        for (Bill bill : created) {
            assertThat(bill.getTotalAmount())
                    .isEqualByComparingTo(bill.getUserId().equals(asha.getUserId()) ? "20" : "200");
        }
    }

    private LocationTracking at(LocalDateTime time) {
        return new LocationTracking(car.getVehicleId(), 10.5, 78.0, time);
    }

    @Test // MON-10
    void tripAcrossMonthEndIsSplit() {
        LocalDateTime firstOfThisMonth = MONTH.plusMonths(1).atDay(1).atStartOfDay();
        HighwayUsage open = new HighwayUsage(car, highway, firstOfThisMonth.minusMinutes(10), 10.0, 78.0);
        open.setDistanceTraveled(10.0);
        open = usage.save(open);

        usageService.addDistanceToSession(open, highway, at(firstOfThisMonth.minusSeconds(1)), firstOfThisMonth.plusSeconds(1), 3);

        assertThat(billFor(asha).getTotalAmount()).isEqualByComparingTo("20");
        assertThat(usage.findById(open.getId()).orElseThrow().getExitTimestamp()).isEqualTo(firstOfThisMonth.minusSeconds(1));
        assertThat(usage.findActiveSessionByVehicleId(car.getVehicleId()).orElseThrow().getDistanceTraveled()).isEqualTo(3);
    }

    @Test // MON-10
    void distanceAfterBillingStartsANewTripThatIsBilledToo() {
        HighwayUsage open = new HighwayUsage(car, highway, MONTH.atEndOfMonth().atTime(23, 0), 10.0, 78.0);
        open.setDistanceTraveled(10.0);
        open = usage.save(open);
        billFor(asha);

        LocalDateTime late = MONTH.atEndOfMonth().atTime(23, 30);
        usageService.addDistanceToSession(open, highway, at(late.minusMinutes(1)), late, 4);

        assertThat(billFor(asha).getTotalAmount()).isEqualByComparingTo("8");
        assertThat(totalBilled()).isEqualByComparingTo("28");
    }

    @Test // MON-6
    void amountsAreRoundedOnceToWholePaise() {
        for (int day = 1; day <= 10; day++) trip(car, day, 0.1012); // 0.2024 each, 2.024 together
        assertThat(billFor(asha).getTotalAmount()).isEqualTo(new BigDecimal("2.02"));
    }

    // ---- Paying ----

    @Test // MON-3
    void billsPaidAtTheSameMomentAreAllDeducted() throws Exception {
        wallet(asha, 1000);
        List<Callable<Integer>> payments = new ArrayList<>();
        for (int i = 1; i <= 4; i++) {
            Vehicle vehicle = car("PAR-" + i, asha);
            trip(vehicle, i, 10 * i);
            Bill bill = billing.generateBillsForVehicle(vehicle.getVehicleId(), MONTH).get(0);
            payments.add(() -> pay(bill));
        }
        assertThat(atOnce(payments)).containsOnly(200);
        assertThat(balance(asha)).isEqualByComparingTo("800"); // 20 + 40 + 60 + 80
    }

    @Test // MON-3
    void oneBillPaidManyTimesAtOnceIsDeductedOnce() throws Exception {
        wallet(asha, 1000);
        trip(car, 3, 10);
        Bill bill = billFor(asha);
        assertThat(atOnce(java.util.Collections.nCopies(4, (Callable<Integer>) () -> pay(bill))))
                .containsExactlyInAnyOrder(200, 400, 400, 400);
        assertThat(balance(asha)).isEqualByComparingTo("980");
    }

    @Test // MON-3
    void paymentAndTopUpAtTheSameMomentBothCount() throws Exception {
        wallet(asha, 100);
        trip(car, 3, 10);
        Bill bill = billFor(asha);
        assertThat(atOnce(List.of(() -> pay(bill), () -> postJson("/api/admin/wallets/user/" + asha.getUserId() + "/topup",
                "{\"amount\": 7.25}").andReturn().getResponse().getStatus()))).containsOnly(200);
        assertThat(balance(asha)).isEqualByComparingTo("87.25");
    }

    @Test // MON-7
    void walletHistoryExplainsTheBalance() throws Exception {
        wallet(asha, 5187.096);
        trip(car, 3, 10);
        pay(billFor(asha));
        mvc.perform(get("/api/wallets/user/{id}/transactions", asha.getUserId())).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].type").value("BILL")).andExpect(jsonPath("$[0].amount").value(-20.0))
                .andExpect(jsonPath("$[0].balanceAfter").value(5167.10))
                .andExpect(jsonPath("$[1].type").value("OPENING")).andExpect(jsonPath("$[1].amount").value(5187.10));
    }

    @Test // MON-12
    void freeTripCanBeSettled() throws Exception {
        highway.setRatePerKmForCar(0.0);
        highways.save(highway);
        trip(car, 3, 10);
        Bill bill = billFor(asha);
        assertThat(pay(bill)).isEqualTo(200);
        assertThat(statusOf(bill)).isEqualTo(BillStatus.PAID);
    }

    @Test
    void automaticPaymentWaitsADayAndTriesOnce() {
        wallet(asha, 100);
        trip(car, 3, 10);
        Bill bill = billFor(asha);
        deduction.processDelayedAutoDeductions();
        assertThat(statusOf(bill)).isEqualTo(BillStatus.PENDING);
        makeOld(bill);
        deduction.processDelayedAutoDeductions();
        deduction.processDelayedAutoDeductions();
        assertThat(statusOf(bill)).isEqualTo(BillStatus.PAID);
        assertThat(balance(asha)).isEqualByComparingTo("80");
    }

    @Test
    void automaticPaymentWithTooLittleMoneyNotifiesOnce() {
        wallet(asha, 5);
        trip(car, 3, 10);
        Bill bill = billFor(asha);
        makeOld(bill);
        deduction.processDelayedAutoDeductions();
        deduction.processDelayedAutoDeductions();
        assertThat(statusOf(bill)).isEqualTo(BillStatus.PENDING);
        assertThat(notifications.count()).isEqualTo(1);
        assertThat(balance(asha)).isEqualByComparingTo("5");
    }

    @Test // MON-12
    void lateBillBecomesOverdueAndCanStillBePaid() throws Exception {
        wallet(asha, 100);
        trip(car, 3, 10);
        Bill bill = billFor(asha);
        bill.setDueDate(LocalDate.now().minusDays(1));
        bills.save(bill);
        deduction.processDelayedAutoDeductions();
        assertThat(statusOf(bill)).isEqualTo(BillStatus.OVERDUE);
        assertThat(pay(bill)).isEqualTo(200);
    }

    // ---- Existing data ----

    /** A row as the old version wrote it: no owner, rate or bill. */
    private void oldTrip(Vehicle vehicle, int day, double km) {
        Long id = trip(vehicle, day, km).getId();
        jdbc.update("UPDATE highway_usage SET user_id = NULL, rate_per_km = NULL WHERE id = ?", id);
    }

    private Bill oldBill(Vehicle vehicle, String amount, BillStatus status) {
        Bill bill = new Bill(asha.getUserId(), vehicle == null ? null : vehicle.getVehicleId(), 1.0,
                new BigDecimal(amount), MONTH.toString(), LocalDate.now().plusDays(5));
        bill.setStatus(status);
        return bills.save(bill);
    }

    @Test // MON-2
    void oldDuplicatesAreNeverChargedAndCanBeCancelled() throws Exception {
        wallet(asha, 1000);
        oldTrip(car, 3, 10);
        Bill real = oldBill(null, "20.00", BillStatus.PENDING);
        Bill duplicate = oldBill(car, "20.00", BillStatus.PENDING);
        makeOld(real);
        makeOld(duplicate);

        upgrade.run(null);
        upgrade.run(null);
        assertThat(billing.generateBillsForAllUsers().created()).isZero();
        mvc.perform(get("/api/admin/bills/duplicates")).andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].billId").value(duplicate.getBillId()));

        deduction.processDelayedAutoDeductions();
        assertThat(statusOf(real)).isEqualTo(BillStatus.PAID);
        assertThat(pay(duplicate)).isEqualTo(400);
        assertThat(balance(asha)).isEqualByComparingTo("980");

        mvc.perform(post("/api/admin/bills/{id}/void", duplicate.getBillId())).andExpect(status().isOk());
        assertThat(statusOf(duplicate)).isEqualTo(BillStatus.VOID);
        mvc.perform(post("/api/admin/bills/{id}/void", real.getBillId())).andExpect(status().isBadRequest());
        mvc.perform(get("/api/admin/stats")).andExpect(jsonPath("$.totalTollOutstanding").value(0.0));
    }

    @Test
    void oldPaidBillIsTheOneThatCounts() throws Exception {
        oldTrip(car, 3, 10);
        Bill consolidated = oldBill(null, "20.00", BillStatus.PENDING);
        oldBill(car, "20.00", BillStatus.PAID);
        upgrade.run(null);
        mvc.perform(get("/api/admin/bills/duplicates")).andExpect(jsonPath("$[0].billId").value(consolidated.getBillId()));
    }

    @Test
    void oldTripsWithoutABillAreStillBilled() {
        oldTrip(car, 3, 10);
        upgrade.run(null);
        assertThat(billFor(asha).getTotalAmount()).isEqualByComparingTo("20");
    }

    // ---- Accounts ----

    @Test // MON-12
    void newUsersGetAWallet() {
        User ravi = userService.createUser("Ravi", "ravi@example.test", "9000000003", null);
        assertThat(balance(ravi)).isEqualByComparingTo("0");
        userService.deleteUser(ravi.getUserId()); // nothing recorded yet, so this is still allowed
        assertThat(users.existsById(ravi.getUserId())).isFalse();
    }

    @Test // MON-8
    void highwaysAndUsersWithTripsCannotBeDeleted() throws Exception {
        trip(car, 3, 10);
        mvc.perform(delete("/api/highways/{id}", highway.getHighwayId())).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").isNotEmpty());
        mvc.perform(delete("/api/users/{id}", asha.getUserId())).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").isNotEmpty());
        assertThat(highways.count()).isEqualTo(1);
        assertThat(users.count()).isEqualTo(1);
    }
}
