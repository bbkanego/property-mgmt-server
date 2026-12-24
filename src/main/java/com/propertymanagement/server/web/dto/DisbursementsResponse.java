package com.propertymanagement.server.web.dto;

import java.util.List;

/**
 * GET /api/disbursements payload — the payout list under a "disbursements"
 * envelope, so a future batch field (totals, paging) can be added without
 * breaking clients.
 */
public record DisbursementsResponse(List<DisbursementResponse> disbursements) {
}
