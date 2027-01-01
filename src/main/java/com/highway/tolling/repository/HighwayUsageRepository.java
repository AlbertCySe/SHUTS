package com.highway.tolling.repository;

import java.math.BigDecimal;
import org.springframework.data.jpa.repository.Modifying;
import com.highway.tolling.model.HighwayUsage;
import com.highway.tolling.model.Vehicle;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * HighwayUsage Repository
 * Data access layer for highway usage sessions
 */
@Repository
public interface HighwayUsageRepository extends JpaRepository<HighwayUsage, Long> {

    /**
     * Find active highway session for a vehicle (exitTimestamp is null)
     */
    @Query("SELECT hu FROM HighwayUsage hu WHERE hu.vehicleId = :vehicleId AND hu.exitTimestamp IS NULL")
    Optional<HighwayUsage> findActiveSessionByVehicleId(@Param("vehicleId") Long vehicleId);

    /**
     * Find all active sessions for a vehicle
     */
    List<HighwayUsage> findByVehicleIdAndExitTimestampIsNull(Long vehicleId);

    String UNBILLED = " u.billId IS NULL AND u.distanceTraveled > 0 AND u.entryTimestamp >= :start AND u.entryTimestamp < :end ";

    @Query("SELECT DISTINCT u.userId FROM HighwayUsage u WHERE u.userId IS NOT NULL AND" + UNBILLED)
    List<Long> findUnbilledOwners(@Param("start") LocalDateTime start, @Param("end") LocalDateTime end);

    @Query("SELECT DISTINCT u.vehicleId FROM HighwayUsage u WHERE u.userId IS NOT NULL AND" + UNBILLED)
    List<Long> findUnbilledVehicles(@Param("start") LocalDateTime start, @Param("end") LocalDateTime end);

    @Query("SELECT DISTINCT u.userId FROM HighwayUsage u WHERE u.userId IS NOT NULL AND u.vehicleId = :vehicleId AND" + UNBILLED)
    List<Long> findUnbilledOwnersOfVehicle(@Param("vehicleId") Long vehicleId,
            @Param("start") LocalDateTime start, @Param("end") LocalDateTime end);

    /** Puts the trips on the bill in one step, so two billing runs at once cannot both take a trip. */
    @Modifying
    @Query("UPDATE HighwayUsage u SET u.billId = :billId WHERE u.userId = :userId AND" + UNBILLED)
    int claimForUser(@Param("billId") Long billId, @Param("userId") Long userId,
            @Param("start") LocalDateTime start, @Param("end") LocalDateTime end);

    @Modifying
    @Query("UPDATE HighwayUsage u SET u.billId = :billId WHERE u.userId = :userId AND u.vehicleId = :vehicleId AND" + UNBILLED)
    int claimForVehicle(@Param("billId") Long billId, @Param("userId") Long userId, @Param("vehicleId") Long vehicleId,
            @Param("start") LocalDateTime start, @Param("end") LocalDateTime end);

    List<HighwayUsage> findByBillId(Long billId);

    /** The trips a billing run would take */
    @Query("SELECT u FROM HighwayUsage u WHERE u.userId IS NOT NULL AND" + UNBILLED)
    List<HighwayUsage> findUnbilled(@Param("start") LocalDateTime start, @Param("end") LocalDateTime end);

    /** Months with trips that are not on a bill, as numbers like 202612, in no order */
    @Query("SELECT DISTINCT YEAR(u.entryTimestamp) * 100 + MONTH(u.entryTimestamp) FROM HighwayUsage u "
            + "WHERE u.userId IS NOT NULL AND u.billId IS NULL AND u.distanceTraveled > 0 AND u.entryTimestamp < :before")
    List<Integer> findUnbilledMonths(@Param("before") LocalDateTime before);

    /** Trips by bill, highway and price, as [bill ID, highway ID, price per kilometre, kilometres] */
    @Query("SELECT u.billId, u.highwayId, u.ratePerKm, SUM(u.distanceTraveled) FROM HighwayUsage u WHERE u.billId IN :billIds "
            + "GROUP BY u.billId, u.highwayId, u.ratePerKm")
    List<Object[]> sumOfBills(@Param("billIds") List<Long> billIds);

    List<HighwayUsage> findByUserIdAndVehicleIdAndBillIdIsNull(Long userId, Long vehicleId);

    boolean existsByBillId(Long billId);

    boolean existsByHighwayId(Long highwayId);

    @Query("SELECT u FROM HighwayUsage u WHERE u.userId = :userId AND u.entryTimestamp >= :start AND u.entryTimestamp < :end")
    List<HighwayUsage> findByUserAndPeriod(@Param("userId") Long userId,
            @Param("start") LocalDateTime start, @Param("end") LocalDateTime end);

    @Query("SELECT u FROM HighwayUsage u WHERE u.userId = :userId AND u.distanceTraveled > 0 "
            + "ORDER BY CASE WHEN u.exitTimestamp IS NULL THEN 0 ELSE 1 END, u.entryTimestamp DESC")
    List<HighwayUsage> findLatestOfUser(@Param("userId") Long userId, Pageable page);

    /** Trips in progress first, then the newest */
    @Query("SELECT u FROM HighwayUsage u WHERE u.vehicleId = :vehicleId AND u.distanceTraveled > 0 "
            + "ORDER BY CASE WHEN u.exitTimestamp IS NULL THEN 0 ELSE 1 END, u.entryTimestamp DESC, u.id DESC")
    List<HighwayUsage> findLatestOfVehicle(@Param("vehicleId") Long vehicleId, Pageable page);

    List<HighwayUsage> findByVehicleIdAndEntryTimestampGreaterThanEqual(Long vehicleId, LocalDateTime start);

    /** All trips of a vehicle by highway, as [highway ID, kilometres, number of trips] */
    @Query("SELECT u.highwayId, SUM(u.distanceTraveled), COUNT(u) FROM HighwayUsage u "
            + "WHERE u.vehicleId = :vehicleId AND u.distanceTraveled > 0 GROUP BY u.highwayId")
    List<Object[]> sumByHighway(@Param("vehicleId") Long vehicleId);

    /** Vehicles that are on a tolled highway now */
    @Query("SELECT u.vehicleId FROM HighwayUsage u WHERE u.exitTimestamp IS NULL AND u.distanceTraveled > 0")
    Set<Long> findVehiclesDriving();

    /** Kilometres of each vehicle in trips that began since then, as [vehicle ID, sum] */
    @Query("SELECT u.vehicleId, SUM(u.distanceTraveled) FROM HighwayUsage u WHERE u.entryTimestamp >= :start GROUP BY u.vehicleId")
    List<Object[]> sumOfEachVehicleSince(@Param("start") LocalDateTime start);

    /** Trips that began since then by highway and price, as [highway ID, price per kilometre, kilometres] */
    @Query("SELECT u.highwayId, u.ratePerKm, SUM(u.distanceTraveled) FROM HighwayUsage u WHERE u.entryTimestamp >= :start "
            + "GROUP BY u.highwayId, u.ratePerKm")
    List<Object[]> sumOfEachHighwaySince(@Param("start") LocalDateTime start);

    @Query("SELECT DISTINCT u.highwayId FROM HighwayUsage u")
    Set<Long> findUsedHighways();

    /** Trips in progress */
    @Query("SELECT u FROM HighwayUsage u WHERE u.exitTimestamp IS NULL AND u.distanceTraveled > 0")
    List<HighwayUsage> findOpen();

    @Query("SELECT u FROM HighwayUsage u WHERE u.distanceTraveled > 0 AND (u.vehicleId, u.entryTimestamp) IN "
            + "(SELECT v.vehicleId, MAX(v.entryTimestamp) FROM HighwayUsage v WHERE v.distanceTraveled > 0 GROUP BY v.vehicleId)")
    List<HighwayUsage> findLatestOfEachVehicle();

    /** Months in which trips began, as numbers like 202612, in no order */
    @Query("SELECT DISTINCT YEAR(u.entryTimestamp) * 100 + MONTH(u.entryTimestamp) FROM HighwayUsage u "
            + "WHERE u.userId = :userId AND u.distanceTraveled > 0")
    List<Integer> findMonthsOfUser(@Param("userId") Long userId);

    /** Returns 0 when the trip is already on a bill, whose total must not change any more. */
    @Modifying
    @Query(nativeQuery = true, value = "UPDATE highway_usage SET distance_traveled = distance_traveled + :km "
            + "WHERE id = :id AND bill_id IS NULL")
    int addDistanceIfUnbilled(@Param("id") Long id, @Param("km") double km);

    @Modifying
    @Query("UPDATE HighwayUsage u SET u.exitTimestamp = :exit, u.exitLatitude = :lat, u.exitLongitude = :lon WHERE u.id = :id")
    int close(@Param("id") Long id, @Param("exit") LocalDateTime exit, @Param("lat") Double lat, @Param("lon") Double lon);

    // ---- Used once per old row by DatabaseUpgrade ----

    List<HighwayUsage> findByUserIdIsNull();

    @Modifying
    @Query("UPDATE HighwayUsage u SET u.userId = :userId, u.ratePerKm = :rate, u.billId = :billId WHERE u.id = :id")
    int completeOldTrip(@Param("id") Long id, @Param("userId") Long userId, @Param("rate") BigDecimal rate,
            @Param("billId") Long billId);
}
