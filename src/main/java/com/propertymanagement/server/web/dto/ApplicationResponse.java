package com.propertymanagement.server.web.dto;

import com.propertymanagement.server.domain.Application;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * An application as returned by the applications endpoints. Intake details
 * (move-in date, household, employment, emergency contact) are included and
 * NULL when they were not collected at filing.
 */
public record ApplicationResponse(
        Long id,
        Long unitId,
        String unitNumber,
        String applicantName,
        String applicantEmail,
        String applicantPhone,
        LocalDate desiredMoveInDate,
        Integer householdAdults,
        Integer householdChildren,
        Integer householdPets,
        String employer,
        BigDecimal annualIncome,
        String emergencyContactName,
        String emergencyContactRelationship,
        String emergencyContactPhone,
        String status) {

    public static ApplicationResponse from(Application application) {
        return new ApplicationResponse(
                application.getId(),
                application.getUnit().getId(),
                application.getUnit().getUnitNumber(),
                application.getApplicantName(),
                application.getApplicantEmail(),
                application.getApplicantPhone(),
                application.getDesiredMoveInDate(),
                application.getHouseholdAdults(),
                application.getHouseholdChildren(),
                application.getHouseholdPets(),
                application.getEmployer(),
                application.getAnnualIncome(),
                application.getEmergencyContactName(),
                application.getEmergencyContactRelationship(),
                application.getEmergencyContactPhone(),
                application.getStatus().name());
    }
}
