-- Phase 5: weekly timetables with conflict detection, lecture cancellation/reschedule.
--
-- A timetable is the weekly pattern for one section. Publishing it materialises the pattern as
-- ordinary lecture_sessions rows, so attendance keeps hanging off the same table it always did.
-- Everything below is additive: existing lectures default to status SCHEDULED with no slot link.

CREATE TABLE timetables (
    id           BIGSERIAL PRIMARY KEY,
    section_id   BIGINT      NOT NULL,
    status       VARCHAR(16) NOT NULL DEFAULT 'DRAFT',
    published_at TIMESTAMPTZ,
    published_by BIGINT,
    created_at   TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at   TIMESTAMPTZ NOT NULL DEFAULT now(),
    -- One weekly pattern per section; the academic year comes from section -> batch.
    CONSTRAINT uq_timetables_section UNIQUE (section_id),
    CONSTRAINT ck_timetables_status CHECK (status IN ('DRAFT', 'PUBLISHED')),
    -- A published timetable must be attributable, a draft must not look published.
    CONSTRAINT ck_timetables_publication CHECK (
        (status = 'DRAFT' AND published_at IS NULL AND published_by IS NULL)
        OR (status = 'PUBLISHED' AND published_at IS NOT NULL AND published_by IS NOT NULL)),
    CONSTRAINT fk_timetables_section
        FOREIGN KEY (section_id) REFERENCES sections (id) ON DELETE RESTRICT,
    CONSTRAINT fk_timetables_published_by
        FOREIGN KEY (published_by) REFERENCES users (id) ON DELETE RESTRICT
);

CREATE INDEX idx_timetables_published_by ON timetables (published_by);

CREATE TABLE timetable_slots (
    id              BIGSERIAL PRIMARY KEY,
    timetable_id    BIGINT      NOT NULL,
    subject_id      BIGINT      NOT NULL,
    faculty_user_id BIGINT      NOT NULL,
    -- ISO-8601: 1 = Monday ... 7 = Sunday, matching java.time.DayOfWeek.getValue().
    day_of_week     INTEGER     NOT NULL,
    start_time      TIME        NOT NULL,
    end_time        TIME        NOT NULL,
    room            VARCHAR(60) NOT NULL,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT ck_timetable_slots_day CHECK (day_of_week BETWEEN 1 AND 7),
    CONSTRAINT ck_timetable_slots_time CHECK (end_time > start_time),
    CONSTRAINT ck_timetable_slots_room CHECK (length(btrim(room)) > 0),
    -- One section cannot start two classes at the same moment on the same day.
    CONSTRAINT uq_timetable_slots_section_slot UNIQUE (timetable_id, day_of_week, start_time),
    CONSTRAINT fk_timetable_slots_timetable
        FOREIGN KEY (timetable_id) REFERENCES timetables (id) ON DELETE CASCADE,
    CONSTRAINT fk_timetable_slots_subject
        FOREIGN KEY (subject_id) REFERENCES subjects (id) ON DELETE RESTRICT,
    CONSTRAINT fk_timetable_slots_faculty
        FOREIGN KEY (faculty_user_id) REFERENCES users (id) ON DELETE RESTRICT
);

CREATE INDEX idx_timetable_slots_subject_id ON timetable_slots (subject_id);
-- Conflict lookups filter by teacher or room and a single day.
CREATE INDEX idx_timetable_slots_faculty_day ON timetable_slots (faculty_user_id, day_of_week);
CREATE INDEX idx_timetable_slots_room_day ON timetable_slots (room, day_of_week);

ALTER TABLE lecture_sessions
    ADD COLUMN timetable_slot_id BIGINT,
    ADD COLUMN status            VARCHAR(16) NOT NULL DEFAULT 'SCHEDULED',
    ADD COLUMN cancelled_reason  VARCHAR(400),
    ADD COLUMN cancelled_at      TIMESTAMPTZ;

ALTER TABLE lecture_sessions
    ADD CONSTRAINT ck_lecture_sessions_status
        CHECK (status IN ('SCHEDULED', 'CANCELLED')),
    -- A cancelled lecture must say why; a live one must not carry cancellation fields.
    ADD CONSTRAINT ck_lecture_sessions_cancellation CHECK (
        (status = 'SCHEDULED' AND cancelled_reason IS NULL AND cancelled_at IS NULL)
        OR (status = 'CANCELLED'
            AND length(btrim(cancelled_reason)) > 0
            AND cancelled_at IS NOT NULL)),
    ADD CONSTRAINT fk_lecture_sessions_timetable_slot
        FOREIGN KEY (timetable_slot_id) REFERENCES timetable_slots (id) ON DELETE RESTRICT,
    -- Generation idempotency: one session per slot per date. NULLs stay distinct, so the thousands
    -- of ad-hoc lectures that have no slot are unaffected.
    ADD CONSTRAINT uq_lecture_sessions_slot_date UNIQUE (timetable_slot_id, session_date);

CREATE INDEX idx_lecture_sessions_timetable_slot ON lecture_sessions (timetable_slot_id);
CREATE INDEX idx_lecture_sessions_status_date ON lecture_sessions (status, session_date);

CREATE TABLE lecture_changes (
    id                  BIGSERIAL PRIMARY KEY,
    lecture_session_id  BIGINT       NOT NULL,
    change_type         VARCHAR(16)  NOT NULL,
    reason              VARCHAR(400) NOT NULL,
    previous_date       DATE,
    previous_start_time TIME,
    previous_end_time   TIME,
    previous_room       VARCHAR(60),
    new_date            DATE,
    new_start_time      TIME,
    new_end_time        TIME,
    new_room            VARCHAR(60),
    actor_id            BIGINT       NOT NULL,
    created_at          TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at          TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT ck_lecture_changes_type
        CHECK (change_type IN ('CANCELLED', 'RESCHEDULED')),
    CONSTRAINT ck_lecture_changes_reason CHECK (length(btrim(reason)) > 0),
    -- A cancellation has no destination; a reschedule must record both sides.
    CONSTRAINT ck_lecture_changes_shape CHECK (
        (change_type = 'CANCELLED'
            AND new_date IS NULL AND new_start_time IS NULL AND new_end_time IS NULL
            AND new_room IS NULL)
        OR (change_type = 'RESCHEDULED'
            AND previous_date IS NOT NULL AND previous_start_time IS NOT NULL
            AND previous_end_time IS NOT NULL AND previous_room IS NOT NULL
            AND new_date IS NOT NULL AND new_start_time IS NOT NULL
            AND new_end_time IS NOT NULL AND new_room IS NOT NULL)),
    CONSTRAINT fk_lecture_changes_session
        FOREIGN KEY (lecture_session_id) REFERENCES lecture_sessions (id) ON DELETE RESTRICT,
    CONSTRAINT fk_lecture_changes_actor
        FOREIGN KEY (actor_id) REFERENCES users (id) ON DELETE RESTRICT
);

CREATE INDEX idx_lecture_changes_session ON lecture_changes (lecture_session_id);
CREATE INDEX idx_lecture_changes_actor ON lecture_changes (actor_id);
