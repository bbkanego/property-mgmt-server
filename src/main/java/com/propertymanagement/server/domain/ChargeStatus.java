package com.propertymanagement.server.domain;

/**
 * Lifecycle of a charge owed under a lease.
 *
 * OPEN — awaiting payment (overdue when dueDate has passed).
 * PAID — satisfied by one or more payments.
 * VOID — cancelled / waived; never collected.
 */
public enum ChargeStatus {
    OPEN,
    PAID,
    VOID
}
