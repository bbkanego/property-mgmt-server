package com.propertymanagement.server.web.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * PATCH /api/applications/{id} body — either half is optional:
 *
 *  - status: pipeline move. Only SCREENING, REJECTED and WITHDRAWN are
 *    accepted here; APPROVED is reserved for the dedicated approve endpoint
 *    (which creates the Tenant and Lease), and terminal applications cannot
 *    change at all.
 *  - applicantEmail/applicantPhone: contact details collected during
 *    screening (the applicant becomes a Tenant on approval).
 */
public record UpdateApplicationRequest(
        @Pattern(regexp = "SCREENING|REJECTED|WITHDRAWN") String status,
        @Email @Size(max = 255) String applicantEmail,
        @Size(max = 32) String applicantPhone) {
}
