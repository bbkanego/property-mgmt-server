package com.propertymanagement.server.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * A payout of a property's income share to its owner. ERD: Owner →
 * OwnerDisbursement and Property → OwnerDisbursement are one-to-many —
 * a payout belongs to one owner, on one property, for one period.
 *
 * periodStart/periodEnd delimit the income window the payout settles (both
 * nullable, e.g. a first payout without a formal period); paidOn is when
 * the money actually left.
 */
@Entity
@Table(name = "owner_disbursements")
public class OwnerDisbursement extends BaseEntity {

    @ManyToOne(optional = false)
    @JoinColumn(name = "owner_id", nullable = false)
    private Owner owner;

    @ManyToOne(optional = false)
    @JoinColumn(name = "property_id", nullable = false)
    private Property property;

    @Column(name = "amount", precision = 12, scale = 2, nullable = false)
    private BigDecimal amount;

    /** NULL when the payout is not tied to a formal income period. */
    @Column(name = "period_start")
    private LocalDate periodStart;

    /** NULL when the payout is not tied to a formal income period. */
    @Column(name = "period_end")
    private LocalDate periodEnd;

    @Column(name = "paid_on", nullable = false)
    private LocalDate paidOn;

    /** Bank / check reference, when available. */
    @Column(name = "reference", length = 64)
    private String reference;

    protected OwnerDisbursement() {
        // JPA.
    }

    public OwnerDisbursement(Owner owner, Property property, BigDecimal amount, LocalDate paidOn) {
        this(owner, property, amount, null, null, paidOn, null);
    }

    public OwnerDisbursement(Owner owner, Property property, BigDecimal amount,
                             LocalDate periodStart, LocalDate periodEnd, LocalDate paidOn, String reference) {
        if (owner == null || property == null || amount == null || paidOn == null) {
            throw new IllegalArgumentException("owner, property, amount and paidOn are required");
        }
        if (periodStart != null && periodEnd != null && periodEnd.isBefore(periodStart)) {
            throw new IllegalArgumentException(
                    "periodEnd (" + periodEnd + ") precedes periodStart (" + periodStart + ")");
        }
        this.owner = owner;
        this.property = property;
        this.amount = amount;
        this.periodStart = periodStart;
        this.periodEnd = periodEnd;
        this.paidOn = paidOn;
        this.reference = reference;
    }

    public Owner getOwner() {
        return owner;
    }

    public Property getProperty() {
        return property;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public void setAmount(BigDecimal amount) {
        this.amount = amount;
    }

    public LocalDate getPeriodStart() {
        return periodStart;
    }

    public void setPeriodStart(LocalDate periodStart) {
        this.periodStart = periodStart;
    }

    public LocalDate getPeriodEnd() {
        return periodEnd;
    }

    public void setPeriodEnd(LocalDate periodEnd) {
        this.periodEnd = periodEnd;
    }

    public LocalDate getPaidOn() {
        return paidOn;
    }

    public void setPaidOn(LocalDate paidOn) {
        this.paidOn = paidOn;
    }

    public String getReference() {
        return reference;
    }

    public void setReference(String reference) {
        this.reference = reference;
    }

    @Override
    public String toString() {
        return "OwnerDisbursement{id=" + getId() + ", ownerId=" + owner.getId()
                + ", propertyId=" + property.getId()
                + ", amount=" + amount + ", paidOn=" + paidOn + "}";
    }
}
