package com.propertymanagement.server.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.Table;
import java.util.HashSet;
import java.util.Set;

/**
 * A person renting one or more rooms under a lease. ERD: Lease ↔ Tenant is
 * many-to-many — roommates share a single lease contract, and one tenant may
 * hold leases over time (history lives on the Lease rows). The join table
 * (lease_tenants) is owned by the Lease side.
 */
@Entity
@Table(name = "tenants")
public class Tenant extends BaseEntity {

    @Column(name = "name", nullable = false, length = 125)
    private String name;

    @Column(name = "email", length = 255)
    private String email;

    @Column(name = "phone", length = 32)
    private String phone;

    /** Inverse of Lease.tenants (the owning side of the join table). */
    @ManyToMany(mappedBy = "tenants", fetch = FetchType.LAZY)
    private Set<Lease> leases = new HashSet<>();

    protected Tenant() {
        // JPA.
    }

    public Tenant(String name, String email, String phone) {
        this.name = name;
        this.email = email;
        this.phone = phone;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getPhone() {
        return phone;
    }

    public void setPhone(String phone) {
        this.phone = phone;
    }

    public Set<Lease> getLeases() {
        return leases;
    }

    @Override
    public String toString() {
        return "Tenant{id=" + getId() + ", name='" + name + "'}";
    }
}
