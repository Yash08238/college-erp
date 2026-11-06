-- ============================================================
-- V1 — Auth, RBAC and academic structure (Phase 1)
-- PostgreSQL 16. Forward-only: never edit this file after it is applied.
-- ============================================================

-- ------------------------------------------------------------
-- Roles and users
-- ------------------------------------------------------------
CREATE TABLE roles (
    id         BIGSERIAL PRIMARY KEY,
    code       VARCHAR(32)  NOT NULL,
    name       VARCHAR(64)  NOT NULL,
    CONSTRAINT uq_roles_code UNIQUE (code),
    CONSTRAINT uq_roles_name UNIQUE (name)
);

CREATE TABLE users (
    id            BIGSERIAL PRIMARY KEY,
    username      VARCHAR(64)   NOT NULL,
    email         VARCHAR(255)  NOT NULL,
    password_hash VARCHAR(100)  NOT NULL,
    full_name     VARCHAR(120)  NOT NULL,
    role_id       BIGINT        NOT NULL,
    status        VARCHAR(16)   NOT NULL DEFAULT 'ACTIVE',
    created_at    TIMESTAMPTZ   NOT NULL DEFAULT now(),
    updated_at    TIMESTAMPTZ   NOT NULL DEFAULT now(),
    CONSTRAINT uq_users_username UNIQUE (username),
    CONSTRAINT uq_users_email UNIQUE (email),
    CONSTRAINT ck_users_status CHECK (status IN ('ACTIVE', 'INACTIVE')),
    CONSTRAINT fk_users_role FOREIGN KEY (role_id) REFERENCES roles (id) ON DELETE RESTRICT
);

CREATE INDEX idx_users_role_id ON users (role_id);
CREATE INDEX idx_users_status ON users (status);
CREATE INDEX idx_users_full_name ON users (full_name);

-- ------------------------------------------------------------
-- Academic calendar
-- ------------------------------------------------------------
CREATE TABLE academic_years (
    id         BIGSERIAL PRIMARY KEY,
    code       VARCHAR(16) NOT NULL,
    start_date DATE        NOT NULL,
    end_date   DATE        NOT NULL,
    is_current BOOLEAN     NOT NULL DEFAULT FALSE,
    active     BOOLEAN     NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uq_academic_years_code UNIQUE (code),
    CONSTRAINT ck_academic_years_dates CHECK (end_date > start_date)
);

-- At most one current academic year, enforced by the database.
CREATE UNIQUE INDEX uq_academic_years_current ON academic_years (is_current) WHERE is_current;
CREATE INDEX idx_academic_years_active ON academic_years (active);

-- ------------------------------------------------------------
-- Academic hierarchy: department -> program -> course -> semester
-- ------------------------------------------------------------
CREATE TABLE departments (
    id          BIGSERIAL PRIMARY KEY,
    code        VARCHAR(16)  NOT NULL,
    name        VARCHAR(120) NOT NULL,
    description VARCHAR(500),
    active      BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at  TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT uq_departments_code UNIQUE (code),
    CONSTRAINT uq_departments_name UNIQUE (name)
);

CREATE INDEX idx_departments_active ON departments (active);

CREATE TABLE programs (
    id             BIGSERIAL PRIMARY KEY,
    department_id  BIGINT       NOT NULL,
    code           VARCHAR(16)  NOT NULL,
    name           VARCHAR(120) NOT NULL,
    degree_level   VARCHAR(16)  NOT NULL,
    duration_years INTEGER      NOT NULL,
    active         BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at     TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at     TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT uq_programs_department_code UNIQUE (department_id, code),
    CONSTRAINT ck_programs_degree_level CHECK (degree_level IN ('UG', 'PG', 'DIPLOMA', 'CERTIFICATE')),
    CONSTRAINT ck_programs_duration CHECK (duration_years BETWEEN 1 AND 6),
    CONSTRAINT fk_programs_department FOREIGN KEY (department_id) REFERENCES departments (id) ON DELETE RESTRICT
);

CREATE INDEX idx_programs_department_id ON programs (department_id);
CREATE INDEX idx_programs_active ON programs (active);

CREATE TABLE courses (
    id             BIGSERIAL PRIMARY KEY,
    program_id     BIGINT       NOT NULL,
    code           VARCHAR(16)  NOT NULL,
    name           VARCHAR(120) NOT NULL,
    semester_count INTEGER      NOT NULL,
    active         BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at     TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at     TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT uq_courses_program_code UNIQUE (program_id, code),
    CONSTRAINT ck_courses_semester_count CHECK (semester_count BETWEEN 1 AND 16),
    CONSTRAINT fk_courses_program FOREIGN KEY (program_id) REFERENCES programs (id) ON DELETE RESTRICT
);

CREATE INDEX idx_courses_program_id ON courses (program_id);
CREATE INDEX idx_courses_active ON courses (active);

CREATE TABLE semesters (
    id         BIGSERIAL PRIMARY KEY,
    course_id  BIGINT       NOT NULL,
    number     INTEGER      NOT NULL,
    name       VARCHAR(64)  NOT NULL,
    active     BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT uq_semesters_course_number UNIQUE (course_id, number),
    CONSTRAINT ck_semesters_number CHECK (number > 0),
    CONSTRAINT ck_semesters_name CHECK (length(btrim(name)) > 0),
    CONSTRAINT fk_semesters_course FOREIGN KEY (course_id) REFERENCES courses (id) ON DELETE RESTRICT
);

CREATE INDEX idx_semesters_course_id ON semesters (course_id);
CREATE INDEX idx_semesters_active ON semesters (active);

-- ------------------------------------------------------------
-- Cohorts
-- ------------------------------------------------------------
CREATE TABLE batches (
    id               BIGSERIAL PRIMARY KEY,
    course_id        BIGINT       NOT NULL,
    academic_year_id BIGINT       NOT NULL,
    name             VARCHAR(64)  NOT NULL,
    seat_limit       INTEGER      NOT NULL,
    active           BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at       TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at       TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT uq_batches_course_year_name UNIQUE (course_id, academic_year_id, name),
    CONSTRAINT ck_batches_seat_limit CHECK (seat_limit > 0),
    CONSTRAINT fk_batches_course FOREIGN KEY (course_id) REFERENCES courses (id) ON DELETE RESTRICT,
    CONSTRAINT fk_batches_academic_year FOREIGN KEY (academic_year_id) REFERENCES academic_years (id) ON DELETE RESTRICT
);

CREATE INDEX idx_batches_course_id ON batches (course_id);
CREATE INDEX idx_batches_academic_year_id ON batches (academic_year_id);
CREATE INDEX idx_batches_active ON batches (active);

CREATE TABLE sections (
    id         BIGSERIAL PRIMARY KEY,
    batch_id   BIGINT      NOT NULL,
    name       VARCHAR(64) NOT NULL,
    seat_limit INTEGER     NOT NULL,
    active     BOOLEAN     NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uq_sections_batch_name UNIQUE (batch_id, name),
    CONSTRAINT ck_sections_seat_limit CHECK (seat_limit > 0),
    CONSTRAINT fk_sections_batch FOREIGN KEY (batch_id) REFERENCES batches (id) ON DELETE RESTRICT
);

CREATE INDEX idx_sections_batch_id ON sections (batch_id);
CREATE INDEX idx_sections_active ON sections (active);

-- ------------------------------------------------------------
-- Subjects, faculty allocation, prerequisites
-- ------------------------------------------------------------
CREATE TABLE subjects (
    id              BIGSERIAL PRIMARY KEY,
    course_id       BIGINT       NOT NULL,
    code            VARCHAR(16)  NOT NULL,
    name            VARCHAR(120) NOT NULL,
    credits         INTEGER      NOT NULL,
    semester_number INTEGER      NOT NULL,
    active          BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT uq_subjects_course_code UNIQUE (course_id, code),
    CONSTRAINT ck_subjects_credits CHECK (credits BETWEEN 1 AND 20),
    CONSTRAINT ck_subjects_semester_number CHECK (semester_number > 0),
    CONSTRAINT fk_subjects_course FOREIGN KEY (course_id) REFERENCES courses (id) ON DELETE RESTRICT
);

CREATE INDEX idx_subjects_course_id ON subjects (course_id);
CREATE INDEX idx_subjects_semester_number ON subjects (semester_number);
CREATE INDEX idx_subjects_active ON subjects (active);

CREATE TABLE faculty_subject_assignments (
    id               BIGSERIAL PRIMARY KEY,
    faculty_user_id  BIGINT      NOT NULL,
    subject_id       BIGINT      NOT NULL,
    academic_year_id BIGINT      NOT NULL,
    section_id       BIGINT      NOT NULL,
    active           BOOLEAN     NOT NULL DEFAULT TRUE,
    created_at       TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at       TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uq_fsa_faculty_subject_year_section UNIQUE (faculty_user_id, subject_id, academic_year_id, section_id),
    CONSTRAINT fk_fsa_faculty FOREIGN KEY (faculty_user_id) REFERENCES users (id) ON DELETE RESTRICT,
    CONSTRAINT fk_fsa_subject FOREIGN KEY (subject_id) REFERENCES subjects (id) ON DELETE RESTRICT,
    CONSTRAINT fk_fsa_academic_year FOREIGN KEY (academic_year_id) REFERENCES academic_years (id) ON DELETE RESTRICT,
    CONSTRAINT fk_fsa_section FOREIGN KEY (section_id) REFERENCES sections (id) ON DELETE RESTRICT
);

CREATE INDEX idx_fsa_faculty_user_id ON faculty_subject_assignments (faculty_user_id);
CREATE INDEX idx_fsa_subject_id ON faculty_subject_assignments (subject_id);
CREATE INDEX idx_fsa_academic_year_id ON faculty_subject_assignments (academic_year_id);
CREATE INDEX idx_fsa_section_id ON faculty_subject_assignments (section_id);
CREATE INDEX idx_fsa_active ON faculty_subject_assignments (active);

CREATE TABLE subject_prerequisites (
    id                      BIGSERIAL PRIMARY KEY,
    subject_id              BIGINT      NOT NULL,
    prerequisite_subject_id BIGINT      NOT NULL,
    created_at              TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at              TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uq_subject_prerequisites_pair UNIQUE (subject_id, prerequisite_subject_id),
    CONSTRAINT ck_subject_prerequisites_not_self CHECK (subject_id <> prerequisite_subject_id),
    CONSTRAINT fk_subject_prerequisites_subject FOREIGN KEY (subject_id) REFERENCES subjects (id) ON DELETE RESTRICT,
    CONSTRAINT fk_subject_prerequisites_prerequisite FOREIGN KEY (prerequisite_subject_id) REFERENCES subjects (id) ON DELETE RESTRICT
);

CREATE INDEX idx_subject_prerequisites_subject_id ON subject_prerequisites (subject_id);
CREATE INDEX idx_subject_prerequisites_prerequisite_id ON subject_prerequisites (prerequisite_subject_id);
