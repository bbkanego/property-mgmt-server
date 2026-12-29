-- =============================================================================
-- Migration: application intake details (filing-form enrichment)
-- Date:      2026-12-28
-- Target:    property_management schema (live seerworksdb, applied manually)
--
-- Run once, before deploying the server build that expects these columns:
--   1. applications.desired_move_in_date    — hoped move-in date at filing
--   2. applications.household_*             — adults / children / pets counts
--   3. applications.employer + annual_income — employment details
--   4. applications.emergency_contact_*     — name / relationship / phone
--
-- All nullable: applications already on file stay valid, and filings that
-- skip the new fields remain allowed (mirrors applicant_email/phone policy).
--
-- Idempotency: ADD COLUMN IF NOT EXISTS makes re-runs safe.
-- =============================================================================

-- ---------------------------------------------------------------------------
-- 1. Desired move-in date
-- ---------------------------------------------------------------------------
ALTER TABLE property_management.applications
    ADD COLUMN IF NOT EXISTS desired_move_in_date DATE;

COMMENT ON COLUMN property_management.applications.desired_move_in_date
    IS 'Date the applicant hopes to move in (LocalDate); NULL when not stated at filing.';

-- ---------------------------------------------------------------------------
-- 2. Household composition
-- ---------------------------------------------------------------------------
ALTER TABLE property_management.applications
    ADD COLUMN IF NOT EXISTS household_adults   INTEGER CHECK (household_adults IS NULL OR household_adults >= 0),
    ADD COLUMN IF NOT EXISTS household_children INTEGER CHECK (household_children IS NULL OR household_children >= 0),
    ADD COLUMN IF NOT EXISTS household_pets     INTEGER CHECK (household_pets IS NULL OR household_pets >= 0);

COMMENT ON COLUMN property_management.applications.household_adults
    IS 'Adults in the applying household; NULL when not collected.';
COMMENT ON COLUMN property_management.applications.household_children
    IS 'Children in the applying household; NULL when not collected.';
COMMENT ON COLUMN property_management.applications.household_pets
    IS 'Pets in the applying household; NULL when not collected.';

-- ---------------------------------------------------------------------------
-- 3. Employment / income
-- ---------------------------------------------------------------------------
ALTER TABLE property_management.applications
    ADD COLUMN IF NOT EXISTS employer      VARCHAR(125),
    ADD COLUMN IF NOT EXISTS annual_income NUMERIC(12,2) CHECK (annual_income IS NULL OR annual_income >= 0);

COMMENT ON COLUMN property_management.applications.employer
    IS 'Applicant employer, when employment details were collected; NULL otherwise.';
COMMENT ON COLUMN property_management.applications.annual_income
    IS 'Applicant annual income in USD (positive, 2 decimal places); NULL when not collected.';

-- ---------------------------------------------------------------------------
-- 4. Emergency contact
-- ---------------------------------------------------------------------------
ALTER TABLE property_management.applications
    ADD COLUMN IF NOT EXISTS emergency_contact_name         VARCHAR(125),
    ADD COLUMN IF NOT EXISTS emergency_contact_relationship VARCHAR(64),
    ADD COLUMN IF NOT EXISTS emergency_contact_phone        VARCHAR(32);

COMMENT ON COLUMN property_management.applications.emergency_contact_name
    IS 'Emergency contact full name; NULL when not collected.';
COMMENT ON COLUMN property_management.applications.emergency_contact_relationship
    IS 'Emergency contact relationship to the applicant (e.g. spouse, sibling); NULL when not collected.';
COMMENT ON COLUMN property_management.applications.emergency_contact_phone
    IS 'Emergency contact phone number; NULL when not collected.';
