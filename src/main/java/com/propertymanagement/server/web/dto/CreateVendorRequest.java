package com.propertymanagement.server.web.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** POST /api/vendors body. Name is required; email/phone are optional contact details. */
public record CreateVendorRequest(
        @NotBlank @Size(max = 125) String name,
        @Email @Size(max = 255) String email,
        @Size(max = 32) String phone) {
}
