package com.propertymanagement.server.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * A managed property. Rendered by the dashboard's properties table; the
 * sample rows come from db/data.sql.
 *
 * status is a plain string (UI contract: "active" | "maintenance" | ...);
 * the allowed values are enforced by a CHECK constraint in db/schema.sql.
 * The units column is a denormalized count kept for the dashboard; the
 * individual units themselves live in the Unit entity (see propertyUnits
 * below).
 *
 * ERD relationships modeled here:
 *   - Owner ↔ Property many-to-many (co-owners; Property owns the join
 *     table, property_owners).
 *   - Property → Unit one-to-many (Unit.property is the owning FK).
 *   - Property → Work Order one-to-many (work orders for the property,
 *     including common-area jobs whose unit is NULL).
 *
 * Audit columns (id, createdAt, updatedAt) come from BaseEntity.
 */
@Entity
@Table(name = "properties")
public class Property extends BaseEntity {

    @Column(name = "name", nullable = false, length = 125)
    private String name;

    @Column(name = "address", nullable = false, length = 255)
    private String address;

    /**
     * Denormalized unit count shown on the dashboard — kept in sync with
     * the Unit rows by the service layer.
     */
    @Column(name = "units", nullable = false)
    private Integer units;

    @Column(name = "status", nullable = false, length = 32)
    private String status;

    /** Co-owners of this property (owning side of property_owners). */
    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(
            name = "property_owners",
            joinColumns = @JoinColumn(name = "property_id", nullable = false),
            inverseJoinColumns = @JoinColumn(name = "owner_id", nullable = false))
    private Set<Owner> owners = new HashSet<>();

    /**
     * Units in this property. Not named "units": that name is taken by the
     * denormalized count column above. Inverse of Unit.property.
     */
    @OneToMany(mappedBy = "property", fetch = FetchType.LAZY)
    private List<Unit> propertyUnits = new ArrayList<>();

    /** Work orders for this property (unit NULL = common area). */
    @OneToMany(mappedBy = "property", fetch = FetchType.LAZY)
    private List<WorkOrder> workOrders = new ArrayList<>();

    protected Property() {
        // JPA.
    }

    public Property(String name, String address, Integer units, String status) {
        this.name = name;
        this.address = address;
        this.units = units;
        this.status = status;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getAddress() {
        return address;
    }

    public void setAddress(String address) {
        this.address = address;
    }

    public Integer getUnits() {
        return units;
    }

    public void setUnits(Integer units) {
        this.units = units;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public Set<Owner> getOwners() {
        return owners;
    }

    public List<Unit> getPropertyUnits() {
        return propertyUnits;
    }

    public List<WorkOrder> getWorkOrders() {
        return workOrders;
    }

    @Override
    public String toString() {
        return "Property{id=" + getId() + ", name='" + name + "', units=" + units + ", status='" + status + "'}";
    }
}
