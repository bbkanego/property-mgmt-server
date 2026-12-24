package com.propertymanagement.server.domain;

/**
 * Screening lifecycle of a rental application (see Application).
 *
 * SUBMITTED  — applicant filed for a unit; nothing checked yet.
 * SCREENING  — being screened (credit, income, references, ...).
 * APPROVED   — cleared; the service layer converts it into a Tenant + Lease.
 * REJECTED   — did not clear screening.
 * WITHDRAWN  — applicant pulled out before a decision.
 */
public enum ApplicationStatus {
    SUBMITTED,
    SCREENING,
    APPROVED,
    REJECTED,
    WITHDRAWN
}
