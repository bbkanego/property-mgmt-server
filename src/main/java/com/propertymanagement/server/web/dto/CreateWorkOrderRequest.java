package com.propertymanagement.server.web.dto;

import com.propertymanagement.server.domain.WorkOrderPriority;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * POST /api/work-orders body — file a maintenance job.
 *
 * propertyId is required; unitId is optional (NULL = common-area job) and
 * must belong to the property. vendorId / reportedByTenantId are optional
 * (a vendor may be assigned later; management-filed jobs have no reporter).
 * priority defaults to MEDIUM; status is always OPEN — the lifecycle is
 * driven by PATCH /api/work-orders/{id}/status, never at filing time.
 */
public record CreateWorkOrderRequest(
        @NotNull Long propertyId,
        Long unitId,
        @NotBlank @Size(max = 125) String title,
        @Size(max = 1000) String description,
        WorkOrderPriority priority,
        Long vendorId,
        Long reportedByTenantId) {
}
