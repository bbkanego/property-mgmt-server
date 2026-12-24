package com.propertymanagement.server.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * A rental contract for one unit, kept as history rows via the start/end
 * date paradigm:
 *
 *   - startDate is the first day of occupancy (inclusive).
 *   - endDate   is the last day of occupancy (inclusive); NULL means the
 *     lease is still active. Normally a unit has at most one active lease
 *     (enforced by the service layer, not the schema).
 *
 * ERD: Unit → Lease is one-to-many (the unit_id foreign key). Lease ↔
 * Tenant is many-to-many — roommates share one contract (lease_tenants
 * join table, owned here). Financials hang off the contract, not the
 * people: Lease → Charge and Lease → Payment are one-to-many, so the
 * ledger survives tenant turnover and lease renewals.
 */
@Entity
@Table(name = "leases")
public class Lease extends BaseEntity {

    @ManyToOne(optional = false)
    @JoinColumn(name = "unit_id", nullable = false)
    private Unit unit;

    @Column(name = "start_date", nullable = false)
    private LocalDate startDate;

    /** NULL = active lease. */
    @Column(name = "end_date")
    private LocalDate endDate;

    @Column(name = "rent_amount", precision = 12, scale = 2, nullable = false)
    private BigDecimal rentAmount;

    /** Security deposit held against the contract (returnable at move-out);
     * NULL when the deposit was waived. */
    @Column(name = "security_deposit", precision = 12, scale = 2)
    private BigDecimal securityDeposit;

    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(
            name = "lease_tenants",
            joinColumns = @JoinColumn(name = "lease_id", nullable = false),
            inverseJoinColumns = @JoinColumn(name = "tenant_id", nullable = false))
    private Set<Tenant> tenants = new HashSet<>();

    @OneToMany(mappedBy = "lease", fetch = FetchType.LAZY)
    private List<Charge> charges = new ArrayList<>();

    @OneToMany(mappedBy = "lease", fetch = FetchType.LAZY)
    private List<Payment> payments = new ArrayList<>();

    protected Lease() {
        // JPA.
    }

    public Lease(Unit unit, LocalDate startDate, LocalDate endDate, BigDecimal rentAmount) {
        this(unit, startDate, endDate, rentAmount, null);
    }

    public Lease(Unit unit, LocalDate startDate, LocalDate endDate,
                 BigDecimal rentAmount, BigDecimal securityDeposit) {
        if (unit == null || startDate == null || rentAmount == null) {
            throw new IllegalArgumentException("unit, startDate and rentAmount are required");
        }
        if (endDate != null && endDate.isBefore(startDate)) {
            throw new IllegalArgumentException("endDate (" + endDate + ") precedes startDate (" + startDate + ")");
        }
        this.unit = unit;
        this.startDate = startDate;
        this.endDate = endDate;
        this.rentAmount = rentAmount;
        this.securityDeposit = securityDeposit;
    }

    /** True while the lease has no end date — the current contract for the unit. */
    public boolean isActive() {
        return endDate == null;
    }

    /** True if the lease covers the given date (both bounds inclusive). */
    public boolean isActiveAsOf(LocalDate date) {
        if (date == null) {
            return false;
        }
        return !startDate.isAfter(date) && (endDate == null || !endDate.isBefore(date));
    }

    public Unit getUnit() {
        return unit;
    }

    public LocalDate getStartDate() {
        return startDate;
    }

    public void setStartDate(LocalDate startDate) {
        this.startDate = startDate;
    }

    public LocalDate getEndDate() {
        return endDate;
    }

    public void setEndDate(LocalDate endDate) {
        if (endDate != null && startDate != null && endDate.isBefore(startDate)) {
            throw new IllegalArgumentException("endDate (" + endDate + ") precedes startDate (" + startDate + ")");
        }
        this.endDate = endDate;
    }

    public BigDecimal getRentAmount() {
        return rentAmount;
    }

    public void setRentAmount(BigDecimal rentAmount) {
        this.rentAmount = rentAmount;
    }

    public BigDecimal getSecurityDeposit() {
        return securityDeposit;
    }

    public void setSecurityDeposit(BigDecimal securityDeposit) {
        this.securityDeposit = securityDeposit;
    }

    public Set<Tenant> getTenants() {
        return tenants;
    }

    public List<Charge> getCharges() {
        return charges;
    }

    public List<Payment> getPayments() {
        return payments;
    }

    @Override
    public String toString() {
        return "Lease{id=" + getId() + ", unitId=" + (unit == null ? null : unit.getId())
                + ", " + startDate + ".." + endDate + ", rentAmount=" + rentAmount + "}";
    }
}
