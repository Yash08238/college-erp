-- Phase 4: course transfer requests.
--
-- A transfer never rewrites history. The old enrollment only gains a status and an end
-- date, the new enrollment is a separate row, and every new foreign key is
-- ON DELETE RESTRICT so attendance, marks, payments and invoices can never be taken
-- along by a transfer.

CREATE TABLE transfer_requests (
    id                      BIGSERIAL PRIMARY KEY,
    student_id              BIGINT       NOT NULL,
    from_enrollment_id      BIGINT       NOT NULL,
    to_batch_id             BIGINT       NOT NULL,
    to_section_id           BIGINT       NOT NULL,
    reason                  VARCHAR(400) NOT NULL,
    status                  VARCHAR(16)  NOT NULL DEFAULT 'PENDING',
    decided_by              BIGINT,
    decided_at              TIMESTAMPTZ,
    decision_reason         VARCHAR(400),
    resulting_enrollment_id BIGINT,
    invoice_stub_ref        VARCHAR(64),
    created_at              TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at              TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT ck_transfer_requests_status
        CHECK (status IN ('PENDING', 'APPROVED', 'REJECTED')),
    CONSTRAINT ck_transfer_requests_reason
        CHECK (length(btrim(reason)) > 0),
    CONSTRAINT ck_transfer_requests_decision_reason
        CHECK (decision_reason IS NULL OR length(btrim(decision_reason)) > 0),
    -- A half-decided row is impossible: every decision column is tied to the status.
    CONSTRAINT ck_transfer_requests_decision CHECK (
        (status = 'PENDING'
            AND decided_by IS NULL
            AND decided_at IS NULL
            AND decision_reason IS NULL
            AND resulting_enrollment_id IS NULL
            AND invoice_stub_ref IS NULL)
        OR (status = 'APPROVED'
            AND decided_by IS NOT NULL
            AND decided_at IS NOT NULL
            AND resulting_enrollment_id IS NOT NULL
            AND invoice_stub_ref IS NOT NULL)
        OR (status = 'REJECTED'
            AND decided_by IS NOT NULL
            AND decided_at IS NOT NULL
            AND decision_reason IS NOT NULL
            AND resulting_enrollment_id IS NULL
            AND invoice_stub_ref IS NULL)
    ),
    CONSTRAINT fk_transfer_requests_student
        FOREIGN KEY (student_id) REFERENCES students (id) ON DELETE RESTRICT,
    CONSTRAINT fk_transfer_requests_from_enrollment
        FOREIGN KEY (from_enrollment_id) REFERENCES enrollments (id) ON DELETE RESTRICT,
    CONSTRAINT fk_transfer_requests_to_batch
        FOREIGN KEY (to_batch_id) REFERENCES batches (id) ON DELETE RESTRICT,
    CONSTRAINT fk_transfer_requests_to_section
        FOREIGN KEY (to_section_id) REFERENCES sections (id) ON DELETE RESTRICT,
    CONSTRAINT fk_transfer_requests_decided_by
        FOREIGN KEY (decided_by) REFERENCES users (id) ON DELETE RESTRICT,
    CONSTRAINT fk_transfer_requests_resulting_enrollment
        FOREIGN KEY (resulting_enrollment_id) REFERENCES enrollments (id) ON DELETE RESTRICT
);

-- The one-pending-request rule does not depend on service code being correct.
CREATE UNIQUE INDEX uq_transfer_requests_pending_per_student
    ON transfer_requests (student_id) WHERE status = 'PENDING';

CREATE INDEX idx_transfer_requests_student_id ON transfer_requests (student_id);
CREATE INDEX idx_transfer_requests_from_enrollment_id ON transfer_requests (from_enrollment_id);
CREATE INDEX idx_transfer_requests_to_batch_id ON transfer_requests (to_batch_id);
CREATE INDEX idx_transfer_requests_to_section_id ON transfer_requests (to_section_id);
CREATE INDEX idx_transfer_requests_decided_by ON transfer_requests (decided_by);
CREATE INDEX idx_transfer_requests_resulting_enrollment_id
    ON transfer_requests (resulting_enrollment_id);
CREATE INDEX idx_transfer_requests_status ON transfer_requests (status);
-- Admin queue ordering.
CREATE INDEX idx_transfer_requests_status_created_at
    ON transfer_requests (status, created_at DESC);

-- Additive: NULL means the enrollment is still open, or it predates this phase.
-- No backfill, because an invented end date would be a guess.
ALTER TABLE enrollments ADD COLUMN end_date DATE;
