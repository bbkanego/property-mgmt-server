package com.propertymanagement.server.domain;

/**
 * Lifecycle of a work order.
 *
 * OPEN        — reported, not yet started.
 * IN_PROGRESS — a vendor is working on it.
 * COMPLETED   — done (completedAt is stamped; Expense rows are generated).
 * CANCELLED   — abandoned before completion.
 */
public enum WorkOrderStatus {
    OPEN,
    IN_PROGRESS,
    COMPLETED,
    CANCELLED
}
