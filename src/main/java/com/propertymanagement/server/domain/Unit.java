package com.propertymanagement.server.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * A rentable space inside a property. ERD: Property → Unit is one-to-many
 * (Property is the owning side via the property_id foreign key; unit numbers
 * are unique within a property).
 *
 * ERD: Unit → Lease is one-to-many — leases are kept as history rows with
 * a start/end date range (see Lease.isActive()), so a unit's tenancy history
 * is simply its lease list; normally only one is active at a time.
 *
 * monthlyRent is the listing rent; the rent actually charged is captured per
 * lease (Lease.rentAmount), so past leases keep their own amounts.
 */
@Entity
@Table(
        name = "units",
        uniqueConstraints = @UniqueConstraint(
                name = "uq_units_property_number",
                columnNames = {"property_id", "unit_number"}))
public class Unit extends BaseEntity {

    @ManyToOne(optional = false)
    @JoinColumn(name = "property_id", nullable = false)
    private Property property;

    @Column(name = "unit_number", nullable = false, length = 32)
    private String unitNumber;

    /** 0 for a studio. */
    @Column(name = "bedrooms", nullable = false)
    private Integer bedrooms;

    /** Supports half-bath counts (e.g. 2.5); nullable when unknown. */
    @Column(name = "bathrooms", precision = 3, scale = 1)
    private BigDecimal bathrooms;

    @Column(name = "monthly_rent", precision = 12, scale = 2, nullable = false)
    private BigDecimal monthlyRent;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 32)
    private UnitStatus status;

    @OneToMany(mappedBy = "unit", fetch = FetchType.LAZY)
    private List<Lease> leases = new ArrayList<>();

    @OneToMany(mappedBy = "unit", fetch = FetchType.LAZY)
    private List<WorkOrder> workOrders = new ArrayList<>();

    protected Unit() {
        // JPA.
    }

    public Unit(Property property, String unitNumber, Integer bedrooms, BigDecimal bathrooms,
                BigDecimal monthlyRent, UnitStatus status) {
        this.property = property;
        this.unitNumber = unitNumber;
        this.bedrooms = bedrooms;
        this.bathrooms = bathrooms;
        this.monthlyRent = monthlyRent;
        this.status = status;
    }

    public Property getProperty() {
        return property;
    }

    public void setProperty(Property property) {
        this.property = property;
    }

    public String getUnitNumber() {
        return unitNumber;
    }

    public void setUnitNumber(String unitNumber) {
        this.unitNumber = unitNumber;
    }

    public Integer getBedrooms() {
        return bedrooms;
    }

    public void setBedrooms(Integer bedrooms) {
        this.bedrooms = bedrooms;
    }

    public BigDecimal getBathrooms() {
        return bathrooms;
    }

    public void setBathrooms(BigDecimal bathrooms) {
        this.bathrooms = bathrooms;
    }

    public BigDecimal getMonthlyRent() {
        return monthlyRent;
    }

    public void setMonthlyRent(BigDecimal monthlyRent) {
        this.monthlyRent = monthlyRent;
    }

    public UnitStatus getStatus() {
        return status;
    }

    public void setStatus(UnitStatus status) {
        this.status = status;
    }

    public List<Lease> getLeases() {
        return leases;
    }

    public List<WorkOrder> getWorkOrders() {
        return workOrders;
    }

    @Override
    public String toString() {
        return "Unit{id=" + getId() + ", propertyId="
                + (property == null ? null : property.getId())
                + ", unitNumber='" + unitNumber + "', status=" + status + "}";
    }
}
