package com.propertymanagement.server.web.dto;

import com.propertymanagement.server.domain.PaymentMethod;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * POST /api/payments body — record money received under a lease contract.
 *
 * paidOn defaults to today. chargeIds names the charges the payment
 * settles (one check may cover rent plus a late fee); omit it for a
 * stand-alone payment (e.g. an advance not yet tied to any charge row).
 * When charges are settled they must belong to this lease and still be
 * OPEN, and the payment amount must cover their total.
 */
public record CreatePaymentRequest(
        @NotNull Long leaseId,
        @NotNull @DecimalMin("0.00") BigDecimal amount,
        LocalDate paidOn,
        @NotNull PaymentMethod paymentMethod,
        @Size(max = 64) String reference,
        List<Long> chargeIds) {
}
