package com.propertymanagement.server.domain;

/**
 * Occupancy state of a unit.
 *
 * VACANT      — no active lease (see Lease.isActive()).
 * OCCUPIED    — has an active lease.
 * MAINTENANCE — temporarily unavailable (repair, turnover work).
 */
public enum UnitStatus {
    VACANT,
    OCCUPIED,
    MAINTENANCE
}
