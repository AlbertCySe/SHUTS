package com.highway.tolling;

import com.highway.tolling.model.RechargeStatus;
import com.highway.tolling.model.User;
import com.highway.tolling.model.WalletRechargeRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.math.BigDecimal;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class WalletRechargeTest extends ApiTest {

    private User asha;

    @BeforeEach
    void setUp() {
        asha = user("Asha");
        wallet(asha, 50);
    }

    private double balance() {
        return wallets.findByUser_UserId(asha.getUserId()).orElseThrow().getBalance().doubleValue();
    }

    private WalletRechargeRequest pendingRequest() {
        return recharges.save(new WalletRechargeRequest(asha, new BigDecimal("200"), "UPI-TEST"));
    }

    @Test
    void userCanRequestARecharge() throws Exception {
        postJson("/api/wallets/user/" + asha.getUserId() + "/recharge-request", "{\"amount\": 200}")
                .andExpect(status().isOk());

        assertThat(recharges.findAll()).singleElement()
                .satisfies(r -> assertThat(r.getStatus()).isEqualTo(RechargeStatus.PENDING));
        assertThat(balance()).isEqualTo(50);
    }

    @Test
    void userCanListTheirRecharges() throws Exception {
        pendingRequest();
        mvc.perform(get("/api/wallets/user/{id}/recharge-requests", asha.getUserId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));
    }

    @Test
    void approvalAddsTheMoneyOnce() throws Exception {
        Long id = pendingRequest().getRequestId();
        mvc.perform(post("/api/admin/wallets/recharge-requests/{id}/approve", id)).andExpect(status().isOk())
                .andExpect(jsonPath("$.balance").value(250.0));
        mvc.perform(post("/api/admin/wallets/recharge-requests/{id}/approve", id)).andExpect(status().isBadRequest());
        assertThat(balance()).isEqualTo(250);
        assertToldOnce("₹200.00 is in your wallet now.");
    }

    private void assertToldOnce(String message) {
        assertThat(notifications.findByUserIdOrderByCreatedAtDesc(asha.getUserId())).singleElement()
                .satisfies(note -> assertThat(note.getMessage()).contains(message));
    }

    @Test
    void declineLeavesTheBalanceAlone() throws Exception {
        Long id = pendingRequest().getRequestId();
        postJson("/api/admin/wallets/recharge-requests/" + id + "/decline", "{\"adminNotes\": \"No such payment\"}")
                .andExpect(status().isOk());
        assertThat(balance()).isEqualTo(50);
        assertToldOnce("declined your request to add ₹200.00, so your balance is unchanged. Reason: No such payment");
        mvc.perform(get("/api/wallets/user/{id}/recharge-requests", asha.getUserId()))
                .andExpect(jsonPath("$[0].status").value("REJECTED"))
                .andExpect(jsonPath("$[0].adminNotes").value("No such payment"));
    }

    @Test
    void adminCanTopUpAWallet() throws Exception {
        postJson("/api/admin/wallets/user/" + asha.getUserId() + "/topup", "{\"amount\": 25}")
                .andExpect(status().isOk());
        assertThat(balance()).isEqualTo(75);
    }

    @Test
    void approvalCreatesAWalletWhenTheUserHasNone() throws Exception {
        User ravi = user("Ravi");
        Long id = recharges.save(new WalletRechargeRequest(ravi, new BigDecimal("200"), "UPI-TEST")).getRequestId();
        mvc.perform(post("/api/admin/wallets/recharge-requests/{id}/approve", id)).andExpect(status().isOk());
        assertThat(wallets.findByUser_UserId(ravi.getUserId()).orElseThrow().getBalance()).isEqualByComparingTo("200");
    }

    @Test
    void declinedRequestCannotBeApprovedLater() throws Exception {
        Long id = pendingRequest().getRequestId();
        mvc.perform(post("/api/admin/wallets/recharge-requests/{id}/decline", id)).andExpect(status().isOk());
        mvc.perform(post("/api/admin/wallets/recharge-requests/{id}/approve", id))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Request is already processed."));
        assertThat(balance()).isEqualTo(50);
    }

    @Test
    void approvalsAtTheSameMomentAddTheMoneyOnce() throws Exception {
        Long id = pendingRequest().getRequestId();
        int callers = 4;
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(callers);
        try {
            var results = new java.util.ArrayList<Future<Integer>>();
            for (int i = 0; i < callers; i++) {
                results.add(pool.submit(() -> {
                    start.await();
                    return mvc.perform(post("/api/admin/wallets/recharge-requests/{id}/approve", id))
                            .andReturn().getResponse().getStatus();
                }));
            }
            start.countDown();
            var statuses = new java.util.ArrayList<Integer>();
            for (Future<Integer> result : results) statuses.add(result.get());
            assertThat(statuses).containsExactlyInAnyOrder(200, 400, 400, 400);
        } finally {
            pool.shutdownNow();
        }
        assertThat(balance()).isEqualTo(250);
    }

    @ParameterizedTest
    @ValueSource(strings = { "{}", "{\"amount\": null}", "{\"amount\": \"abc\"}", "{\"amount\": \"NaN\"}",
            "{\"amount\": 0}", "{\"amount\": -200}", "{\"amount\": 10.555}", "{\"amount\": 100000.01}" })
    void badAmountsAreRefused(String body) throws Exception {
        postJson("/api/wallets/user/" + asha.getUserId() + "/recharge-request", body)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").isNotEmpty());
        postJson("/api/admin/wallets/user/" + asha.getUserId() + "/topup", body)
                .andExpect(status().isBadRequest());
        assertThat(recharges.count()).isZero();
        assertThat(balance()).isEqualTo(50);
    }

    @Test
    void amountSentAsTextIsAccepted() throws Exception {
        postJson("/api/admin/wallets/user/" + asha.getUserId() + "/topup", "{\"amount\": \"25.50\"}")
                .andExpect(status().isOk());
        assertThat(balance()).isEqualTo(75.5);
    }

    @Test
    void unknownUserOrRequestIsNotFound() throws Exception {
        postJson("/api/wallets/user/999999/recharge-request", "{\"amount\": 200}").andExpect(status().isNotFound());
        postJson("/api/admin/wallets/user/999999/topup", "{\"amount\": 200}").andExpect(status().isNotFound());
        mvc.perform(post("/api/admin/wallets/recharge-requests/999999/approve")).andExpect(status().isNotFound());
    }
}
