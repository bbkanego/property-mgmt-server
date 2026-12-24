package com.propertymanagement.server.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;

/**
 * A repair or maintenance job. ERD: Property/Unit → Work Order is
 * one-to-many — unit is NULL for common-area jobs (lobby, hallway, ...);
 * Vendor → Work Order is one-to-many — vendor is NULL until a vendor is
 * assigned. Tenant → Work Order is optional: reportedBy is set when a
 * tenant filed the job, NULL for management- or vendor-initiated work.
 *
 * Completing a work order typically generates Expense rows paid to the
 * vendor (see Expense).
 */
@Entity
@Table(name = "work_orders")
public class WorkOrder extends BaseEntity {

    @ManyToOne(optional = false)
    @JoinColumn(name = "property_id", nullable = false)
    private Property property;

    /** NULL = common-area work order (not tied to a specific unit). */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "unit_id")
    private Unit unit;

    @Column(name = "title", nullable = false, length = 125)
    private String title;

    @Column(name = "description", length = 1000)
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 32)
    private WorkOrderStatus status;

    @Enumerated(EnumType.STRING)
    @Column(name = "priority", nullable = false, length = 16)
    private WorkOrderPriority priority;

    /** NULL until a vendor is assigned (or the job is cancelled). */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "vendor_id")
    private Vendor vendor;

    /** NULL unless a tenant reported the job (tenant-reported maintenance). */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "reported_by_tenant_id")
    private Tenant reportedBy;

    /** Stamped when the job reaches COMPLETED; NULL otherwise. */
    @Column(name = "completed_at")
    private Instant completedAt;

    protected WorkOrder() {
        // JPA.
    }

    public WorkOrder(Property property, String title, String description, WorkOrderPriority priority) {
        this(property, title, description, priority, WorkOrderStatus.OPEN);
    }

    public WorkOrder(Property property, String title, String description,
                     WorkOrderPriority priority, WorkOrderStatus status) {
        if (property == null || title == null || priority == null || status == null) {
            throw new IllegalArgumentException("property, title, priority and status are required");
        }
        this.property = property;
        this.title = title;
        this.description = description;
        this.priority = priority;
        this.status = status;
    }

    public Property getProperty() {
        return property;
    }

    public void setProperty(Property property) {
        this.property = property;
    }

    public Unit getUnit() {
        return unit;
    }

    public void setUnit(Unit unit) {
        this.unit = unit;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public WorkOrderStatus getStatus() {
        return status;
    }

    public void setStatus(WorkOrderStatus status) {
        this.status = status;
    }

    public WorkOrderPriority getPriority() {
        return priority;
    }

    public void setPriority(WorkOrderPriority priority) {
        this.priority = priority;
    }

    public Vendor getVendor() {
        return vendor;
    }

    public void setVendor(Vendor vendor) {
        this.vendor = vendor;
    }

    public Tenant getReportedBy() {
        return reportedBy;
    }

    public void setReportedBy(Tenant reportedBy) {
        this.reportedBy = reportedBy;
    }

    public Instant getCompletedAt() {
        return completedAt;
    }

    public void setCompletedAt(Instant completedAt) {
        this.completedAt = completedAt;
    }

    @Override
    public String toString() {
        return "WorkOrder{id=" + getId() + ", propertyId=" + property.getId()
                + ", unitId=" + (unit == null ? null : unit.getId())
                + ", title='" + title + "', status=" + status
                + ", priority=" + priority + "}";
    }
}
