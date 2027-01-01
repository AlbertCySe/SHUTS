package com.highway.tolling.service;

import com.highway.tolling.model.Bill;
import com.highway.tolling.model.BillStatus;
import com.highway.tolling.model.HighwayUsage;
import com.highway.tolling.model.UserNotification;
import com.highway.tolling.model.Wallet;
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
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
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
    /** A new bill is taken from the wallet by itself after this time. */
    public static final int HOURS_TO_DEDUCTION = 24;
    /** After a reminder, the user has this many days before an admin is asked again. */
    private static final int DAYS_AFTER_REMINDER = 7;

    private static final DateTimeFormatter MONTH = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ENGLISH);
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.ENGLISH);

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
        Bill bill = lockUnpaid(billId);
        if (!takePayment(bill)) {
            throw new IllegalStateException("Insufficient wallet balance.");
        }
    }

    /** The same, started by an admin. The user is told. */
    @Transactional
    public void collect(Long billId) {
        pay(billId);
        Bill bill = lock(billId);
        BigDecimal balance = walletService.getWalletByUserId(bill.getUserId()).map(Wallet::getBalance).orElse(BigDecimal.ZERO);
        notificationRepository.save(new UserNotification(bill.getUserId(), "Bill paid",
                String.format(Locale.ENGLISH, "An admin collected your bill of ₹%.2f for %s from your wallet. It now holds ₹%.2f.",
                        bill.getTotalAmount(), YearMonth.parse(bill.getBillMonth()).format(MONTH), balance)));
    }

    /** What the payment of a bill is called in the wallet's history */
    public static String reference(Bill bill) {
        return "bill-" + bill.getBillId();
    }

    private Bill lockUnpaid(Long billId) {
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
        return bill;
    }

    /** Unpaid bills an admin should look at, without those the user was reminded of in the last days */
    public List<Bill> failedPayments() {
        return billRepository.findFailedPayments(LocalDateTime.now().minusDays(DAYS_AFTER_REMINDER));
    }

    /** Tells the user what to do about an unpaid bill, at most once a day. */
    @Transactional
    public void remind(Long billId) {
        Bill bill = lockUnpaid(billId);
        LocalDateTime now = LocalDateTime.now();
        if (bill.getRemindedAt() != null && bill.getRemindedAt().isAfter(now.minusDays(1))) {
            throw new IllegalStateException("A reminder was already sent in the last 24 hours.");
        }
        bill.setRemindedAt(now);
        billRepository.save(bill);

        BigDecimal balance = walletService.getWalletByUserId(bill.getUserId()).map(Wallet::getBalance).orElse(BigDecimal.ZERO);
        BigDecimal missing = bill.getTotalAmount().subtract(balance);
        notificationRepository.save(new UserNotification(bill.getUserId(), "Please pay your bill",
                String.format(Locale.ENGLISH, "Your bill of ₹%.2f for %s %s %s. ", bill.getTotalAmount(),
                        YearMonth.parse(bill.getBillMonth()).format(MONTH),
                        bill.getDueDate().isBefore(now.toLocalDate()) ? "was due on" : "is due on", bill.getDueDate().format(DAY))
                + (missing.signum() > 0
                        ? String.format(Locale.ENGLISH, "Your wallet holds ₹%.2f, so add ₹%.2f first.", balance, missing)
                        : "Your wallet holds enough money to pay it.")));
    }

    public List<Long> billsToDeduct() {
        return billRepository.findIdsToDeduct(LocalDateTime.now().minusHours(HOURS_TO_DEDUCTION));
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
                WalletTransactionType.BILL, reference(bill))) {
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

    /** Cancels an unpaid bill without a trip of its own. Billing used to create these; it cannot any more. */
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
