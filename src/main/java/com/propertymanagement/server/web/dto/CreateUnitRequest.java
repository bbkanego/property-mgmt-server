package com.propertymanagement.server.web.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

/**
 * POST /api/units body.
 *
 * bedrooms defaults to 0 (studio) when omitted; bathrooms is nullable
 * ("unknown"); monthlyRent is required (the schema demands it). status
 * defaults to VACANT — a new unit can also be flagged MAINTENANCE up front,
 * but never OCCUPIED (occupancy comes from leases).
 */
public record CreateUnitRequest(
        @NotNull Long propertyId,
        @NotBlank @Size(max = 32) String unitNumber,
        @PositiveOrZero Integer bedrooms,
        @DecimalMin("0.0") BigDecimal bathrooms,
        @NotNull @DecimalMin("0.0") BigDecimal monthlyRent,
        @Pattern(regexp = "VACANT|MAINTENANCE") String status) {
}
