package com.highway.tolling.service;

import com.highway.tolling.model.Bill;
import com.highway.tolling.model.BillStatus;
import com.highway.tolling.model.HighwayUsage;
import com.highway.tolling.model.UserNotification;
import com.highway.tolling.model.WalletTransactionType;
import com.highway.tolling.repository.BillRepository;
import com.highway.tolling.repository.HighwayUsageRepository;
import com.highway.tolling.repository.UserNotificationRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Optional;

/**
 * Bill Service
 * Creates and settles bills. A trip stores the bill that charged it, so no trip can be charged twice,
 * whichever kind of bill is created first and however often billing runs.
 */
@Service
public class BillService {

    private static final int DAYS_TO_PAY = 15;

    private final BillRepository billRepository;
    private final HighwayUsageRepository usageRepository;
    private final WalletService walletService;
    private final UserNotificationRepository notificationRepository;

    public BillService(BillRepository billRepository, HighwayUsageRepository usageRepository,
            WalletService walletService, UserNotificationRepository notificationRepository) {
        this.billRepository = billRepository;
        this.usageRepository = usageRepository;
        this.walletService = walletService;
        this.notificationRepository = notificationRepository;
    }

    /** One bill for all of a user's trips in the month that are not on a bill yet. Empty if there are none. */
    @Transactional
    public Optional<Bill> billUser(Long userId, YearMonth month) {
        Bill bill = newBill(userId, null, month);
        int trips = usageRepository.claimForUser(bill.getBillId(), userId, start(month), end(month));
        return finish(bill, trips);
    }

    /** The same for one vehicle. If it was sold during the month, each owner gets a bill for their own trips. */
    @Transactional
    public List<Bill> billVehicle(Long vehicleId, YearMonth month) {
        List<Bill> bills = new ArrayList<>();
        for (Long ownerId : usageRepository.findUnbilledOwnersOfVehicle(vehicleId, start(month), end(month))) {
            Bill bill = newBill(ownerId, vehicleId, month);
            int trips = usageRepository.claimForVehicle(bill.getBillId(), ownerId, vehicleId, start(month), end(month));
            finish(bill, trips).ifPresent(bills::add);
        }
        return bills;
    }

    public List<Long> usersToBill(YearMonth month) {
        return usageRepository.findUnbilledOwners(start(month), end(month));
    }

    public List<Long> vehiclesToBill(YearMonth month) {
        return usageRepository.findUnbilledVehicles(start(month), end(month));
    }

    private Bill newBill(Long userId, Long vehicleId, YearMonth month) {
        return billRepository.save(new Bill(userId, vehicleId, 0.0, BigDecimal.ZERO, month.toString(),
                LocalDate.now().plusDays(DAYS_TO_PAY)));
    }

    private Optional<Bill> finish(Bill bill, int trips) {
        if (trips == 0) {
            billRepository.delete(bill);
            return Optional.empty();
        }
        List<HighwayUsage> claimed = usageRepository.findByBillId(bill.getBillId());
        bill.setTotalDistance(claimed.stream().mapToDouble(HighwayUsage::getDistanceTraveled).sum());
        bill.setTotalAmount(totalToll(claimed));
        return Optional.of(billRepository.save(bill));
    }

    /** Adds up exactly and rounds once, to whole paise. */
    public static BigDecimal totalToll(List<HighwayUsage> trips) {
        return trips.stream().map(HighwayUsage::toll).reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);
    }

    /** Pay from the wallet. The bill, the balance and the wallet record change together or not at all. */
    @Transactional
    public void pay(Long billId) {
        Bill bill = lock(billId);
        if (bill.getStatus() == BillStatus.PAID) {
            throw new IllegalStateException("Bill is already paid.");
        }
        if (bill.getStatus() == BillStatus.VOID) {
            throw new IllegalStateException("This bill was cancelled.");
        }
        if (!usageRepository.existsByBillId(billId)) {
            throw new IllegalStateException("This bill repeats trips from another bill. An admin has to check it first.");
        }
        if (!takePayment(bill)) {
            throw new IllegalStateException("Insufficient wallet balance.");
        }
    }

    public List<Long> billsToDeduct() {
        return billRepository.findIdsToDeduct(LocalDateTime.now().minusHours(24));
    }

    /** One automatic attempt. If the balance is too low, the user is told to pay by hand. */
    @Transactional
    public void autoDeduct(Long billId) {
        Bill bill = lock(billId);
        if (bill.getStatus() != BillStatus.PENDING || bill.isAutoDeductAttempted()) {
            return;
        }
        bill.setAutoDeductAttempted(true);
        if (!takePayment(bill)) {
            notificationRepository.save(new UserNotification(bill.getUserId(),
                    "Low Wallet Balance - Action Required!",
                    String.format("Auto-deduction for your toll bill failed due to insufficient balance. "
                            + "Bill Amount: ₹%.2f. Please recharge your wallet and pay manually.", bill.getTotalAmount())));
        }
        billRepository.save(bill);
    }

    private boolean takePayment(Bill bill) {
        if (bill.getTotalAmount().signum() > 0 && !walletService.debit(bill.getUserId(), bill.getTotalAmount(),
                WalletTransactionType.BILL, "bill-" + bill.getBillId())) {
            return false;
        }
        bill.setStatus(BillStatus.PAID);
        billRepository.save(bill);
        return true;
    }

    @Transactional
    public int markOverdue() {
        return billRepository.markOverdue(LocalDate.now());
    }

    /** Unpaid bills without a trip of their own. Billing used to create these; it cannot any more. */
    public List<Bill> getDuplicates() {
        return billRepository.findUnpaidWithoutTrips();
    }

    @Transactional
    public void voidDuplicate(Long billId) {
        Bill bill = lock(billId);
        if (bill.getStatus() == BillStatus.PAID || bill.getStatus() == BillStatus.VOID
                || usageRepository.existsByBillId(billId)) {
            throw new IllegalStateException("Only unpaid duplicate bills can be cancelled.");
        }
        bill.setStatus(BillStatus.VOID);
        billRepository.save(bill);
    }

    private Bill lock(Long billId) {
        return billRepository.findWithLockByBillId(billId)
                .orElseThrow(() -> new NoSuchElementException("Bill not found."));
    }

    private static LocalDateTime start(YearMonth month) {
        return month.atDay(1).atStartOfDay();
    }

    private static LocalDateTime end(YearMonth month) {
        return start(month.plusMonths(1));
    }
}
