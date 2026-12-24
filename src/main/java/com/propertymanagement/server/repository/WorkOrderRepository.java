package com.propertymanagement.server.repository;

import com.propertymanagement.server.domain.WorkOrder;
import com.propertymanagement.server.domain.WorkOrderStatus;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

/** Data access for the work_orders table. */
public interface WorkOrderRepository extends JpaRepository<WorkOrder, Long> {

    /** All work orders for a property (including common-area jobs). */
    List<WorkOrder> findByPropertyId(Long propertyId);

    /** Work orders for a property in a given lifecycle state. */
    List<WorkOrder> findByPropertyIdAndStatus(Long propertyId, WorkOrderStatus status);

    /** Jobs tied to one unit (unit NULL = common area, so this never
     * matches common-area work orders). */
    List<WorkOrder> findByUnitId(Long unitId);

    /** Jobs assigned to one vendor (their queue). */
    List<WorkOrder> findByVendorId(Long vendorId);

    /** Jobs a tenant reported (tenant-reported maintenance queue). */
    List<WorkOrder> findByReportedById(Long tenantId);

    /** Common-area jobs (unit IS NULL). */
    List<WorkOrder> findByUnitIsNull();

    /** Work orders in a given lifecycle state (backlog, in-progress queue). */
    List<WorkOrder> findByStatus(WorkOrderStatus status);
}
