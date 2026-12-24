package com.propertymanagement.server.web.dto;

import com.propertymanagement.server.domain.OwnerDisbursement;
import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * An owner payout as returned by the disbursements endpoints. Owner and
 * property names ride along so payout screens render without follow-up
 * calls; the period fields are NULL for payouts without a formal income
 * window.
 */
public record DisbursementResponse(
        Long id,
        Long ownerId,
        String ownerName,
        Long propertyId,
        String propertyName,
        BigDecimal amount,
        LocalDate periodStart,
        LocalDate periodEnd,
        LocalDate paidOn,
        String reference) {

    public static DisbursementResponse from(OwnerDisbursement disbursement) {
        return new DisbursementResponse(
                disbursement.getId(),
                disbursement.getOwner().getId(),
                disbursement.getOwner().getName(),
                disbursement.getProperty().getId(),
                disbursement.getProperty().getName(),
                disbursement.getAmount(),
                disbursement.getPeriodStart(),
                disbursement.getPeriodEnd(),
                disbursement.getPaidOn(),
                disbursement.getReference());
    }
}
