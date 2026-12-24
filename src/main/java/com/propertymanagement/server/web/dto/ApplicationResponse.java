package com.propertymanagement.server.web.dto;

import com.propertymanagement.server.domain.Application;

/** An application as returned by the applications endpoints. */
public record ApplicationResponse(
        Long id,
        Long unitId,
        String unitNumber,
        String applicantName,
        String applicantEmail,
        String applicantPhone,
        String status) {

    public static ApplicationResponse from(Application application) {
        return new ApplicationResponse(
                application.getId(),
                application.getUnit().getId(),
                application.getUnit().getUnitNumber(),
                application.getApplicantName(),
                application.getApplicantEmail(),
                application.getApplicantPhone(),
                application.getStatus().name());
    }
}
