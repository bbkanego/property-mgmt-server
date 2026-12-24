package com.propertymanagement.server.web.dto;

import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;

/**
 * PATCH /api/properties/{id} body. Every field is optional; omitted (null)
 * fields are left unchanged. A present-but-empty ownerIds list detaches all
 * owners; the denormalized units count is managed by UnitService, not here.
 */
public record UpdatePropertyRequest(
        @Size(max = 125) String name,
        @Size(max = 255) String address,
        @Pattern(regexp = "active|maintenance|inactive") String status,
        List<Long> ownerIds) {
}
