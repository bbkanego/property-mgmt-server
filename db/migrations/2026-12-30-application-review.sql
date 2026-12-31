-- =============================================================================
-- Migration: application review record (comment + reasons)
-- Date:      2026-12-30
-- Target:    property_management schema (live seerworksdb, applied manually)
--
-- Run once, before deploying the server build that expects these columns:
--   applications.review_comment — reviewer comment captured with a
--     decision; REQUIRED (service-validated) when an application is
--     rejected or withdrawn, optional on approval.
--   applications.review_reasons — the multi-select reason labels behind a
--     REJECTED or WITHDRAWN decision, joined with ", " (e.g. "Bad Credit,
--     Income Insufficient"); each label is validated against the fixed
--     sets in ApplicationService.
-- Both are internal records of why staff made the call — neither is
-- returned by the API.
--
-- Idempotency: ADD COLUMN IF NOT EXISTS makes re-runs safe.
-- =============================================================================

ALTER TABLE property_management.applications
    ADD COLUMN IF NOT EXISTS review_comment VARCHAR(4000);

ALTER TABLE property_management.applications
    ADD COLUMN IF NOT EXISTS review_reasons VARCHAR(255);

COMMENT ON COLUMN property_management.applications.review_comment
    IS 'Reviewer comment captured with a decision: required (service-validated) when the application is rejected or withdrawn, optional on approval; NULL while the application is in flight. Not returned by the API.';

COMMENT ON COLUMN property_management.applications.review_reasons
    IS 'Reason labels behind a REJECTED or WITHDRAWN decision, joined with ", " (e.g. "Bad Credit, Income Insufficient"); each label is validated against the fixed sets in ApplicationService. NULL on approval and in-flight rows; not returned by the API.';
