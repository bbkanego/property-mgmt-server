package com.propertymanagement.server.domain;

/**
 * Recurrence cadence of a charge under a lease (see Charge).
 *
 * ONE_TIME  — a single due date (late fees, one-off charges); the default.
 * MONTHLY   — rent-like charge; the service layer materializes each
 *             occurrence as its own Charge row on this cadence.
 * QUARTERLY — same idea on a three-month cadence.
 * ANNUAL    — same idea on a twelve-month cadence.
 */
public enum ChargeFrequency {
    ONE_TIME,
    MONTHLY,
    QUARTERLY,
    ANNUAL
}
