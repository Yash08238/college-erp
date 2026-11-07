-- ============================================================
-- V3 — Admission and initial enrollment (Phase 2)
-- PostgreSQL 16. Forward-only: never edit this file after it is applied.
-- ============================================================

-- Sequences for generated identifiers. DB-backed so two concurrent
-- approvals can never produce the same application or enrollment number.
CREATE SEQUENCE admission_number_seq START 1;
CREATE SEQUENCE student_enrollment_seq START 1;

-- ------------------------------------------------------------
-- Student profile (created only at approval, always linked to a login)
-- ------------------------------------------------------------
CREATE TABLE students (
    id                BIGSERIAL PRIMARY KEY,
    user_id           BIGINT       NOT NULL,
    enrollment_number VARCHAR(32)  NOT NULL,
    full_name         VARCHAR(120) NOT NULL,
    status            VARCHAR(16)  NOT NULL DEFAULT 'ACTIVE',
    created_at        TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at        TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT uq_students_user_id UNIQUE (user_id),
    CONSTRAINT uq_students_enrollment_number UNIQUE (enrollment_number),
    CONSTRAINT ck_students_status CHECK (status IN ('ACTIVE', 'INACTIVE')),
    CONSTRAINT fk_students_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE RESTRICT
);

CREATE INDEX idx_students_user_id ON students (user_id);
CREATE INDEX idx_students_status ON students (status);
CREATE INDEX idx_students_enrollment_number ON students (enrollment_number);

-- ------------------------------------------------------------
-- Admission applications
-- ------------------------------------------------------------
CREATE TABLE admission_applications (
    id                BIGSERIAL PRIMARY KEY,
    application_number VARCHAR(32)  NOT NULL,
    full_name         VARCHAR(120) NOT NULL,
    email             VARCHAR(255) NOT NULL,
    phone             VARCHAR(20)  NOT NULL,
    date_of_birth     DATE         NOT NULL,
    address           VARCHAR(400),
    academic_year_id  BIGINT       NOT NULL,
    program_id        BIGINT       NOT NULL,
    batch_id          BIGINT       NOT NULL,
    section_id        BIGINT       NOT NULL,
    status            VARCHAR(16)  NOT NULL DEFAULT 'SUBMITTED',
    decision_reason   VARCHAR(400),
    decided_at        TIMESTAMPTZ,
    decided_by        BIGINT,
    created_at        TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at        TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT uq_admission_applications_number UNIQUE (application_number),
    CONSTRAINT ck_admission_applications_status
        CHECK (status IN ('SUBMITTED', 'UNDER_REVIEW', 'APPROVED', 'REJECTED')),
    CONSTRAINT ck_admission_applications_phone CHECK (phone ~ '^[0-9+\-]{6,20}$'),
    CONSTRAINT ck_admission_applications_dob CHECK (date_of_birth <= CURRENT_DATE),
    CONSTRAINT ck_admission_applications_decision
        CHECK (status IN ('SUBMITTED', 'UNDER_REVIEW')
               OR (status = 'APPROVED' AND decided_at IS NOT NULL AND decided_by IS NOT NULL)
               OR (status = 'REJECTED' AND decision_reason IS NOT NULL
                   AND decided_at IS NOT NULL AND decided_by IS NOT NULL)),
    CONSTRAINT fk_admission_applications_academic_year
        FOREIGN KEY (academic_year_id) REFERENCES academic_years (id) ON DELETE RESTRICT,
    CONSTRAINT fk_admission_applications_program
        FOREIGN KEY (program_id) REFERENCES programs (id) ON DELETE RESTRICT,
    CONSTRAINT fk_admission_applications_batch
        FOREIGN KEY (batch_id) REFERENCES batches (id) ON DELETE RESTRICT,
    CONSTRAINT fk_admission_applications_section
        FOREIGN KEY (section_id) REFERENCES sections (id) ON DELETE RESTRICT,
    CONSTRAINT fk_admission_applications_decided_by
        FOREIGN KEY (decided_by) REFERENCES users (id) ON DELETE RESTRICT
);

CREATE INDEX idx_admission_applications_academic_year_id ON admission_applications (academic_year_id);
CREATE INDEX idx_admission_applications_program_id ON admission_applications (program_id);
CREATE INDEX idx_admission_applications_batch_id ON admission_applications (batch_id);
CREATE INDEX idx_admission_applications_section_id ON admission_applications (section_id);
CREATE INDEX idx_admission_applications_status ON admission_applications (status);
CREATE INDEX idx_admission_applications_email ON admission_applications (email);
CREATE INDEX idx_admission_applications_full_name ON admission_applications (full_name);

-- ------------------------------------------------------------
-- Document checklist (file references only; upload lives in a later phase)
-- ------------------------------------------------------------
CREATE TABLE admission_documents (
    id             BIGSERIAL PRIMARY KEY,
    application_id BIGINT       NOT NULL,
    document_type  VARCHAR(32)  NOT NULL,
    file_reference VARCHAR(200) NOT NULL,
    remarks        VARCHAR(400),
    verified       BOOLEAN      NOT NULL DEFAULT FALSE,
    verified_by    BIGINT,
    verified_at    TIMESTAMPTZ,
    created_at     TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at     TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT uq_admission_documents_app_type UNIQUE (application_id, document_type),
    CONSTRAINT ck_admission_documents_type
        CHECK (document_type IN ('MARKSHEET', 'ID_PROOF', 'PHOTO', 'MIGRATION', 'OTHER')),
    CONSTRAINT ck_admission_documents_verified_at CHECK (verified_at IS NULL OR verified = TRUE),
    CONSTRAINT fk_admission_documents_application
        FOREIGN KEY (application_id) REFERENCES admission_applications (id) ON DELETE CASCADE,
    CONSTRAINT fk_admission_documents_verified_by
        FOREIGN KEY (verified_by) REFERENCES users (id) ON DELETE RESTRICT
);

CREATE INDEX idx_admission_documents_application_id ON admission_documents (application_id);

-- ------------------------------------------------------------
-- Enrollments. One ACTIVE enrollment per student is a database floor,
-- not a service convention.
-- ------------------------------------------------------------
CREATE TABLE enrollments (
    id               BIGSERIAL PRIMARY KEY,
    student_id       BIGINT      NOT NULL,
    program_id       BIGINT      NOT NULL,
    batch_id         BIGINT      NOT NULL,
    section_id       BIGINT      NOT NULL,
    academic_year_id BIGINT      NOT NULL,
    status           VARCHAR(16) NOT NULL DEFAULT 'ACTIVE',
    created_at       TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at       TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT ck_enrollments_status
        CHECK (status IN ('ACTIVE', 'TRANSFERRED', 'CLOSED')),
    CONSTRAINT fk_enrollments_student
        FOREIGN KEY (student_id) REFERENCES students (id) ON DELETE RESTRICT,
    CONSTRAINT fk_enrollments_program
        FOREIGN KEY (program_id) REFERENCES programs (id) ON DELETE RESTRICT,
    CONSTRAINT fk_enrollments_batch
        FOREIGN KEY (batch_id) REFERENCES batches (id) ON DELETE RESTRICT,
    CONSTRAINT fk_enrollments_section
        FOREIGN KEY (section_id) REFERENCES sections (id) ON DELETE RESTRICT,
    CONSTRAINT fk_enrollments_academic_year
        FOREIGN KEY (academic_year_id) REFERENCES academic_years (id) ON DELETE RESTRICT
);

CREATE UNIQUE INDEX uq_enrollments_active_per_student ON enrollments (student_id) WHERE status = 'ACTIVE';
CREATE INDEX idx_enrollments_student_id ON enrollments (student_id);
CREATE INDEX idx_enrollments_program_id ON enrollments (program_id);
CREATE INDEX idx_enrollments_batch_id ON enrollments (batch_id);
CREATE INDEX idx_enrollments_section_id ON enrollments (section_id);
CREATE INDEX idx_enrollments_academic_year_id ON enrollments (academic_year_id);
CREATE INDEX idx_enrollments_status ON enrollments (status);

-- ------------------------------------------------------------
-- Minimal audit store: the approval transaction writes rows here from
-- Phase 2 on; the full audit module is generalised in Phase 8.
-- ------------------------------------------------------------
CREATE TABLE audit_entries (
    id            BIGSERIAL PRIMARY KEY,
    actor_user_id BIGINT       NOT NULL,
    action        VARCHAR(64)  NOT NULL,
    entity_type   VARCHAR(64)  NOT NULL,
    entity_id     BIGINT       NOT NULL,
    details       VARCHAR(2000) NOT NULL,
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT ck_audit_entries_action CHECK (length(btrim(action)) > 0),
    CONSTRAINT fk_audit_entries_actor FOREIGN KEY (actor_user_id) REFERENCES users (id) ON DELETE RESTRICT
);

CREATE INDEX idx_audit_entries_actor_user_id ON audit_entries (actor_user_id);
CREATE INDEX idx_audit_entries_entity ON audit_entries (entity_type, entity_id);

-- ------------------------------------------------------------
-- In-app notifications
-- ------------------------------------------------------------
CREATE TABLE notifications (
    id         BIGSERIAL PRIMARY KEY,
    user_id    BIGINT       NOT NULL,
    title      VARCHAR(120) NOT NULL,
    message    VARCHAR(500) NOT NULL,
    read_at    TIMESTAMPTZ,
    created_at TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT fk_notifications_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
);

CREATE INDEX idx_notifications_user_id ON notifications (user_id);
