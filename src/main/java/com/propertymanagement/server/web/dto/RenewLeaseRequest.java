package com.propertymanagement.server.web.dto;

import jakarta.validation.constraints.DecimalMin;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * PATCH /api/leases/{id}/renew body — every field optional.
 *
 * A renewal closes the current contract and opens a successor: startDate
 * defaults to tomorrow (the day after the current lease effectively ends),
 * rentAmount defaults to the current rent, tenantIds defaults to the current
 * tenants (roommates roll over). No new security deposit is charged — the
 * deposit collected at signing still stands.
 */
public record RenewLeaseRequest(
        LocalDate startDate,
        LocalDate endDate,
        @DecimalMin("0.0") BigDecimal rentAmount,
        List<Long> tenantIds) {
}
