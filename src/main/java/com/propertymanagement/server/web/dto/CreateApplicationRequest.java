package com.propertymanagement.server.web.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * POST /api/applications body. The application starts in SUBMITTED; the
 * applicant email, phone and desired move-in date are REQUIRED at filing
 * (they were optional in earlier filings, which stay valid — see
 * UpdateApplicationRequest for contact-detail changes during screening).
 * The SSN is REQUIRED at filing, accepted with or without dashes, stored
 * encrypted at rest (SsnConverter) and never echoed in responses. The
 * remaining intake details — household composition, employment, emergency
 * contact — stay optional throughout.
 */
public record CreateApplicationRequest(
        @NotNull Long unitId,
        @NotBlank @Size(max = 125) String applicantName,
        @NotBlank @Email @Size(max = 255) String applicantEmail,
        @NotBlank @Size(max = 32) String applicantPhone,
        @NotNull LocalDate desiredMoveInDate,
        @PositiveOrZero Integer householdAdults,
        @PositiveOrZero Integer householdChildren,
        @PositiveOrZero Integer householdPets,
        @Size(max = 125) String employer,
        @PositiveOrZero BigDecimal annualIncome,
        @Size(max = 125) String emergencyContactName,
        @Size(max = 64) String emergencyContactRelationship,
        @Size(max = 32) String emergencyContactPhone,
        @NotBlank @Pattern(regexp = "^\\d{3}-?\\d{2}-?\\d{4}$") String ssn) {
}