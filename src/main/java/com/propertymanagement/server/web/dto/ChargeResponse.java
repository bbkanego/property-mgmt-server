package com.propertymanagement.server.web.dto;

import com.propertymanagement.server.domain.Charge;
import com.propertymanagement.server.domain.ChargeFrequency;
import com.propertymanagement.server.domain.ChargeStatus;
import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * A charge owed under a lease as returned by the charges endpoints. The
 * property/unit labels are embedded so AR screens render without a second
 * call; `overdue` is derived (OPEN and past due as of today), not stored.
 */
public record ChargeResponse(
        Long id,
        Long leaseId,
        String propertyName,
        String unitNumber,
        String description,
        BigDecimal amount,
        LocalDate dueDate,
        ChargeStatus status,
        ChargeFrequency frequency,
        boolean overdue) {

    public static ChargeResponse from(Charge charge) {
        return new ChargeResponse(
                charge.getId(),
                charge.getLease().getId(),
                charge.getLease().getUnit().getProperty().getName(),
                charge.getLease().getUnit().getUnitNumber(),
                charge.getDescription(),
                charge.getAmount(),
                charge.getDueDate(),
                charge.getStatus(),
                charge.getFrequency(),
                charge.isOverdue(LocalDate.now()));
    }
}
