package com.highway.tolling.model;

/**
 * Bill Status Enum
 * Represents the status of a bill
 */
public enum BillStatus {
    PENDING,
    PAID,
    OVERDUE,
    /** Cancelled by an admin because it repeated another bill */
    VOID
}
