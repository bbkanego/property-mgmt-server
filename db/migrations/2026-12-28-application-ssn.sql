-- =============================================================================
-- Migration: application SSN (encrypted at rest)
-- Date:      2026-12-28
-- Target:    property_management schema (live seerworksdb, applied manually)
--
-- Run once, before deploying the server build that expects this column:
--   applications.ssn — applicant SSN, stored as AES-GCM ciphertext
--   (base64 of IV || ciphertext || tag, see SsnConverter), never plaintext,
--   and never returned by the API. Optional: filings without an SSN stay
--   allowed, and applications already on file remain valid.
--
-- Idempotency: ADD COLUMN IF NOT EXISTS makes re-runs safe.
-- =============================================================================

ALTER TABLE property_management.applications
    ADD COLUMN IF NOT EXISTS ssn VARCHAR(255);

COMMENT ON COLUMN property_management.applications.ssn
    IS 'Applicant SSN, encrypted at rest with AES-GCM (base64 of IV || ciphertext || tag — never plaintext) and never returned by the API; NULL when not provided.';