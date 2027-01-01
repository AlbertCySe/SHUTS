package com.highway.tolling.dto;

import com.highway.tolling.model.BillStatus;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * One bill on the admin's Billing page. `userName` is null if the account is gone, and `vehicleNumber` if the bill
 * covers all vehicles of the user. `balance` is what the wallet holds now.
 *
 * @param duplicate unpaid, but without trips of its own: it is never collected and can be cancelled
 * @param paysAt    when the wallet pays it by itself; null if that already failed, or will fail
 * @param tried     the automatic payment has been tried
 * @param paidAt    null for bills that were paid before the wallet kept a history
 */
public record AdminBill(Long billId, Long userId, String userName, String vehicleNumber, String month,
        BigDecimal amount, BigDecimal balance, BillStatus status, boolean duplicate, LocalDate dueDate,
        LocalDateTime paysAt, boolean tried, LocalDateTime remindedAt, LocalDateTime paidAt, List<OnHighway> highways) {

    public record OnHighway(String highwayName, double km, BigDecimal amount) {
    }

    /** The bills of a month without cancelled ones, and all months there is something to see or to bill, newest first */
    public record OfMonth(String month, List<String> months, List<AdminBill> bills) {
    }

    /** All bills of a user, newest month first */
    public record OfUser(Long userId, String userName, List<AdminBill> bills) {
    }

    /** What a user would be billed: `amount` on one bill, or a bill for each vehicle */
    public record Unbilled(Long userId, String userName, BigDecimal amount, List<OfVehicle> vehicles) {
        public record OfVehicle(String number, BigDecimal amount) {
        }
    }
}
