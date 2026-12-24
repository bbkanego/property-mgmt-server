package com.propertymanagement.server.web.dto;

import com.propertymanagement.server.domain.Payment;
import com.propertymanagement.server.domain.PaymentMethod;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * A payment received under a lease as returned by the payments endpoints.
 * settledChargeIds lists the charge rows the payment satisfied (empty for
 * a stand-alone payment), so the settlement history renders in one pass.
 */
public record PaymentResponse(
        Long id,
        Long leaseId,
        BigDecimal amount,
        LocalDate paidOn,
        PaymentMethod paymentMethod,
        String reference,
        List<Long> settledChargeIds) {

    public static PaymentResponse from(Payment payment) {
        return new PaymentResponse(
                payment.getId(),
                payment.getLease().getId(),
                payment.getAmount(),
                payment.getPaidOn(),
                payment.getPaymentMethod(),
                payment.getReference(),
                payment.getCharges().stream()
                        .map(charge -> charge.getId())
                        .sorted()
                        .toList());
    }
}
