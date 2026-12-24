package com.propertymanagement.server.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import java.util.ArrayList;
import java.util.List;

/**
 * A contractor that fulfills work orders. ERD: Vendor → Work Order is
 * one-to-many; completing work orders generates Expense rows (Vendor →
 * Expense, one-to-many, also shown here as the inverse side).
 */
@Entity
@Table(name = "vendors")
public class Vendor extends BaseEntity {

    @Column(name = "name", nullable = false, length = 125)
    private String name;

    @Column(name = "email", length = 255)
    private String email;

    @Column(name = "phone", length = 32)
    private String phone;

    @OneToMany(mappedBy = "vendor", fetch = FetchType.LAZY)
    private List<WorkOrder> workOrders = new ArrayList<>();

    @OneToMany(mappedBy = "vendor", fetch = FetchType.LAZY)
    private List<Expense> expenses = new ArrayList<>();

    protected Vendor() {
        // JPA.
    }

    public Vendor(String name, String email, String phone) {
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

    public List<WorkOrder> getWorkOrders() {
        return workOrders;
    }

    public List<Expense> getExpenses() {
        return expenses;
    }

    @Override
    public String toString() {
        return "Vendor{id=" + getId() + ", name='" + name + "'}";
    }
}
