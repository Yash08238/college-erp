-- Phase 3: lecture sessions, attendance and attendance corrections.
--
-- Attendance is never silently overwritten: a correction adds a row to
-- attendance_corrections (and an audit entry) before the current record is moved
-- forward, so the original decision stays reconstructible.

CREATE TABLE lecture_sessions (
    id              BIGSERIAL PRIMARY KEY,
    subject_id      BIGINT      NOT NULL,
    section_id      BIGINT      NOT NULL,
    faculty_user_id BIGINT      NOT NULL,
    session_date    DATE        NOT NULL,
    start_time      TIME        NOT NULL,
    end_time        TIME        NOT NULL,
    room            VARCHAR(60) NOT NULL,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT ck_lecture_sessions_time CHECK (end_time > start_time),
    CONSTRAINT ck_lecture_sessions_room CHECK (length(btrim(room)) > 0),
    -- One section cannot sit in two lectures that start at the same moment.
    CONSTRAINT uq_lecture_sessions_section_slot
        UNIQUE (section_id, session_date, start_time),
    -- One teacher cannot start two lectures at the same moment.
    CONSTRAINT uq_lecture_sessions_faculty_slot
        UNIQUE (faculty_user_id, session_date, start_time),
    CONSTRAINT fk_lecture_sessions_subject
        FOREIGN KEY (subject_id) REFERENCES subjects (id) ON DELETE RESTRICT,
    CONSTRAINT fk_lecture_sessions_section
        FOREIGN KEY (section_id) REFERENCES sections (id) ON DELETE RESTRICT,
    CONSTRAINT fk_lecture_sessions_faculty
        FOREIGN KEY (faculty_user_id) REFERENCES users (id) ON DELETE RESTRICT
);

CREATE INDEX idx_lecture_sessions_subject_id ON lecture_sessions (subject_id);
CREATE INDEX idx_lecture_sessions_faculty_user_id ON lecture_sessions (faculty_user_id);
CREATE INDEX idx_lecture_sessions_session_date ON lecture_sessions (session_date);

CREATE TABLE attendance_records (
    id                  BIGSERIAL PRIMARY KEY,
    lecture_session_id  BIGINT      NOT NULL,
    student_id          BIGINT      NOT NULL,
    status              VARCHAR(16) NOT NULL,
    marked_by           BIGINT      NOT NULL,
    marked_at           TIMESTAMPTZ NOT NULL,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at          TIMESTAMPTZ NOT NULL DEFAULT now(),
    -- Domain invariant: one record per student per lecture session.
    CONSTRAINT uq_attendance_records_student_session
        UNIQUE (student_id, lecture_session_id),
    CONSTRAINT ck_attendance_records_status
        CHECK (status IN ('PRESENT', 'ABSENT', 'LATE')),
    CONSTRAINT fk_attendance_records_session
        FOREIGN KEY (lecture_session_id) REFERENCES lecture_sessions (id) ON DELETE RESTRICT,
    CONSTRAINT fk_attendance_records_student
        FOREIGN KEY (student_id) REFERENCES students (id) ON DELETE RESTRICT,
    CONSTRAINT fk_attendance_records_marked_by
        FOREIGN KEY (marked_by) REFERENCES users (id) ON DELETE RESTRICT
);

CREATE INDEX idx_attendance_records_session_id ON attendance_records (lecture_session_id);
CREATE INDEX idx_attendance_records_student_status ON attendance_records (student_id, status);

CREATE TABLE attendance_corrections (
    id                   BIGSERIAL PRIMARY KEY,
    attendance_record_id BIGINT       NOT NULL,
    previous_status      VARCHAR(16)  NOT NULL,
    new_status           VARCHAR(16)  NOT NULL,
    reason               VARCHAR(400) NOT NULL,
    corrected_by         BIGINT       NOT NULL,
    corrected_at         TIMESTAMPTZ  NOT NULL,
    created_at           TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at           TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT ck_attendance_corrections_changed CHECK (previous_status <> new_status),
    CONSTRAINT ck_attendance_corrections_reason CHECK (length(btrim(reason)) > 0),
    CONSTRAINT ck_attendance_corrections_previous_status
        CHECK (previous_status IN ('PRESENT', 'ABSENT', 'LATE')),
    CONSTRAINT ck_attendance_corrections_new_status
        CHECK (new_status IN ('PRESENT', 'ABSENT', 'LATE')),
    CONSTRAINT fk_attendance_corrections_record
        FOREIGN KEY (attendance_record_id) REFERENCES attendance_records (id) ON DELETE RESTRICT,
    CONSTRAINT fk_attendance_corrections_actor
        FOREIGN KEY (corrected_by) REFERENCES users (id) ON DELETE RESTRICT
);

CREATE INDEX idx_attendance_corrections_record_id
    ON attendance_corrections (attendance_record_id);

-- Idempotent low-attendance flags: at most one unread notification per
-- (user, dedupe_key). Additive and nullable, so existing rows are untouched.
ALTER TABLE notifications ADD COLUMN dedupe_key VARCHAR(120);

CREATE UNIQUE INDEX uq_notifications_unread_dedupe
    ON notifications (user_id, dedupe_key)
    WHERE dedupe_key IS NOT NULL AND read_at IS NULL;
