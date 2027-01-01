package com.highway.tolling.scheduler;

import com.highway.tolling.model.Bill;
import com.highway.tolling.service.BillService;
import com.highway.tolling.service.EmailService;
import com.highway.tolling.service.UserService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;

/**
 * Monthly Billing Scheduler
 * Runs billing for the previous month and emails each bill once it is saved.
 */
@Component
public class MonthlyBillingScheduler {

    private static final Logger logger = LoggerFactory.getLogger(MonthlyBillingScheduler.class);

    private final BillService billService;
    private final UserService userService;
    private final EmailService emailService;

    public MonthlyBillingScheduler(BillService billService, UserService userService, EmailService emailService) {
        this.billService = billService;
        this.userService = userService;
        this.emailService = emailService;
    }

    /** Bills created, what they add up to, and users or vehicles that could not be billed because of an error. */
    public record Result(int created, BigDecimal amount, int failed) {
    }

    /** 00:30 on the 1st, so that the last GPS data of the month has arrived. */
    @Scheduled(cron = "0 30 0 1 * ?")
    public void generateMonthlyBills() {
        Result result = generateBillsForAllUsers(YearMonth.now().minusMonths(1));
        logger.info("Monthly billing: {} bills created, {} failed.", result.created(), result.failed());
    }

    public Result generateBillsForAllUsers(YearMonth month) {
        return run(billService.usersToBill(month), userId -> generateBillForUser(userId, month).stream().toList());
    }

    public Result generateBillsForAllVehicles(YearMonth month) {
        return run(billService.vehiclesToBill(month), vehicleId -> generateBillsForVehicle(vehicleId, month));
    }

    private Result run(List<Long> ids, Function<Long, List<Bill>> bill) {
        List<Bill> created = new ArrayList<>();
        int failed = 0;
        for (Long id : ids) {
            try {
                created.addAll(bill.apply(id));
            } catch (Exception e) { // one failure must not stop the others
                failed++;
                logger.error("Billing failed for {}: {}", id, e.getMessage(), e);
            }
        }
        return new Result(created.size(), created.stream().map(Bill::getTotalAmount).reduce(BigDecimal.ZERO, BigDecimal::add), failed);
    }

    public Optional<Bill> generateBillForUser(Long userId, YearMonth month) {
        Optional<Bill> bill = billService.billUser(userId, month);
        bill.ifPresent(this::email);
        return bill;
    }

    public List<Bill> generateBillsForVehicle(Long vehicleId, YearMonth month) {
        List<Bill> bills = billService.billVehicle(vehicleId, month);
        bills.forEach(this::email);
        return bills;
    }

    /** The bill is already saved, so a mail problem must not look like a billing problem. */
    private void email(Bill bill) {
        try {
            userService.getUserById(bill.getUserId()).ifPresent(user -> emailService.sendBillEmail(user, bill));
        } catch (Exception e) {
            logger.error("Bill {} was created but not emailed: {}", bill.getBillId(), e.getMessage());
        }
    }
}
