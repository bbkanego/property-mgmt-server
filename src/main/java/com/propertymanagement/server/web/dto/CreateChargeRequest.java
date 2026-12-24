package com.propertymanagement.server.web.dto;

import com.propertymanagement.server.domain.ChargeFrequency;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * POST /api/charges body — raise an amount owed under a lease contract
 * (rent, late fee, utilities, ...).
 *
 * dueDate is required; frequency defaults to ONE_TIME. Recurring charges
 * (MONTHLY / QUARTERLY / ANNUAL) materialize `occurrences` rows up front,
 * each one month (or three/twelve months) apart — the service never
 * schedules anything in the background.
 */
public record CreateChargeRequest(
        @NotNull Long leaseId,
        @NotBlank String description,
        @NotNull @DecimalMin("0.00") BigDecimal amount,
        @NotNull LocalDate dueDate,
        ChargeFrequency frequency,
        @Min(1) @Max(120) Integer occurrences) {
}
