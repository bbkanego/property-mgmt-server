-- =============================================================================
-- Migration: applicant role + application/applicant linkage
-- Date:      2026-12-24
-- Target:    property_management schema (live seerworksdb, applied manually)
--
-- Run once, before deploying the server build that expects these columns:
--   1. users.role          — access role column (ADMIN/MANAGER/VIEWER/APPLICANT)
--   2. applications.applicant_user_id — links an application to the account
--      that filed it (NULL for filings made on behalf of a prospect).
--
-- Idempotency: ADD COLUMN IF NOT EXISTS / DO $$ guards make re-runs safe.
-- =============================================================================

-- ---------------------------------------------------------------------------
-- 1. users.role
-- ---------------------------------------------------------------------------
ALTER TABLE property_management.users
    ADD COLUMN IF NOT EXISTS role VARCHAR(16) NOT NULL DEFAULT 'VIEWER'
        CHECK (role IN ('ADMIN', 'MANAGER', 'VIEWER', 'APPLICANT'));

COMMENT ON COLUMN property_management.users.role
    IS 'Access role: ADMIN, MANAGER, VIEWER or APPLICANT (see Role). Writes require MANAGER/ADMIN.';

-- Backfill roles for the pre-existing seed accounts (safe to re-run: only
-- touches rows that still carry the column default).
UPDATE property_management.users SET role = 'ADMIN'   WHERE username = 'admin'   AND role = 'VIEWER';
UPDATE property_management.users SET role = 'MANAGER' WHERE username = 'manager' AND role = 'VIEWER';
UPDATE property_management.users SET role = 'VIEWER'  WHERE username = 'viewer';

-- ---------------------------------------------------------------------------
-- 2. applications.applicant_user_id
-- ---------------------------------------------------------------------------
ALTER TABLE property_management.applications
    ADD COLUMN IF NOT EXISTS applicant_user_id BIGINT
        REFERENCES property_management.users (id);

COMMENT ON COLUMN property_management.applications.applicant_user_id
    IS 'The users.id that filed this application, when the applicant has an account; NULL otherwise.';

CREATE INDEX IF NOT EXISTS idx_applications_applicant_user
    ON property_management.applications (applicant_user_id);

-- ---------------------------------------------------------------------------
-- 3. Optional: demo applicant account for local testing.
--    Adjust or delete the hash/username before any shared environment.
--    (Credentials mirror db/data.sql: applicant / applicant-password.)
--    setval first: rows inserted with explicit ids (OVERRIDING SYSTEM VALUE,
--    as db/data.sql does) can leave the identity sequence behind MAX(id),
--    which would make this plain INSERT collide on the primary key.
-- ---------------------------------------------------------------------------
SELECT setval(pg_get_serial_sequence('property_management.users', 'id'),
              (SELECT COALESCE(MAX(id), 1) FROM property_management.users));

-- created_at/updated_at omitted on purpose: the columns default to now().
INSERT INTO property_management.users (username, email, password_hash, role)
SELECT 'applicant', 'applicant@propmax.example.com',
       '$2a$10$RRug8KoyO.kLZrhPjyHYOukbaj1wPAZxAo/mriF.olqz380oaVJwS', 'APPLICANT'
WHERE NOT EXISTS (SELECT 1 FROM property_management.users WHERE username = 'applicant');


