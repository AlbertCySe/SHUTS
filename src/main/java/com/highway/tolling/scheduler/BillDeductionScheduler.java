package com.highway.tolling.scheduler;

import com.highway.tolling.service.BillService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.List;

/** Every hour: tries once to pay bills older than 24 hours, then marks late ones as overdue. */
@Component
public class BillDeductionScheduler {

    private static final Logger logger = LoggerFactory.getLogger(BillDeductionScheduler.class);

    private final BillService billService;

    public BillDeductionScheduler(BillService billService) {
        this.billService = billService;
    }

    // Waits a minute after a start, so that DatabaseUpgrade has finished
    @Scheduled(initialDelay = 60_000, fixedRate = 3_600_000)
    public void processDelayedAutoDeductions() {
        List<Long> billIds = billService.billsToDeduct();
        for (Long billId : billIds) {
            try {
                billService.autoDeduct(billId);
            } catch (Exception e) {
                logger.error("Auto-deduction failed for bill {}: {}", billId, e.getMessage(), e);
            }
        }
        int overdue = billService.markOverdue();
        logger.info("Auto-deduction: {} bills processed, {} marked overdue.", billIds.size(), overdue);
    }
}
