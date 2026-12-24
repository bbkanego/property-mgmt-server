package com.propertymanagement.server.web.dto;

import java.time.LocalDate;

/**
 * PATCH /api/leases/{id}/terminate body (optional). endDate defaults to today
 * — the last day of occupancy — and may be set to an earlier date within the
 * lease term to backdate a termination.
 */
public record TerminateLeaseRequest(LocalDate endDate) {
}
