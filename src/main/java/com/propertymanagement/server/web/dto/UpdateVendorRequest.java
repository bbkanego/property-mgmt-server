package com.propertymanagement.server.web.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Size;

/**
 * PATCH /api/vendors/{id} body. Every field is optional; omitted (null) fields
 * are left unchanged. An empty-string name is ignored — name cannot be
 * cleared.
 */
public record UpdateVendorRequest(
        @Size(max = 125) String name,
        @Email @Size(max = 255) String email,
        @Size(max = 32) String phone) {
}
