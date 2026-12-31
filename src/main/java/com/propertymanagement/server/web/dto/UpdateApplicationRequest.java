package com.propertymanagement.server.web.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * PATCH /api/applications/{id} body — every field is optional:
 *
 *  - status: pipeline move. Only SCREENING, REJECTED and WITHDRAWN are
 *    accepted here; APPROVED is reserved for the dedicated approve endpoint
 *    (which creates the Tenant and Lease), and terminal applications cannot
 *    change at all.
 *  - applicantEmail/applicantPhone: contact details collected during
 *    screening (the applicant becomes a Tenant on approval).
 *  - reviewComment/reviewReasons: the review record for a decision.
 *    REJECTED and WITHDRAWN REQUIRE both — a non-blank comment and at
 *    least one reason from that status's fixed label set (validated in
 *    ApplicationService, 400 otherwise) — and neither is accepted on any
 *    other move (SCREENING, or a contact-details-only patch).
 */
public record UpdateApplicationRequest(
        @Pattern(regexp = "SCREENING|REJECTED|WITHDRAWN") String status,
        @Email @Size(max = 255) String applicantEmail,
        @Size(max = 32) String applicantPhone,
        @Size(max = 4000) String reviewComment,
        List<String> reviewReasons) {
}
