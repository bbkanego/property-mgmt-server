-- ===========================================================================
-- Property Management Server — PostgreSQL DDL
--
-- Creates the schema the Spring Boot app reads/writes through JPA/Hibernate.
-- The application runs Hibernate in "validate" mode: it never creates or
-- alters tables — this file is the single source of truth for the schema.
--
-- Tables (in FK-safe order): users, properties, owners, tenants, vendors,
-- units, property_owners, leases, lease_tenants, charges, payments,
-- payment_charges, work_orders, expenses, applications, ledger_entries,
-- owner_disbursements.
--
-- Usage:
--   createdb property_management          (or: CREATE DATABASE ... via psql)
--   psql -d property_management -f schema.sql
-- ===========================================================================

BEGIN;

CREATE SCHEMA IF NOT EXISTS property_management;


-- ---------------------------------------------------------------------------
-- users: accounts able to authenticate against POST /api/auth/login.
-- Passwords are stored as BCrypt hashes — never plaintext.
-- role decides what the account may do (see Role): writes are restricted to
-- MANAGER/ADMIN; APPLICANT may only file and follow its own rental
-- applications; VIEWER is read-only.
-- ---------------------------------------------------------------------------
CREATE TABLE property_management.users (
    id            BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    username      VARCHAR(64)  NOT NULL UNIQUE,
    email         VARCHAR(255) UNIQUE,
    password_hash VARCHAR(100) NOT NULL,
    role          VARCHAR(16)  NOT NULL DEFAULT 'VIEWER'
                      CHECK (role IN ('ADMIN', 'MANAGER', 'VIEWER', 'APPLICANT')),
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at    TIMESTAMPTZ  NOT NULL DEFAULT now()
);

COMMENT ON TABLE  property_management.users               IS 'Accounts able to authenticate against POST /api/auth/login.';
COMMENT ON COLUMN property_management.users.password_hash IS 'BCrypt hash (strength 10+). Generate with PasswordHashGenerator.';
COMMENT ON COLUMN property_management.users.role          IS 'Access role: ADMIN, MANAGER, VIEWER or APPLICANT (see Role). Writes require MANAGER/ADMIN.';

-- ---------------------------------------------------------------------------
-- properties: managed properties rendered by the dashboard table.
-- ---------------------------------------------------------------------------
CREATE TABLE property_management.properties (
    id         BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name       VARCHAR(125) NOT NULL,
    address    VARCHAR(255) NOT NULL,
    units      INTEGER      NOT NULL CHECK (units >= 0),
    status     VARCHAR(32)  NOT NULL DEFAULT 'active'
                 CHECK (status IN ('active', 'maintenance', 'inactive')),
    created_at TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ  NOT NULL DEFAULT now()
);

COMMENT ON TABLE property_management.properties IS 'Managed properties displayed on the dashboard (GET /api/properties).';

-- The dashboard orders properties by name; this index keeps that query cheap.
CREATE INDEX idx_properties_name ON property_management.properties (name);

-- ---------------------------------------------------------------------------
-- owners / tenants / vendors: people and companies in the management loop.
-- All three share the same contact-detail shape (name, email, phone).
-- ---------------------------------------------------------------------------
CREATE TABLE property_management.owners (
    id         BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name       VARCHAR(125) NOT NULL,
    email      VARCHAR(255),
    phone      VARCHAR(32),
    created_at TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ  NOT NULL DEFAULT now()
);

COMMENT ON TABLE property_management.owners IS 'Property owners; a property may have several co-owners (property_owners).';

CREATE TABLE property_management.tenants (
    id         BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name       VARCHAR(125) NOT NULL,
    email      VARCHAR(255),
    phone      VARCHAR(32),
    created_at TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ  NOT NULL DEFAULT now()
);

COMMENT ON TABLE property_management.tenants IS 'Tenants, linked to the units they rent through lease_tenants.';

CREATE TABLE property_management.vendors (
    id         BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name       VARCHAR(125) NOT NULL,
    email      VARCHAR(255),
    phone      VARCHAR(32),
    created_at TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ  NOT NULL DEFAULT now()
);

COMMENT ON TABLE property_management.vendors IS 'Vendors assigned to work orders; their invoices become expense rows.';

-- ---------------------------------------------------------------------------
-- units: rentable spaces within a property. Every property has at least one
-- unit (even single-family homes), and unit numbers are unique per property.
-- ---------------------------------------------------------------------------
CREATE TABLE property_management.units (
    id           BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    property_id  BIGINT       NOT NULL REFERENCES property_management.properties (id),
    unit_number  VARCHAR(32)  NOT NULL,
    bedrooms     INTEGER      NOT NULL CHECK (bedrooms >= 0),
    bathrooms    NUMERIC(3,1) CHECK (bathrooms >= 0),
    monthly_rent NUMERIC(12,2) NOT NULL,
    status       VARCHAR(32)  NOT NULL
                   CHECK (status IN ('VACANT', 'OCCUPIED', 'MAINTENANCE')),
    created_at   TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at   TIMESTAMPTZ  NOT NULL DEFAULT now(),

    CONSTRAINT uq_units_property_number UNIQUE (property_id, unit_number)
);

COMMENT ON TABLE  property_management.units            IS 'Rentable units; one Unit exists even for single-family homes.';
COMMENT ON COLUMN property_management.units.bedrooms   IS '0 for a studio.';
COMMENT ON COLUMN property_management.units.bathrooms  IS 'Supports half-bath counts (e.g. 2.5); NULL when unknown.';

CREATE INDEX idx_units_property ON property_management.units (property_id);

-- ---------------------------------------------------------------------------
-- property_owners: M2M between properties and owners (owning side: Property).
-- ---------------------------------------------------------------------------
CREATE TABLE property_management.property_owners (
    property_id BIGINT NOT NULL REFERENCES property_management.properties (id),
    owner_id    BIGINT NOT NULL REFERENCES property_management.owners (id),
    PRIMARY KEY (property_id, owner_id)
);

COMMENT ON TABLE property_management.property_owners IS 'Which owners co-own which properties.';

CREATE INDEX idx_property_owners_owner ON property_management.property_owners (owner_id);

-- ---------------------------------------------------------------------------
-- leases: a tenancy contract on one unit over a date window. end_date NULL
-- means open-ended (active). security_deposit is nullable (deposit waived).
-- ---------------------------------------------------------------------------
CREATE TABLE property_management.leases (
    id               BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    unit_id          BIGINT        NOT NULL REFERENCES property_management.units (id),
    start_date       DATE          NOT NULL,
    end_date         DATE          CHECK (end_date IS NULL OR end_date >= start_date),
    rent_amount      NUMERIC(12,2) NOT NULL,
    security_deposit NUMERIC(12,2) CHECK (security_deposit >= 0),
    created_at       TIMESTAMPTZ   NOT NULL DEFAULT now(),
    updated_at       TIMESTAMPTZ   NOT NULL DEFAULT now(),

    CONSTRAINT ck_leases_period CHECK (end_date IS NULL OR end_date >= start_date)
);

COMMENT ON TABLE  property_management.leases                IS 'Lease contracts per unit; end_date NULL = open-ended/active.';
COMMENT ON COLUMN property_management.leases.security_deposit IS 'NULL when the deposit was waived.';

CREATE INDEX idx_leases_unit ON property_management.leases (unit_id);

-- ---------------------------------------------------------------------------
-- lease_tenants: M2M between leases and tenants (owning side: Lease).
-- A renewal may share a tenant with a past contract (roommate changes etc.).
-- ---------------------------------------------------------------------------
CREATE TABLE property_management.lease_tenants (
    lease_id  BIGINT NOT NULL REFERENCES property_management.leases (id),
    tenant_id BIGINT NOT NULL REFERENCES property_management.tenants (id),
    PRIMARY KEY (lease_id, tenant_id)
);

COMMENT ON TABLE property_management.lease_tenants IS 'Who signed which lease; one lease may carry several tenants.';

CREATE INDEX idx_lease_tenants_tenant ON property_management.lease_tenants (tenant_id);

-- ---------------------------------------------------------------------------
-- charges: money owed under a lease. frequency marks rent-like charges that
-- repeat (service layer materializes each occurrence as its own row);
-- ONE_TIME charges never repeat (late fees, one-off charges).
-- ---------------------------------------------------------------------------
CREATE TABLE property_management.charges (
    id          BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    lease_id    BIGINT        NOT NULL REFERENCES property_management.leases (id),
    description VARCHAR(255)  NOT NULL,
    amount      NUMERIC(12,2) NOT NULL CHECK (amount >= 0),
    due_date    DATE          NOT NULL,
    status      VARCHAR(16)   NOT NULL
                  CHECK (status IN ('OPEN', 'PAID', 'VOID')),
    frequency   VARCHAR(16)   NOT NULL DEFAULT 'ONE_TIME'
                  CHECK (frequency IN ('ONE_TIME', 'MONTHLY', 'QUARTERLY', 'ANNUAL')),
    created_at  TIMESTAMPTZ   NOT NULL DEFAULT now(),
    updated_at  TIMESTAMPTZ   NOT NULL DEFAULT now()
);

COMMENT ON TABLE  property_management.charges              IS 'Charges owed under a lease; OPEN charges past due_date are overdue.';
COMMENT ON COLUMN property_management.charges.frequency    IS 'Recurrence cadence; ONE_TIME (default) never repeats.';

CREATE INDEX idx_charges_lease ON property_management.charges (lease_id);
CREATE INDEX idx_charges_status_due ON property_management.charges (status, due_date);

-- ---------------------------------------------------------------------------
-- payments: money received against a lease. payment_charges links each
-- payment to every charge it settles — one check may cover rent + a fee,
-- and stand-alone advance payments settle no charge at all.
-- ---------------------------------------------------------------------------
CREATE TABLE property_management.payments (
    id             BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    lease_id       BIGINT       NOT NULL REFERENCES property_management.leases (id),
    amount         NUMERIC(12,2) NOT NULL CHECK (amount >= 0),
    paid_on        DATE         NOT NULL,
    payment_method VARCHAR(32)  NOT NULL
                     CHECK (payment_method IN ('CASH', 'CARD', 'CHECK', 'BANK_TRANSFER', 'ONLINE')),
    reference      VARCHAR(64),
    created_at     TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at     TIMESTAMPTZ  NOT NULL DEFAULT now()
);

COMMENT ON TABLE  property_management.payments IS 'Money received under a lease; see payment_charges for what it settled.';
COMMENT ON COLUMN property_management.payments.reference IS 'Bank/check reference, when available.';

CREATE INDEX idx_payments_lease ON property_management.payments (lease_id);
CREATE INDEX idx_payments_paid_on ON property_management.payments (paid_on);

-- ---------------------------------------------------------------------------
-- payment_charges: M2M between payments and charges (owning side: Payment).
-- Empty for stand-alone payments; several rows when one payment settles
-- several charges.
-- ---------------------------------------------------------------------------
CREATE TABLE property_management.payment_charges (
    payment_id BIGINT NOT NULL REFERENCES property_management.payments (id),
    charge_id  BIGINT NOT NULL REFERENCES property_management.charges (id),
    PRIMARY KEY (payment_id, charge_id)
);

COMMENT ON TABLE property_management.payment_charges IS 'Which charges each payment settled (Payment-owned join table).';

CREATE INDEX idx_payment_charges_charge ON property_management.payment_charges (charge_id);

-- ---------------------------------------------------------------------------
-- work_orders: maintenance jobs on a property. unit_id NULL means a
-- common-area job; vendor_id NULL means unassigned; reported_by_tenant_id
-- records which tenant reported the issue (NULL for owner-reported jobs).
-- ---------------------------------------------------------------------------
CREATE TABLE property_management.work_orders (
    id                    BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    property_id           BIGINT        NOT NULL REFERENCES property_management.properties (id),
    unit_id               BIGINT                    REFERENCES property_management.units (id),
    title                 VARCHAR(125)  NOT NULL,
    description           VARCHAR(1000),
    status                VARCHAR(32)   NOT NULL
                            CHECK (status IN ('OPEN', 'IN_PROGRESS', 'COMPLETED', 'CANCELLED')),
    priority              VARCHAR(16)   NOT NULL
                            CHECK (priority IN ('LOW', 'MEDIUM', 'HIGH')),
    vendor_id             BIGINT                    REFERENCES property_management.vendors (id),
    reported_by_tenant_id BIGINT                    REFERENCES property_management.tenants (id),
    completed_at          TIMESTAMPTZ,
    created_at            TIMESTAMPTZ   NOT NULL DEFAULT now(),
    updated_at            TIMESTAMPTZ   NOT NULL DEFAULT now()
);

COMMENT ON TABLE  property_management.work_orders                  IS 'Maintenance jobs; NULL unit_id = common area.';
COMMENT ON COLUMN property_management.work_orders.vendor_id        IS 'NULL until a vendor is assigned.';
COMMENT ON COLUMN property_management.work_orders.reported_by_tenant_id IS 'NULL for owner-reported jobs.';
COMMENT ON COLUMN property_management.work_orders.completed_at     IS 'Stamped when status becomes COMPLETED.';

CREATE INDEX idx_work_orders_property ON property_management.work_orders (property_id);
CREATE INDEX idx_work_orders_status   ON property_management.work_orders (status);
CREATE INDEX idx_work_orders_vendor   ON property_management.work_orders (vendor_id);
CREATE INDEX idx_work_orders_reporter ON property_management.work_orders (reported_by_tenant_id);

-- ---------------------------------------------------------------------------
-- expenses: vendor invoice rows against a work order. vendor is required;
-- work_order is NULL for expenses not tied to a job.
-- ---------------------------------------------------------------------------
CREATE TABLE property_management.expenses (
    id             BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    vendor_id      BIGINT       NOT NULL REFERENCES property_management.vendors (id),
    work_order_id  BIGINT                   REFERENCES property_management.work_orders (id),
    description    VARCHAR(255) NOT NULL,
    amount         NUMERIC(12,2) NOT NULL CHECK (amount >= 0),
    expense_date   DATE         NOT NULL,
    invoice_number VARCHAR(64),
    created_at     TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at     TIMESTAMPTZ  NOT NULL DEFAULT now()
);

COMMENT ON TABLE property_management.expenses IS 'Vendor invoices/expenses; NULL work_order_id = not tied to a job.';

CREATE INDEX idx_expenses_vendor     ON property_management.expenses (vendor_id);
CREATE INDEX idx_expenses_work_order ON property_management.expenses (work_order_id);

-- ---------------------------------------------------------------------------
-- applications: rental applications (prospects). The applicant is captured
-- as contact details — they become a Tenant only once APPROVED, at which
-- point the service layer creates the Tenant and Lease.
-- applicant_user_id links the application to the account that filed it (set
-- when an APPLICANT-role user submits through the API); NULL for filings
-- made on behalf of a prospect without an account.
-- ---------------------------------------------------------------------------
CREATE TABLE property_management.applications (
    id                          BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    unit_id                     BIGINT       NOT NULL REFERENCES property_management.units (id),
    applicant_user_id           BIGINT       REFERENCES property_management.users (id),
    applicant_name              VARCHAR(125) NOT NULL,
    applicant_email             VARCHAR(255),
    applicant_phone             VARCHAR(32),
    ssn                         VARCHAR(255),
    desired_move_in_date        DATE,
    household_adults            INTEGER CHECK (household_adults IS NULL OR household_adults >= 0),
    household_children          INTEGER CHECK (household_children IS NULL OR household_children >= 0),
    household_pets              INTEGER CHECK (household_pets IS NULL OR household_pets >= 0),
    employer                    VARCHAR(125),
    annual_income               NUMERIC(12,2) CHECK (annual_income IS NULL OR annual_income >= 0),
    emergency_contact_name      VARCHAR(125),
    emergency_contact_relationship VARCHAR(64),
    emergency_contact_phone     VARCHAR(32),
    review_comment              VARCHAR(4000),
    review_reasons              VARCHAR(255),
    status                      VARCHAR(16)  NOT NULL DEFAULT 'SUBMITTED'
                                CHECK (status IN ('SUBMITTED', 'SCREENING', 'APPROVED', 'REJECTED', 'WITHDRAWN')),
    created_at                  TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at                  TIMESTAMPTZ  NOT NULL DEFAULT now()
);

COMMENT ON TABLE  property_management.applications IS 'Rental applications per unit; applicant email/phone/desired move-in date/ssn are required at filing (columns stay nullable for applications on file from before the requirement), ssn is stored encrypted, applicant_user_id links the filing account (NULL when filed on behalf).';
COMMENT ON COLUMN property_management.applications.applicant_user_id IS 'The users.id that filed this application, when the applicant has an account; NULL otherwise.';
COMMENT ON COLUMN property_management.applications.ssn IS 'Applicant SSN, encrypted at rest with AES-GCM (base64 of IV || ciphertext || tag — never plaintext) and never returned by the API; required at filing for new applications (NULL on rows filed before the requirement).';
COMMENT ON COLUMN property_management.applications.desired_move_in_date IS 'Date the applicant hopes to move in (LocalDate); required at filing for new applications (column nullable for rows filed before the requirement).';
COMMENT ON COLUMN property_management.applications.household_adults IS 'Adults in the applying household; NULL when not collected.';
COMMENT ON COLUMN property_management.applications.household_children IS 'Children in the applying household; NULL when not collected.';
COMMENT ON COLUMN property_management.applications.household_pets IS 'Pets in the applying household; NULL when not collected.';
COMMENT ON COLUMN property_management.applications.employer IS 'Applicant employer, when employment details were collected; NULL otherwise.';
COMMENT ON COLUMN property_management.applications.annual_income IS 'Applicant annual income in USD (positive, 2 decimal places); NULL when not collected.';
COMMENT ON COLUMN property_management.applications.emergency_contact_name IS 'Emergency contact full name; NULL when not collected.';
COMMENT ON COLUMN property_management.applications.emergency_contact_relationship IS 'Emergency contact relationship to the applicant (e.g. spouse, sibling); NULL when not collected.';
COMMENT ON COLUMN property_management.applications.emergency_contact_phone IS 'Emergency contact phone number; NULL when not collected.';
COMMENT ON COLUMN property_management.applications.review_comment IS 'Reviewer comment captured with a decision: required (service-validated) when the application is rejected or withdrawn, optional on approval; NULL while the application is in flight. Not returned by the API.';
COMMENT ON COLUMN property_management.applications.review_reasons IS 'Reason labels behind a REJECTED or WITHDRAWN decision, joined with ", " (e.g. "Bad Credit, Income Insufficient"); each label is validated against the fixed sets in ApplicationService. NULL on approval and in-flight rows; not returned by the API.';

CREATE INDEX idx_applications_unit          ON property_management.applications (unit_id);
CREATE INDEX idx_applications_status        ON property_management.applications (status);
CREATE INDEX idx_applications_applicant_user ON property_management.applications (applicant_user_id);

-- ---------------------------------------------------------------------------
-- ledger_entries: money movements on a property's ledger — MONEY_IN
-- (payments received) or MONEY_OUT (vendor expenses, owner payouts).
-- amount is always positive; direction says which way it moved. payment /
-- expense are optional source links explaining why an entry exists.
-- ---------------------------------------------------------------------------
CREATE TABLE property_management.ledger_entries (
    id          BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    property_id BIGINT        NOT NULL REFERENCES property_management.properties (id),
    direction   VARCHAR(16)   NOT NULL
                  CHECK (direction IN ('MONEY_IN', 'MONEY_OUT')),
    amount      NUMERIC(12,2) NOT NULL CHECK (amount > 0),
    posted_on   DATE          NOT NULL,
    description VARCHAR(255),
    payment_id  BIGINT                REFERENCES property_management.payments (id),
    expense_id  BIGINT                REFERENCES property_management.expenses (id),
    created_at  TIMESTAMPTZ   NOT NULL DEFAULT now(),
    updated_at  TIMESTAMPTZ   NOT NULL DEFAULT now()
);

COMMENT ON TABLE  property_management.ledger_entries             IS 'Per-property ledger; amount always positive, direction gives sign.';
COMMENT ON COLUMN property_management.ledger_entries.payment_id  IS 'Set when generated from a received payment.';
COMMENT ON COLUMN property_management.ledger_entries.expense_id  IS 'Set when generated from a vendor expense.';

CREATE INDEX idx_ledger_property_posted ON property_management.ledger_entries (property_id, posted_on);
CREATE INDEX idx_ledger_posted_on       ON property_management.ledger_entries (posted_on);

-- ---------------------------------------------------------------------------
-- owner_disbursements: payouts of a property's income share to its owner.
-- period_start/period_end delimit the income window settled (both NULL for
-- a first payout without a formal period); paid_on is when money left.
-- ---------------------------------------------------------------------------
CREATE TABLE property_management.owner_disbursements (
    id           BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    owner_id     BIGINT        NOT NULL REFERENCES property_management.owners (id),
    property_id  BIGINT        NOT NULL REFERENCES property_management.properties (id),
    amount       NUMERIC(12,2) NOT NULL CHECK (amount > 0),
    period_start DATE,
    period_end   DATE,
    paid_on      DATE          NOT NULL,
    reference    VARCHAR(64),
    created_at   TIMESTAMPTZ   NOT NULL DEFAULT now(),
    updated_at   TIMESTAMPTZ   NOT NULL DEFAULT now(),

    CONSTRAINT ck_disbursements_period CHECK (period_end IS NULL OR period_start IS NULL OR period_end >= period_start)
);

COMMENT ON TABLE  property_management.owner_disbursements            IS 'Owner payouts: one owner, one property, one period.';
COMMENT ON COLUMN property_management.owner_disbursements.reference  IS 'Bank/check reference, when available.';

CREATE INDEX idx_disbursements_owner    ON property_management.owner_disbursements (owner_id);
CREATE INDEX idx_disbursements_property ON property_management.owner_disbursements (property_id);
CREATE INDEX idx_disbursements_paid_on  ON property_management.owner_disbursements (paid_on);

COMMIT;