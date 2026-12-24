package com.propertymanagement.server.web.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * POST /api/disbursements body — an owner payout on one of their properties.
 *
 * ownerId and propertyId are both required and the owner must be a co-owner
 * of the property. periodStart/periodEnd delimit the income window the
 * payout settles (both optional — a first payout may have no formal period);
 * paidOn is when the money left and defaults to today; reference is the
 * payment reference when one applies.
 */
public record CreateDisbursementRequest(
        @NotNull Long ownerId,
        @NotNull Long propertyId,
        @NotNull @DecimalMin("0.00") BigDecimal amount,
        LocalDate periodStart,
        LocalDate periodEnd,
        LocalDate paidOn,
        @Size(max = 64) String reference) {
}
