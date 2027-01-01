package com.highway.tolling.config;

import com.highway.tolling.service.HighwayService;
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
    private final HighwayService highwayService;

    public DatabaseUpgrade(JdbcTemplate jdbc, TransactionTemplate transaction, HighwayUsageRepository usage,
            BillRepository bills, VehicleRepository vehicles, HighwayRepository highways,
            HighwayService highwayService) {
        this.highwayService = highwayService;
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
            changeType("data_anomalies", "anomaly_type", "enum('MISSING_DATA','INACTIVITY_ON_HIGHWAY','SUDDEN_DISCONNECTION',"
                    + "'REPEATED_PATTERN','SUSPICIOUS_DISTANCE','GPS_TAMPERING')", "VARCHAR(30) NOT NULL");
            // Required but no longer filled in, so no alert could be saved
            changeType("data_anomalies", "review_status", "enum('PENDING','REVIEWED','RESOLVED','ESCALATED')", "VARCHAR(20) NULL");
            changeType("vehicle_requests", "request_type", "enum('ADD','DEACTIVATE','SELL','SCRAP','MODIFY')",
                    "VARCHAR(20) NOT NULL");
        } else if ("H2".equals(database)) {
            dropOldCheck("VEHICLE_REQUESTS", "REQUEST_TYPE", "ACTIVATE");
        }
        transaction.executeWithoutResult(status -> {
            completeOldTrips();
            endOldOpenTrips();
            closeOldAlerts();
        });
        int roads = highwayService.addKnownRoads();
        if (roads > 0) {
            logger.info("Added the real road to {} highways", roads);
        }
    }

    private void changeType(String table, String column, String oldType, String newType) {
        List<String> type = jdbc.queryForList("SELECT column_type FROM information_schema.columns "
                + "WHERE table_schema = DATABASE() AND table_name = ? AND column_name = ?", String.class, table, column);
        if (type.contains(oldType)) {
            jdbc.execute("ALTER TABLE " + table + " MODIFY " + column + " " + newType);
            logger.info("Changed {}.{} from {} to {}", table, column, oldType, newType);
        }
    }

    /** Demo databases list the values an enum column may have. Drops a list that does not know `newValue` yet. */
    private void dropOldCheck(String table, String column, String newValue) {
        List<String> checks = jdbc.queryForList("SELECT c.constraint_name FROM information_schema.check_constraints c "
                + "JOIN information_schema.constraint_column_usage u ON u.constraint_name = c.constraint_name "
                + "WHERE u.table_name = ? AND u.column_name = ? AND c.check_clause NOT LIKE ?",
                String.class, table, column, "%'" + newValue + "'%");
        for (String check : checks) {
            jdbc.execute("ALTER TABLE " + table + " DROP CONSTRAINT " + check);
            logger.info("Dropped the old list of values of {}.{}", table, column);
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

    /** Open trips from before vehicle_state existed. They end where the vehicle was last seen on that highway. */
    void endOldOpenTrips() {
        int ended = jdbc.update("""
                UPDATE highway_usage SET
                    exit_timestamp = COALESCE((SELECT MAX(l.timestamp) FROM location_tracking l
                        WHERE l.vehicle_id = highway_usage.vehicle_id AND l.highway_id = highway_usage.highway_id
                        AND l.timestamp >= highway_usage.entry_timestamp), entry_timestamp)
                WHERE exit_timestamp IS NULL AND id NOT IN (SELECT trip_id FROM vehicle_state WHERE trip_id IS NOT NULL)""");
        if (ended > 0) {
            logger.info("Ended {} old trips that were never closed", ended);
        }
    }

    /** Almost all old alerts are copies of each other. They stay in the table, but not on the list to review. */
    void closeOldAlerts() {
        int closed = jdbc.update("UPDATE data_anomalies SET occurrences = 1, last_seen_at = detected_at, "
                + "reviewed_at = COALESCE(reviewed_at, ?) WHERE occurrences IS NULL", java.time.LocalDateTime.now());
        if (closed > 0) {
            logger.info("Marked {} old alerts as reviewed", closed);
        }
    }
}
