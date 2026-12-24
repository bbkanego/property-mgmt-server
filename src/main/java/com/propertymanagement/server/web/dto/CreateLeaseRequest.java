package com.propertymanagement.server.web.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * POST /api/leases body — the "sign the lease" step of the tenant lifecycle.
 *
 * startDate defaults to today; endDate NULL keeps the lease open-ended
 * (active). rentAmount defaults to the unit's monthly rent; securityDeposit
 * defaults to one month's rent (pass 0 to waive). tenantIds must name at
 * least one existing tenant — roommates share the contract.
 *
 * Creating the lease is transactional: it links the tenants, marks the unit
 * OCCUPIED (when the lease is active) and raises the Security Deposit charge.
 */
public record CreateLeaseRequest(
        @NotNull Long unitId,
        LocalDate startDate,
        LocalDate endDate,
        @DecimalMin("0.0") BigDecimal rentAmount,
        @DecimalMin("0.0") BigDecimal securityDeposit,
        @NotEmpty List<Long> tenantIds) {
}
