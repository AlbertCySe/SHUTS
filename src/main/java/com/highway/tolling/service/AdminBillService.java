package com.highway.tolling.service;

import com.highway.tolling.dto.AdminBill;
import com.highway.tolling.model.Bill;
import com.highway.tolling.model.BillStatus;
import com.highway.tolling.model.Highway;
import com.highway.tolling.model.HighwayUsage;
import com.highway.tolling.model.User;
import com.highway.tolling.model.Vehicle;
import com.highway.tolling.model.Wallet;
import com.highway.tolling.model.WalletTransaction;
import com.highway.tolling.repository.BillRepository;
import com.highway.tolling.repository.HighwayRepository;
import com.highway.tolling.repository.HighwayUsageRepository;
import com.highway.tolling.repository.UserRepository;
import com.highway.tolling.repository.VehicleRepository;
import com.highway.tolling.repository.WalletRepository;
import com.highway.tolling.repository.WalletTransactionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

/** What the admin's Billing page shows. BillService creates and settles the bills. */
@Service
public class AdminBillService {

    private static final Comparator<String> BY_NAME = Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER);

    private final BillRepository bills;
    private final HighwayUsageRepository usage;
    private final UserRepository users;
    private final VehicleRepository vehicles;
    private final HighwayRepository highways;
    private final WalletRepository wallets;
    private final WalletTransactionRepository transactions;

    public AdminBillService(BillRepository bills, HighwayUsageRepository usage, UserRepository users,
            VehicleRepository vehicles, HighwayRepository highways, WalletRepository wallets,
            WalletTransactionRepository transactions) {
        this.bills = bills;
        this.usage = usage;
        this.users = users;
        this.vehicles = vehicles;
        this.highways = highways;
        this.wallets = wallets;
        this.transactions = transactions;
    }

    /** By name. Without a month, the last one that is over. */
    @Transactional(readOnly = true)
    public AdminBill.OfMonth getMonth(YearMonth wanted) {
        YearMonth lastMonth = YearMonth.now().minusMonths(1);
        String month = (wanted == null ? lastMonth : wanted).toString();

        TreeSet<String> months = new TreeSet<>(Comparator.reverseOrder());
        months.add(lastMonth.toString());
        months.addAll(bills.findMonths());
        usage.findUnbilledMonths(YearMonth.now().atDay(1).atStartOfDay())
                .forEach(number -> months.add(YearMonth.of(number / 100, number % 100).toString()));

        return new AdminBill.OfMonth(month, List.copyOf(months),
                describe(bills.findByBillMonthAndStatusNot(month, BillStatus.VOID)).stream()
                        .sorted(Comparator.comparing(AdminBill::userName, BY_NAME).thenComparing(AdminBill::billId)).toList());
    }

    @Transactional(readOnly = true)
    public AdminBill.OfUser getOfUser(Long userId) {
        User user = users.findById(userId).orElseThrow(() -> new NoSuchElementException("This user does not exist."));
        return new AdminBill.OfUser(userId, user.getName(), describe(bills.findByUserId(userId)).stream()
                .sorted(Comparator.comparing(AdminBill::month).thenComparing(AdminBill::billId).reversed()).toList());
    }

    /** Who would get a bill if the month was billed now, by name */
    @Transactional(readOnly = true)
    public List<AdminBill.Unbilled> getUnbilled(YearMonth month) {
        List<HighwayUsage> trips = usage.findUnbilled(month.atDay(1).atStartOfDay(), month.plusMonths(1).atDay(1).atStartOfDay());
        Map<Long, String> names = namesOf(trips.stream().map(HighwayUsage::getUserId).collect(Collectors.toSet()));
        Map<Long, String> numbers = numbersOf(trips.stream().map(HighwayUsage::getVehicleId).collect(Collectors.toSet()));

        List<AdminBill.Unbilled> all = new ArrayList<>();
        trips.stream().collect(Collectors.groupingBy(HighwayUsage::getUserId)).forEach((userId, own) -> {
            List<AdminBill.Unbilled.OfVehicle> each = new ArrayList<>();
            own.stream().collect(Collectors.groupingBy(HighwayUsage::getVehicleId)).forEach((vehicleId, some) ->
                    each.add(new AdminBill.Unbilled.OfVehicle(numbers.get(vehicleId), BillService.totalToll(some))));
            each.sort(Comparator.comparing(AdminBill.Unbilled.OfVehicle::number, BY_NAME));
            all.add(new AdminBill.Unbilled(userId, names.get(userId), BillService.totalToll(own), each));
        });
        all.sort(Comparator.comparing(AdminBill.Unbilled::userName, BY_NAME).thenComparing(AdminBill.Unbilled::userId));
        return all;
    }

    /** Everything is loaded together, not one bill at a time. */
    private List<AdminBill> describe(List<Bill> shown) {
        Set<Long> userIds = shown.stream().map(Bill::getUserId).collect(Collectors.toSet());
        Map<Long, String> names = namesOf(userIds);
        Map<Long, String> numbers = numbersOf(shown.stream().map(Bill::getVehicleId).filter(Objects::nonNull).collect(Collectors.toSet()));
        Map<Long, BigDecimal> balances = wallets.findByUser_UserIdIn(userIds).stream()
                .collect(Collectors.toMap(wallet -> wallet.getUser().getUserId(), Wallet::getBalance));
        Map<Long, List<AdminBill.OnHighway>> parts = partsOf(shown.stream().map(Bill::getBillId).toList());
        Map<String, LocalDateTime> paidAt = transactions
                .findByReferenceIn(shown.stream().map(BillService::reference).toList()).stream()
                .collect(Collectors.toMap(WalletTransaction::getReference, WalletTransaction::getCreatedAt));
        List<Bill> unpaid = bills.findUnpaid();
        Set<Long> withTrips = unpaid.stream().map(Bill::getBillId).collect(Collectors.toSet());
        Set<Long> covered = coveredByWallet(unpaid, balances);

        return shown.stream().map(bill -> {
            Long id = bill.getBillId();
            boolean open = bill.getStatus() == BillStatus.PENDING || bill.getStatus() == BillStatus.OVERDUE;
            return new AdminBill(id, bill.getUserId(), names.get(bill.getUserId()), numbers.get(bill.getVehicleId()),
                    bill.getBillMonth(), bill.getTotalAmount(), balances.getOrDefault(bill.getUserId(), BigDecimal.ZERO),
                    bill.getStatus(), open && !withTrips.contains(id), bill.getDueDate(),
                    covered.contains(id) ? bill.getCreatedAt().plusHours(BillService.HOURS_TO_DEDUCTION) : null,
                    bill.isAutoDeductAttempted(), bill.getRemindedAt(), paidAt.get(BillService.reference(bill)),
                    parts.getOrDefault(id, List.of()));
        }).toList();
    }

    /**
     * The bills that BillDeductionScheduler will be able to pay. It takes them in the order they were created, so a
     * wallet that holds enough for each of two bills may still not hold enough for both.
     */
    private static Set<Long> coveredByWallet(List<Bill> unpaid, Map<Long, BigDecimal> balances) {
        Map<Long, BigDecimal> left = new HashMap<>(balances);
        Set<Long> covered = new HashSet<>();
        unpaid.stream().filter(bill -> bill.getStatus() == BillStatus.PENDING && !bill.isAutoDeductAttempted())
                .sorted(Comparator.comparing(Bill::getBillId)).forEach(bill -> {
                    BigDecimal after = left.getOrDefault(bill.getUserId(), BigDecimal.ZERO).subtract(bill.getTotalAmount());
                    if (after.signum() >= 0 || bill.getTotalAmount().signum() == 0) {
                        covered.add(bill.getBillId());
                        left.put(bill.getUserId(), after);
                    }
                });
        return covered;
    }

    /** What was driven on each highway, the most expensive first. Prices may have changed during the month. */
    private Map<Long, List<AdminBill.OnHighway>> partsOf(List<Long> billIds) {
        Map<Long, String> names = highways.findAll().stream()
                .collect(Collectors.toMap(Highway::getHighwayId, Highway::getHighwayName));
        Map<Long, Map<Long, Double>> km = new HashMap<>();
        Map<Long, Map<Long, BigDecimal>> tolls = new HashMap<>();
        for (Object[] row : usage.sumOfBills(billIds)) {
            BigDecimal rate = row[2] == null ? BigDecimal.ZERO : (BigDecimal) row[2];
            km.computeIfAbsent((Long) row[0], id -> new HashMap<>()).merge((Long) row[1], (Double) row[3], Double::sum);
            tolls.computeIfAbsent((Long) row[0], id -> new HashMap<>())
                    .merge((Long) row[1], rate.multiply(BigDecimal.valueOf((Double) row[3])), BigDecimal::add);
        }
        Map<Long, List<AdminBill.OnHighway>> parts = new HashMap<>();
        tolls.forEach((billId, ofBill) -> parts.put(billId, ofBill.entrySet().stream()
                .map(part -> new AdminBill.OnHighway(names.getOrDefault(part.getKey(), "Deleted highway"),
                        km.get(billId).get(part.getKey()), part.getValue().setScale(2, RoundingMode.HALF_UP)))
                .sorted(Comparator.comparing(AdminBill.OnHighway::amount).reversed()).toList()));
        return parts;
    }

    private Map<Long, String> namesOf(Set<Long> userIds) {
        return users.findAllById(userIds).stream().collect(Collectors.toMap(User::getUserId, User::getName));
    }

    private Map<Long, String> numbersOf(Set<Long> vehicleIds) {
        return vehicles.findAllById(vehicleIds).stream()
                .collect(Collectors.toMap(Vehicle::getVehicleId, Vehicle::getVehicleNumber));
    }
}
