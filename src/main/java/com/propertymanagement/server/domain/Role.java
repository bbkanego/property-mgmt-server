package com.propertymanagement.server.domain;

/**
 * Access roles for user accounts (persisted in users.role, VARCHAR(16)).
 *
 * <ul>
 *   <li>{@link #ADMIN}    — full access, including everything a Manager can do.</li>
 *   <li>{@link #MANAGER}  — can create/update every managed entity (properties,
 *       units, charges, payments, leases, owners, vendors, work orders,
 *       expenses, disbursements) and review rental applications.</li>
 *   <li>{@link #VIEWER}   — read-only: every GET, no writes.</li>
 *   <li>{@link #APPLICANT} — can file rental applications and read its own
 *       applications; no writes to any other entity.</li>
 * </ul>
 *
 * Enforcement lives in @PreAuthorize expressions on the web layer, e.g.
 * {@code hasAnyRole('ADMIN', 'MANAGER')} for writes.
 */
public enum Role {

    ADMIN,
    MANAGER,
    VIEWER,
    APPLICANT
}