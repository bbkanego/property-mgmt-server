package com.propertymanagement.server.web.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * POST /api/applications body. The application starts in SUBMITTED; contact
 * details may be filled in later during screening (see UpdateApplicationRequest).
 * Intake details — desired move-in date, household composition, employment,
 * and emergency contact — are collected at filing and optional throughout,
 * mirroring the applicant email/phone policy.
 */
public record CreateApplicationRequest(
        @NotNull Long unitId,
        @NotBlank @Size(max = 125) String applicantName,
        @Email @Size(max = 255) String applicantEmail,
        @Size(max = 32) String applicantPhone,
        LocalDate desiredMoveInDate,
        @PositiveOrZero Integer householdAdults,
        @PositiveOrZero Integer householdChildren,
        @PositiveOrZero Integer householdPets,
        @Size(max = 125) String employer,
        @PositiveOrZero BigDecimal annualIncome,
        @Size(max = 125) String emergencyContactName,
        @Size(max = 64) String emergencyContactRelationship,
        @Size(max = 32) String emergencyContactPhone) {
}
