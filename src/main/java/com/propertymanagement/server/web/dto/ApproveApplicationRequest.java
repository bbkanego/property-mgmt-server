package com.propertymanagement.server.web.dto;

import jakarta.validation.constraints.Size;

/**
 * PATCH /api/applications/{id}/approve body — OPTIONAL: the endpoint
 * stays backward compatible with a body-less approve (older callers keep
 * working; the comment simply is not stored).
 *
 * comment: the reviewer's approval note, stored on the application
 * alongside the decision (review_comment). Unlike REJECTED/WITHDRAWN
 * (where the service requires a comment), approval does not enforce one —
 * the client prompts for it, but an approval without a comment is valid.
 */
public record ApproveApplicationRequest(
        @Size(max = 4000) String comment) {
}
