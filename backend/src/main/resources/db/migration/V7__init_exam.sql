-- ------------------------------------------------------------
-- Phase 6: exams, results and marks corrections
-- Additive only: no ALTER of an existing table.
-- ------------------------------------------------------------
CREATE TABLE exams (
    id           BIGSERIAL PRIMARY KEY,
    subject_id   BIGINT        NOT NULL,
    section_id   BIGINT        NOT NULL,
    name         VARCHAR(64)   NOT NULL,
    max_marks    NUMERIC(6, 2) NOT NULL,
    pass_marks   NUMERIC(6, 2) NOT NULL,
    published_at TIMESTAMPTZ,
    published_by BIGINT,
    created_at   TIMESTAMPTZ   NOT NULL DEFAULT now(),
    updated_at   TIMESTAMPTZ   NOT NULL DEFAULT now(),
    CONSTRAINT ck_exams_name CHECK (length(btrim(name)) > 0),
    CONSTRAINT ck_exams_max_marks CHECK (max_marks > 0),
    CONSTRAINT ck_exams_pass_marks CHECK (pass_marks > 0 AND pass_marks <= max_marks),
    -- A half-published exam would be neither draft nor visible; both columns move together.
    CONSTRAINT ck_exams_published CHECK (
        (published_at IS NULL AND published_by IS NULL)
        OR (published_at IS NOT NULL AND published_by IS NOT NULL)),
    CONSTRAINT fk_exams_subject FOREIGN KEY (subject_id) REFERENCES subjects (id) ON DELETE RESTRICT,
    CONSTRAINT fk_exams_section FOREIGN KEY (section_id) REFERENCES sections (id) ON DELETE RESTRICT,
    CONSTRAINT fk_exams_publisher FOREIGN KEY (published_by) REFERENCES users (id) ON DELETE RESTRICT
);

-- Case-insensitive uniqueness: "Mid Term" and "mid term" are the same exam to a human.
CREATE UNIQUE INDEX uq_exams_subject_section_name
    ON exams (subject_id, section_id, lower(name));
CREATE INDEX idx_exams_subject_id ON exams (subject_id);
CREATE INDEX idx_exams_section_id ON exams (section_id);
CREATE INDEX idx_exams_published_at ON exams (published_at);

CREATE TABLE exam_results (
    id             BIGSERIAL PRIMARY KEY,
    exam_id        BIGINT        NOT NULL,
    student_id     BIGINT        NOT NULL,
    marks_obtained NUMERIC(6, 2),
    is_absent      BOOLEAN       NOT NULL DEFAULT FALSE,
    grade          VARCHAR(8)    NOT NULL,
    grade_points   NUMERIC(4, 2) NOT NULL,
    status         VARCHAR(16)   NOT NULL,
    entered_by     BIGINT        NOT NULL,
    entered_at     TIMESTAMPTZ   NOT NULL,
    created_at     TIMESTAMPTZ   NOT NULL DEFAULT now(),
    updated_at     TIMESTAMPTZ   NOT NULL DEFAULT now(),
    CONSTRAINT uq_exam_results_exam_student UNIQUE (exam_id, student_id),
    -- Absence and marks are mutually exclusive, so no reader has to guess which one wins.
    CONSTRAINT ck_exam_results_marks CHECK (
        (is_absent AND marks_obtained IS NULL)
        OR (NOT is_absent AND marks_obtained IS NOT NULL AND marks_obtained >= 0)),
    CONSTRAINT ck_exam_results_points CHECK (grade_points >= 0 AND grade_points <= 10),
    CONSTRAINT ck_exam_results_status CHECK (status IN ('PASS', 'FAIL')),
    CONSTRAINT ck_exam_results_grade CHECK (length(btrim(grade)) > 0),
    CONSTRAINT fk_exam_results_exam FOREIGN KEY (exam_id) REFERENCES exams (id) ON DELETE RESTRICT,
    CONSTRAINT fk_exam_results_student FOREIGN KEY (student_id) REFERENCES students (id) ON DELETE RESTRICT,
    CONSTRAINT fk_exam_results_entered_by FOREIGN KEY (entered_by) REFERENCES users (id) ON DELETE RESTRICT
);

CREATE INDEX idx_exam_results_exam_id ON exam_results (exam_id);
CREATE INDEX idx_exam_results_student_id ON exam_results (student_id);

CREATE TABLE exam_result_corrections (
    id              BIGSERIAL PRIMARY KEY,
    exam_result_id  BIGINT        NOT NULL,
    previous_marks  NUMERIC(6, 2),
    new_marks       NUMERIC(6, 2),
    previous_absent BOOLEAN       NOT NULL,
    new_absent      BOOLEAN       NOT NULL,
    previous_grade  VARCHAR(8)    NOT NULL,
    new_grade       VARCHAR(8)    NOT NULL,
    previous_status VARCHAR(16)   NOT NULL,
    new_status      VARCHAR(16)   NOT NULL,
    reason          VARCHAR(400)  NOT NULL,
    corrected_by    BIGINT        NOT NULL,
    corrected_at    TIMESTAMPTZ   NOT NULL,
    created_at      TIMESTAMPTZ   NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ   NOT NULL DEFAULT now(),
    -- A correction that changes nothing is noise in the history, not a record of a decision.
    CONSTRAINT ck_exam_corrections_changed CHECK (
        previous_marks IS DISTINCT FROM new_marks
        OR previous_absent <> new_absent
        OR previous_grade <> new_grade),
    CONSTRAINT ck_exam_corrections_reason CHECK (length(btrim(reason)) > 0),
    CONSTRAINT ck_exam_corrections_previous_status CHECK (previous_status IN ('PASS', 'FAIL')),
    CONSTRAINT ck_exam_corrections_new_status CHECK (new_status IN ('PASS', 'FAIL')),
    CONSTRAINT fk_exam_corrections_result
        FOREIGN KEY (exam_result_id) REFERENCES exam_results (id) ON DELETE RESTRICT,
    CONSTRAINT fk_exam_corrections_actor
        FOREIGN KEY (corrected_by) REFERENCES users (id) ON DELETE RESTRICT
);

CREATE INDEX idx_exam_corrections_result_id ON exam_result_corrections (exam_result_id);
