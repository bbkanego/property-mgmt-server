package com.propertymanagement.server.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Money paid out to a vendor. ERD: vendors fulfill work orders and the
 * resulting payments become Expense rows — vendor is required; workOrder is
 * optional (covers costs incurred directly, e.g. a phone call about a job
 * that was never ticketed).
 *
 * The property/lease side of the cost is reachable through the work order
 * (WorkOrder.property / WorkOrder.unit).
 */
@Entity
@Table(name = "expenses")
public class Expense extends BaseEntity {

    @ManyToOne(optional = false)
    @JoinColumn(name = "vendor_id", nullable = false)
    private Vendor vendor;

    /** NULL when the expense is not tied to a work order. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "work_order_id")
    private WorkOrder workOrder;

    @Column(name = "description", nullable = false, length = 255)
    private String description;

    @Column(name = "amount", precision = 12, scale = 2, nullable = false)
    private BigDecimal amount;

    @Column(name = "expense_date", nullable = false)
    private LocalDate expenseDate;

    /** Vendor invoice / receipt number, when available. */
    @Column(name = "invoice_number", length = 64)
    private String invoiceNumber;

    protected Expense() {
        // JPA.
    }

    public Expense(Vendor vendor, WorkOrder workOrder, String description,
                   BigDecimal amount, LocalDate expenseDate, String invoiceNumber) {
        if (vendor == null || description == null || amount == null || expenseDate == null) {
            throw new IllegalArgumentException("vendor, description, amount and expenseDate are required");
        }
        this.vendor = vendor;
        this.workOrder = workOrder;
        this.description = description;
        this.amount = amount;
        this.expenseDate = expenseDate;
        this.invoiceNumber = invoiceNumber;
    }

    public Vendor getVendor() {
        return vendor;
    }

    public WorkOrder getWorkOrder() {
        return workOrder;
    }

    public void setWorkOrder(WorkOrder workOrder) {
        this.workOrder = workOrder;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public void setAmount(BigDecimal amount) {
        this.amount = amount;
    }

    public LocalDate getExpenseDate() {
        return expenseDate;
    }

    public void setExpenseDate(LocalDate expenseDate) {
        this.expenseDate = expenseDate;
    }

    public String getInvoiceNumber() {
        return invoiceNumber;
    }

    public void setInvoiceNumber(String invoiceNumber) {
        this.invoiceNumber = invoiceNumber;
    }

    @Override
    public String toString() {
        return "Expense{id=" + getId() + ", vendorId=" + vendor.getId()
                + ", workOrderId=" + (workOrder == null ? null : workOrder.getId())
                + ", amount=" + amount + ", expenseDate=" + expenseDate + "}";
    }
}
