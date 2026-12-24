package com.propertymanagement.server.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.Table;
import java.util.Set;
import java.util.HashSet;

/**
 * A property owner. ERD: Owner ↔ Property is many-to-many — a property may
 * be co-owned, and one owner may hold several properties. The join table
 * (property_owners) is owned by the Property side.
 */
@Entity
@Table(name = "owners")
public class Owner extends BaseEntity {

    @Column(name = "name", nullable = false, length = 125)
    private String name;

    @Column(name = "email", length = 255)
    private String email;

    @Column(name = "phone", length = 32)
    private String phone;

    /** Inverse of Property.owners (the owning side of the join table). */
    @ManyToMany(mappedBy = "owners", fetch = FetchType.LAZY)
    private Set<Property> properties = new HashSet<>();

    protected Owner() {
        // JPA.
    }

    public Owner(String name, String email, String phone) {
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

    public Set<Property> getProperties() {
        return properties;
    }

    @Override
    public String toString() {
        return "Owner{id=" + getId() + ", name='" + name + "'}";
    }
}
