package com.propertymanagement.server.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * One money movement on a property's ledger: money in (payments received)
 * or money out (vendor expenses, owner disbursements). ERD: Property →
 * LedgerEntry is one-to-many — the ledger is per property, the natural
 * accounting boundary.
 *
 * amount is always positive; direction says which way the money moved.
 * payment / expense are optional source links — they say *why* an entry
 * exists when it was generated from a Payment or Expense row.
 */
@Entity
@Table(name = "ledger_entries")
public class LedgerEntry extends BaseEntity {

    @ManyToOne(optional = false)
    @JoinColumn(name = "property_id", nullable = false)
    private Property property;

    @Enumerated(EnumType.STRING)
    @Column(name = "direction", nullable = false, length = 16)
    private LedgerDirection direction;

    /** Always positive; direction says in vs. out. */
    @Column(name = "amount", precision = 12, scale = 2, nullable = false)
    private BigDecimal amount;

    @Column(name = "posted_on", nullable = false)
    private LocalDate postedOn;

    @Column(name = "description", length = 255)
    private String description;

    /** Set when this entry was generated from a received payment. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "payment_id")
    private Payment payment;

    /** Set when this entry was generated from a vendor expense. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "expense_id")
    private Expense expense;

    protected LedgerEntry() {
        // JPA.
    }

    public LedgerEntry(Property property, LedgerDirection direction, BigDecimal amount,
                       LocalDate postedOn, String description) {
        if (property == null || direction == null || amount == null || postedOn == null) {
            throw new IllegalArgumentException("property, direction, amount and postedOn are required");
        }
        this.property = property;
        this.direction = direction;
        this.amount = amount;
        this.postedOn = postedOn;
        this.description = description;
    }

    public Property getProperty() {
        return property;
    }

    public LedgerDirection getDirection() {
        return direction;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public void setAmount(BigDecimal amount) {
        this.amount = amount;
    }

    public LocalDate getPostedOn() {
        return postedOn;
    }

    public void setPostedOn(LocalDate postedOn) {
        this.postedOn = postedOn;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public Payment getPayment() {
        return payment;
    }

    public void setPayment(Payment payment) {
        this.payment = payment;
    }

    public Expense getExpense() {
        return expense;
    }

    public void setExpense(Expense expense) {
        this.expense = expense;
    }

    @Override
    public String toString() {
        return "LedgerEntry{id=" + getId() + ", propertyId=" + property.getId()
                + ", direction=" + direction + ", amount=" + amount
                + ", postedOn=" + postedOn + "}";
    }
}
