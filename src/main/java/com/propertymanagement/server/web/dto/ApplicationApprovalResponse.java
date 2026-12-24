package com.propertymanagement.server.web.dto;

/**
 * Result of PATCH /api/applications/{id}/approve — the three rows created by
 * the approval, in one payload: the application (now APPROVED), the Tenant
 * converted from the applicant, and the Lease signed on their behalf.
 */
public record ApplicationApprovalResponse(
        ApplicationResponse application,
        TenantResponse tenant,
        LeaseResponse lease) {
}
