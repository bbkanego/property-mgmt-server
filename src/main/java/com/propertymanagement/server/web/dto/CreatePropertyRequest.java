package com.propertymanagement.server.web.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;

/**
 * POST /api/properties body.
 *
 * Every property needs at least one rentable space — even a single-family
 * home gets a single unit — so units is a required, non-empty list of
 * initial units that PropertyService.create() materializes in the same
 * transaction. status defaults to "active"; ownerIds links existing
 * owners (M2M) and may be omitted for a property with no owner on file yet.
 */
public record CreatePropertyRequest(
        @NotBlank @Size(max = 125) String name,
        @NotBlank @Size(max = 255) String address,
        @NotEmpty List<@Valid InitialUnit> units,
        @Pattern(regexp = "active|maintenance|inactive") String status,
        List<Long> ownerIds) {

    /**
     * One initial unit; mirrors CreateUnitRequest minus the propertyId
     * (the property is the one being created). bedrooms defaults to 0
     * (studio) when omitted; bathrooms is nullable ("unknown"); monthlyRent
     * is required; status defaults to VACANT — OCCUPIED is lease-driven and
     * never set here.
     */
    public record InitialUnit(
            @NotBlank @Size(max = 32) String unitNumber,
            @PositiveOrZero Integer bedrooms,
            @DecimalMin("0.0") BigDecimal bathrooms,
            @NotNull @DecimalMin("0.0") BigDecimal monthlyRent,
            @Pattern(regexp = "VACANT|MAINTENANCE") String status) {
    }
}
