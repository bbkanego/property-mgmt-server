package com.propertymanagement.server.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

/**
 * PATCH /api/units/{id}/status body. The value pattern covers every enum
 * constant; the service layer then applies the business rules (OCCUPIED is
 * lease-driven, VACANT requires no active lease).
 */
public record UpdateUnitStatusRequest(
        @NotBlank @Pattern(regexp = "VACANT|OCCUPIED|MAINTENANCE") String status) {
}
