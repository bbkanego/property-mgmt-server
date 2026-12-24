package com.propertymanagement.server.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * An amount owed under a lease contract (rent, late fee, deposit, ...).
 * ERD: Lease → Charge is one-to-many — financials tie to the contract, not
 * to the person, so the ledger is unaffected by tenant turnover.
 *
 * An OPEN charge whose dueDate has passed is overdue (derived, not stored).
 *
 * frequency (see ChargeFrequency) marks rent-like charges that repeat on a
 * cadence; the service layer materializes each occurrence as its own row.
 */
@Entity
@Table(name = "charges")
public class Charge extends BaseEntity {

    @ManyToOne(optional = false)
    @JoinColumn(name = "lease_id", nullable = false)
    private Lease lease;

    @Column(name = "description", nullable = false, length = 255)
    private String description;

    @Column(name = "amount", precision = 12, scale = 2, nullable = false)
    private BigDecimal amount;

    @Column(name = "due_date", nullable = false)
    private LocalDate dueDate;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 16)
    private ChargeStatus status;

    /** Recurrence cadence; ONE_TIME (the default) never repeats. */
    @Enumerated(EnumType.STRING)
    @Column(name = "frequency", nullable = false, length = 16)
    private ChargeFrequency frequency;

    protected Charge() {
        // JPA.
    }

    public Charge(Lease lease, String description, BigDecimal amount, LocalDate dueDate) {
        this(lease, description, amount, dueDate, ChargeStatus.OPEN, ChargeFrequency.ONE_TIME);
    }

    public Charge(Lease lease, String description, BigDecimal amount, LocalDate dueDate, ChargeStatus status) {
        this(lease, description, amount, dueDate, status, ChargeFrequency.ONE_TIME);
    }

    public Charge(Lease lease, String description, BigDecimal amount, LocalDate dueDate,
                  ChargeStatus status, ChargeFrequency frequency) {
        if (lease == null || description == null || amount == null || dueDate == null
                || status == null || frequency == null) {
            throw new IllegalArgumentException(
                    "lease, description, amount, dueDate, status and frequency are required");
        }
        this.lease = lease;
        this.description = description;
        this.amount = amount;
        this.dueDate = dueDate;
        this.status = status;
        this.frequency = frequency;
    }

    public boolean isOverdue(LocalDate today) {
        return status == ChargeStatus.OPEN && today != null && dueDate.isBefore(today);
    }

    public Lease getLease() {
        return lease;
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

    public LocalDate getDueDate() {
        return dueDate;
    }

    public void setDueDate(LocalDate dueDate) {
        this.dueDate = dueDate;
    }

    public ChargeStatus getStatus() {
        return status;
    }

    public void setStatus(ChargeStatus status) {
        this.status = status;
    }

    public ChargeFrequency getFrequency() {
        return frequency;
    }

    public void setFrequency(ChargeFrequency frequency) {
        this.frequency = frequency;
    }

    @Override
    public String toString() {
        return "Charge{id=" + getId() + ", leaseId=" + (lease == null ? null : lease.getId())
                + ", description='" + description + "', amount=" + amount
                + ", dueDate=" + dueDate + ", status=" + status
                + ", frequency=" + frequency + "}";
    }
}
