package com.propertymanagement.server.web.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * POST /api/expenses body — money paid out to a vendor.
 *
 * vendorId is required; workOrderId is optional (costs incurred directly,
 * e.g. a call about a job that was never ticketed). expenseDate defaults
 * to today; invoiceNumber is the vendor receipt number when available.
 */
public record CreateExpenseRequest(
        @NotNull Long vendorId,
        Long workOrderId,
        @NotBlank @Size(max = 255) String description,
        @NotNull @DecimalMin("0.00") BigDecimal amount,
        LocalDate expenseDate,
        @Size(max = 64) String invoiceNumber) {
}
