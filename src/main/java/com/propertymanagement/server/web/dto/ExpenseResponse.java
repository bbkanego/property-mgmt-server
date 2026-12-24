package com.propertymanagement.server.web.dto;

import com.propertymanagement.server.domain.Expense;
import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * A vendor payout as returned by the expenses endpoints. The vendor name
 * rides along so payout screens render without a second call; workOrderId
 * is NULL when the expense is not tied to a work order.
 */
public record ExpenseResponse(
        Long id,
        Long vendorId,
        String vendorName,
        Long workOrderId,
        String description,
        BigDecimal amount,
        LocalDate expenseDate,
        String invoiceNumber) {

    public static ExpenseResponse from(Expense expense) {
        return new ExpenseResponse(
                expense.getId(),
                expense.getVendor().getId(),
                expense.getVendor().getName(),
                expense.getWorkOrder() == null ? null : expense.getWorkOrder().getId(),
                expense.getDescription(),
                expense.getAmount(),
                expense.getExpenseDate(),
                expense.getInvoiceNumber());
    }
}
