package com.propertymanagement.server.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

/**
 * PATCH /api/work-orders/{id}/status body. The value pattern covers every
 * enum constant; the service layer then applies the lifecycle rules
 * (OPEN → IN_PROGRESS → COMPLETED, CANCELLED until completion; terminal
 * states never change).
 */
public record UpdateWorkOrderStatusRequest(
        @NotBlank @Pattern(regexp = "OPEN|IN_PROGRESS|COMPLETED|CANCELLED") String status) {
}
