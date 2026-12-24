package com.propertymanagement.server.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.Set;

/**
 * Money received under a lease contract. ERD: Lease → Payment is one-to-many
 * (financials tie to the contract, not the person).
 *
 * Payment ↔ Charge is many-to-many (payment_charges join table, owned
 * here): one payment can settle several charges (a single check covering
 * rent plus a late fee), and may also stand alone (e.g. an advance payment
 * not yet tied to any charge row).
 */
@Entity
@Table(name = "payments")
public class Payment extends BaseEntity {

    @ManyToOne(optional = false)
    @JoinColumn(name = "lease_id", nullable = false)
    private Lease lease;

    /** The charges this payment settles (empty for a stand-alone payment). */
    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(
            name = "payment_charges",
            joinColumns = @JoinColumn(name = "payment_id", nullable = false),
            inverseJoinColumns = @JoinColumn(name = "charge_id", nullable = false))
    private Set<Charge> charges = new HashSet<>();

    @Column(name = "amount", precision = 12, scale = 2, nullable = false)
    private BigDecimal amount;

    @Column(name = "paid_on", nullable = false)
    private LocalDate paidOn;

    @Enumerated(EnumType.STRING)
    @Column(name = "payment_method", nullable = false, length = 32)
    private PaymentMethod paymentMethod;

    /** Receipt / check / transaction reference, when available. */
    @Column(name = "reference", length = 64)
    private String reference;

    protected Payment() {
        // JPA.
    }

    public Payment(Lease lease, Set<Charge> charges, BigDecimal amount, LocalDate paidOn,
                   PaymentMethod paymentMethod, String reference) {
        if (lease == null || amount == null || paidOn == null || paymentMethod == null) {
            throw new IllegalArgumentException("lease, amount, paidOn and paymentMethod are required");
        }
        this.lease = lease;
        this.charges = charges == null ? new HashSet<>() : new HashSet<>(charges);
        this.amount = amount;
        this.paidOn = paidOn;
        this.paymentMethod = paymentMethod;
        this.reference = reference;
    }

    public Lease getLease() {
        return lease;
    }

    public Set<Charge> getCharges() {
        return charges;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public void setAmount(BigDecimal amount) {
        this.amount = amount;
    }

    public LocalDate getPaidOn() {
        return paidOn;
    }

    public void setPaidOn(LocalDate paidOn) {
        this.paidOn = paidOn;
    }

    public PaymentMethod getPaymentMethod() {
        return paymentMethod;
    }

    public void setPaymentMethod(PaymentMethod paymentMethod) {
        this.paymentMethod = paymentMethod;
    }

    public String getReference() {
        return reference;
    }

    public void setReference(String reference) {
        this.reference = reference;
    }

    @Override
    public String toString() {
        return "Payment{id=" + getId() + ", leaseId=" + (lease == null ? null : lease.getId())
                + ", amount=" + amount + ", paidOn=" + paidOn
                + ", method=" + paymentMethod + ", charges=" + charges.size() + "}";
    }
}
