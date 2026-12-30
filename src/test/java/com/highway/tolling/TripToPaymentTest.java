package com.highway.tolling;

import com.highway.tolling.model.*;
import com.highway.tolling.scheduler.MonthlyBillingScheduler;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.LocalDateTime;
import java.time.YearMonth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.hamcrest.Matchers.closeTo;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The main path: GPS pings become a trip, the trip becomes a bill, the wallet pays it. */
class TripToPaymentTest extends ApiTest {

    private static final double KM_PER_PING = 2.2239; // 0.02 degrees of latitude

    @Autowired private MonthlyBillingScheduler billing;

    /** Three pings on the highway, then one far away. Returns the month the trip started in. */
    private YearMonth drive(Vehicle vehicle) throws Exception {
        LocalDateTime start = LocalDateTime.now().minusMinutes(30);
        ping(vehicle, 10.50, 78.0, start).andExpect(status().isCreated());
        ping(vehicle, 10.52, 78.0, start.plusMinutes(2)).andExpect(status().isCreated());
        ping(vehicle, 10.54, 78.0, start.plusMinutes(4)).andExpect(status().isCreated());
        ping(vehicle, 10.54, 79.0, start.plusMinutes(20)).andExpect(status().isCreated());
        return YearMonth.from(start);
    }

    @Test
    void pingsOnAHighwayBecomeOneClosedTrip() throws Exception {
        highway();
        drive(car("TEST-1", user("Asha")));

        assertThat(usage.findAll()).singleElement().satisfies(trip -> {
            assertThat(trip.getDistanceTraveled()).isCloseTo(2 * KM_PER_PING, within(0.01));
            assertThat(trip.getExitTimestamp()).isNotNull();
        });
    }

    @Test
    void pingForUnknownVehicleIsRejected() throws Exception {
        Vehicle unknown = new Vehicle();
        unknown.setVehicleId(999999L);
        ping(unknown, 10.5, 78.0, LocalDateTime.now().minusMinutes(1))
                .andExpect(status().isBadRequest());
        assertThat(locations.count()).isZero();
    }

    @Test
    void tripIsBilledAtTheCarRateAndPaidFromTheWallet() throws Exception {
        highway();
        User asha = user("Asha");
        wallet(asha, 100);
        YearMonth month = drive(car("TEST-1", asha));

        Bill bill = billing.generateBillForUser(asha.getUserId(), month).orElseThrow();
        double expected = 2 * KM_PER_PING * 2.0;
        assertThat(bill.getTotalAmount().doubleValue()).isCloseTo(expected, within(0.02));

        mvc.perform(post("/api/bills/{id}/pay", bill.getBillId())).andExpect(status().isOk());

        assertThat(bills.findById(bill.getBillId()).orElseThrow().getStatus()).isEqualTo(BillStatus.PAID);
        assertThat(wallets.findByUser_UserId(asha.getUserId()).orElseThrow().getBalance().doubleValue())
                .isCloseTo(100 - expected, within(0.02));

        mvc.perform(post("/api/bills/{id}/pay", bill.getBillId())).andExpect(status().isBadRequest());
    }

    @Test
    void billIsNotPaidWhenTheBalanceIsTooLow() throws Exception {
        highway();
        User asha = user("Asha");
        wallet(asha, 1);
        Bill bill = billing.generateBillForUser(asha.getUserId(), drive(car("TEST-1", asha))).orElseThrow();

        mvc.perform(post("/api/bills/{id}/pay", bill.getBillId())).andExpect(status().isBadRequest());

        assertThat(bills.findById(bill.getBillId()).orElseThrow().getStatus()).isEqualTo(BillStatus.PENDING);
        assertThat(wallets.findByUser_UserId(asha.getUserId()).orElseThrow().getBalance()).isEqualByComparingTo("1");
    }

    @Test
    void sameTripIsNotBilledTwice() throws Exception {
        highway();
        User asha = user("Asha");
        Vehicle car = car("TEST-1", asha);
        YearMonth month = drive(car);

        billing.generateBillForUser(asha.getUserId(), month);
        billing.generateBillsForVehicle(car.getVehicleId(), month);

        assertThat(bills.findAll()).hasSize(1);
    }

    @Test
    void unpaidBillsAreNotCountedAsCollected() throws Exception {
        highway();
        User asha = user("Asha");
        billing.generateBillForUser(asha.getUserId(), drive(car("TEST-1", asha)));

        mvc.perform(get("/api/admin/stats"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalTollCollected").value(0.0))
                .andExpect(jsonPath("$.totalTollOutstanding").value(closeTo(2 * KM_PER_PING * 2.0, 0.02)));
    }
}
