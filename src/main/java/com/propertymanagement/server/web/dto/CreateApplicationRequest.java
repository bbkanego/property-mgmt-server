package com.propertymanagement.server.web.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * POST /api/applications body. The application starts in SUBMITTED; contact
 * details may be filled in later during screening (see UpdateApplicationRequest).
 */
public record CreateApplicationRequest(
        @NotNull Long unitId,
        @NotBlank @Size(max = 125) String applicantName,
        @Email @Size(max = 255) String applicantEmail,
        @Size(max = 32) String applicantPhone) {
}
