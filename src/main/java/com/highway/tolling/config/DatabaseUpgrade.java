package com.highway.tolling.config;

import com.highway.tolling.model.Bill;
import com.highway.tolling.model.BillStatus;
import com.highway.tolling.model.Highway;
import com.highway.tolling.model.HighwayUsage;
import com.highway.tolling.model.Vehicle;
import com.highway.tolling.repository.BillRepository;
import com.highway.tolling.repository.HighwayRepository;
import com.highway.tolling.repository.HighwayUsageRepository;
import com.highway.tolling.repository.VehicleRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Brings a database from before December 2026 up to date. Does nothing when there is nothing left to do.
 * Hibernate adds missing columns by itself, but does not change existing ones or fill in old rows.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class DatabaseUpgrade implements ApplicationRunner {

    private static final Logger logger = LoggerFactory.getLogger(DatabaseUpgrade.class);

    private final JdbcTemplate jdbc;
    private final TransactionTemplate transaction;
    private final HighwayUsageRepository usage;
    private final BillRepository bills;
    private final VehicleRepository vehicles;
    private final HighwayRepository highways;

    public DatabaseUpgrade(JdbcTemplate jdbc, TransactionTemplate transaction, HighwayUsageRepository usage,
            BillRepository bills, VehicleRepository vehicles, HighwayRepository highways) {
        this.jdbc = jdbc;
        this.transaction = transaction;
        this.usage = usage;
        this.bills = bills;
        this.vehicles = vehicles;
        this.highways = highways;
    }

    @Override
    public void run(ApplicationArguments args) {
        String database = jdbc.execute((ConnectionCallback<String>) c -> c.getMetaData().getDatabaseProductName());
        if ("MySQL".equals(database)) {
            changeType("bills", "total_amount", "double", "DECIMAL(12,2) NOT NULL");
            changeType("wallets", "balance", "double", "DECIMAL(12,2) NOT NULL");
            changeType("wallets", "minimum_balance", "double", "DECIMAL(12,2) NOT NULL");
            changeType("wallet_recharge_requests", "amount", "double", "DECIMAL(12,2) NOT NULL");
            changeType("bills", "status", "enum('PENDING','PAID','OVERDUE')", "VARCHAR(20) NOT NULL");
        }
        transaction.executeWithoutResult(status -> completeOldTrips());
    }

    private void changeType(String table, String column, String oldType, String newType) {
        List<String> type = jdbc.queryForList("SELECT column_type FROM information_schema.columns "
                + "WHERE table_schema = DATABASE() AND table_name = ? AND column_name = ?", String.class, table, column);
        if (type.contains(oldType)) {
            jdbc.execute("ALTER TABLE " + table + " MODIFY " + column + " " + newType);
            logger.info("Changed {}.{} from {} to {}", table, column, oldType, newType);
        }
    }

    /**
     * Old trips do not say who drove, at what rate, or which bill charged them. Work it out from what is known now.
     * No bill is changed. A bill left without trips is a duplicate, which an admin can then cancel.
     */
    void completeOldTrips() {
        List<HighwayUsage> trips = usage.findByUserIdIsNull();
        if (trips.isEmpty()) {
            return;
        }
        Map<Long, Vehicle> vehicleById = vehicles.findAll().stream()
                .collect(Collectors.toMap(Vehicle::getVehicleId, Function.identity()));
        Map<Long, Highway> highwayById = highways.findAll().stream()
                .collect(Collectors.toMap(Highway::getHighwayId, Function.identity()));
        Map<String, List<Bill>> billsByMonth = bills.findAll().stream()
                .filter(bill -> bill.getStatus() != BillStatus.VOID)
                .collect(Collectors.groupingBy(Bill::getBillMonth));

        int completed = 0;
        for (HighwayUsage trip : trips) {
            Vehicle vehicle = vehicleById.get(trip.getVehicleId());
            Highway highway = highwayById.get(trip.getHighwayId());
            Long ownerId = vehicle == null ? null : vehicle.getOwnerId();
            Bill bill = billsByMonth.getOrDefault(YearMonth.from(trip.getEntryTimestamp()).toString(), List.of()).stream()
                    .filter(b -> b.getVehicleId() == null
                            ? b.getUserId().equals(ownerId)
                            : b.getVehicleId().equals(trip.getVehicleId()))
                    // If several charged this trip, the paid one counts, then the consolidated one
                    .min(Comparator.comparing((Bill b) -> b.getStatus() != BillStatus.PAID)
                            .thenComparing(b -> b.getVehicleId() != null)
                            .thenComparing(Bill::getBillId))
                    .orElse(null);
            Long userId = bill != null ? bill.getUserId() : ownerId;
            if (userId == null) {
                continue; // the vehicle is gone and nobody was billed
            }
            BigDecimal rate = vehicle == null || highway == null
                    ? BigDecimal.ZERO : highway.rateFor(vehicle.getVehicleType());
            usage.completeOldTrip(trip.getId(), userId, rate, bill == null ? null : bill.getBillId());
            completed++;
        }
        logger.info("Filled in owner, rate and bill for {} old trips. {} duplicate bills need an admin.",
                completed, bills.findUnpaidWithoutTrips().size());
    }
}
