package com.propertymanagement.server.web.dto;

import com.propertymanagement.server.domain.WorkOrder;
import com.propertymanagement.server.domain.WorkOrderPriority;
import com.propertymanagement.server.domain.WorkOrderStatus;
import java.time.Instant;

/**
 * A maintenance job as returned by the work-orders endpoints. Property/unit
 * and vendor/reporter labels ride along so maintenance screens render
 * without a second call; NULLs mark common-area jobs, unassigned vendors
 * and management-filed jobs.
 */
public record WorkOrderResponse(
        Long id,
        Long propertyId,
        String propertyName,
        Long unitId,
        String unitNumber,
        String title,
        String description,
        WorkOrderStatus status,
        WorkOrderPriority priority,
        Long vendorId,
        String vendorName,
        Long reportedByTenantId,
        String reportedByName,
        Instant completedAt) {

    public static WorkOrderResponse from(WorkOrder workOrder) {
        return new WorkOrderResponse(
                workOrder.getId(),
                workOrder.getProperty().getId(),
                workOrder.getProperty().getName(),
                workOrder.getUnit() == null ? null : workOrder.getUnit().getId(),
                workOrder.getUnit() == null ? null : workOrder.getUnit().getUnitNumber(),
                workOrder.getTitle(),
                workOrder.getDescription(),
                workOrder.getStatus(),
                workOrder.getPriority(),
                workOrder.getVendor() == null ? null : workOrder.getVendor().getId(),
                workOrder.getVendor() == null ? null : workOrder.getVendor().getName(),
                workOrder.getReportedBy() == null ? null : workOrder.getReportedBy().getId(),
                workOrder.getReportedBy() == null ? null : workOrder.getReportedBy().getName(),
                workOrder.getCompletedAt());
    }
}
