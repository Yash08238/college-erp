# Plan — Phase 2: Admission and Initial Enrollment

Branch: `feat/admission` (cut from `feat/auth-academic`, **not** from `main` — `main` only
contains the Phase 0 scaffold and would produce a backend with no auth module to build on;
documented deviation from the phase-file default).

## 1. Scope

ADMISSION_OFFICER (+ SUPER_ADMIN for oversight) admission pipeline: submit application →
attach/verify documents → eligibility check → approve (one atomic transaction creating
student ID + profile + login + active enrollment + audit + notification) or reject
(reason required). Frontend gets the officer screens. Nothing from later phases
(lecture scheduling, fees, transfer) is built.

## 2. Schema — Flyway `V3__init_admission.sql`

| Table                    | Columns / constraints                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                     |
| ------------------------ | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `students`               | `user_id FK users ON DELETE RESTRICT UNIQUE`, `enrollment_number UNIQUE`, `full_name`, `status ACTIVE/INACTIVE`; FK-index on `user_id`. Profile is created **only at approval** — no student row exists without a login.                                                                                                                                                                                                                                                                                                  |
| `admission_applications` | `application_number UNIQUE (ADM-<yyyy>-<seq>)`, personal fields (`full_name`, `email`, `phone`, `date_of_birth`, `address`), choice fields (`academic_year_id`, `program_id`, `batch_id`, `section_id` FK RESTRICT), `status SUBMITTED/UNDER_REVIEW/APPROVED/REJECTED`, `decision_reason` (required for REJECTED only), `decided_at`, `decided_by` FK users RESTRICT. CHECKs: phone digits/length, `date_of_birth <= CURRENT_DATE`, decision fields consistent with status. FK indexes on all four choice FKs + `status`. |
| `admission_documents`    | `application_id FK RESTRICT`, `document_type`, `file_reference` (metadata only — no file storage in Phase 2), `verified bool`, `verified_by FK users`, `verified_at`, `remarks`. UNIQUE (`application_id`, `document_type`). CHECK `verified_at IS NULL OR verified = true`.                                                                                                                                                                                                                                              |
| `enrollments`            | `student_id FK RESTRICT`, `program_id`, `batch_id`, `section_id`, `academic_year_id` FK RESTRICT, `status ACTIVE/TRANSFERRED/CLOSED`. **Invariant via partial unique index**: `CREATE UNIQUE INDEX uq_enrollments_active_per_student ON enrollments (student_id) WHERE status = 'ACTIVE'`. FK indexes on all FKs.                                                                                                                                                                                                         |
| `audit_entries`          | `actor_user_id FK RESTRICT`, `action`, `entity_type`, `entity_id`, `details` (free-text JSON serialized); created_at/updated_at from `BaseEntity`. Generic shape — Phase 8 generalizes, admission starts writing rows now (invariant #7).                                                                                                                                                                                                                                                                                 |
| `notifications`          | `user_id FK RESTRICT`, `title`, `message`, `read_at NULL`. FK index on `user_id`.                                                                                                                                                                                                                                                                                                                                                                                                                                         |
| sequences                | `admission_number_seq`, `student_enrollment_seq` (DB-backed ⇒ two concurrent approvals can never collide on generated IDs).                                                                                                                                                                                                                                                                                                                                                                                               |

Roll-forward-only; `V1`/`V2` untouched. Hibernate stays `ddl-auto=validate`.

## 3. Backend (package `com.college.erp.admission`)

Domain: `Student`, `AdmissionApplication` (+`ApplicationStatus`), `AdmissionDocument`,
`Enrollment` (+`EnrollmentStatus`), `AuditEntry`, `Notification`.

Services:

- `ApplicationService` — create (normalises email, validates DOB/phone, references exist,
  section belongs to batch via `SectionRepository::existsByIdAndBatchId`, uniqueness of
  applicant email per open year), `list` (paged, filter `status`/`programId`/
  `academicYearId`/`search`, sort whitelist), `get`, `markUnderReview`.
- `DocumentService` — add document, verify document (`verified`, actor, timestamp, audit row).
- `DecisionService` — the transactional core. `approve(applicationId, actor)` inside ONE
  `@Transactional`: pessimistic lock on the application row (`@Lock(PESSIMISTIC_WRITE)` find),
  then in order:
  1. Guard: status must be `SUBMITTED|UNDER_REVIEW` else `Conflict`.
  2. Eligibility: all three mandatory document types (`MARKSHEET`, `ID_PROOF`, `PHOTO`)
     present **and** verified, else
     `BusinessRuleException` listing pending items; active enrollments in section
     < `section.seat_limit` and in batch < `batch.seat_limit`, else `BusinessRuleException`
     "seat full".
  3. `users` row: username = applicant email (fail closed on `uq_users_username`),
     BCrypt temp password (generated, returned once), role STUDENT.
  4. `students` row: `nextval('student_enrollment_seq')` → `STU-<yyyy>-<6 digits>`.
  5. `enrollments` row: ACTIVE, choice snapshot; DB would veto a second ACTIVE per student.
  6. `audit_entries` rows (application decided + student enrolled).
  7. `notifications` row for the new student account.
     Any throw rolls back all seven steps; application status flips to APPROVED in the same tx.
     `reject(applicationId, reason, actor)` requires non-blank reason, writes status +
     decision + audit row.
- `AdmissionNumberService` / `EnrollmentNumberService` — native `SELECT nextval` lookups.

DTOs via records with `from(...)` mappers; controllers thin, `@PreAuthorize`, `@Valid`;
responses carry derived labels (`programName`, `batchName`, …) — no entities exposed.

Endpoints (`/api/v1/admissions/**`, roles: `hasAnyRole('SUPER_ADMIN','ADMISSION_OFFICER')`,
STUDENT can never reach any of them):

| Method | Path                                 | Notes                                                                                      |
| ------ | ------------------------------------ | ------------------------------------------------------------------------------------------ |
| POST   | `/admissions`                        | submit application, 201                                                                    |
| GET    | `/admissions`                        | paged list, filters/search/sort                                                            |
| GET    | `/admissions/{id}`                   | detail incl. documents                                                                     |
| PATCH  | `/admissions/{id}/status`            | `UNDER_REVIEW` transition                                                                  |
| POST   | `/admissions/{id}/documents`         | add to checklist, 201                                                                      |
| PATCH  | `/admissions/{id}/documents/{docId}` | verify/unverify with actor+service meta                                                    |
| POST   | `/admissions/{id}/approve`           | 200 `ApprovalResponse` (studentId, enrollmentNumber, username, temp password — shown once) |
| POST   | `/admissions/{id}/reject`            | body `{reason}`, 200                                                                       |

## 4. Tests

Unit (Mockito, always run):

- `ApplicationServiceTest`: normalisation, reference validation, section∈batch, duplicates, sort whitelist.
- `DocumentServiceTest`: verify stamps actor/time + writes audit; unknown doc → 404.
- `DecisionServiceTest`: happy-path ordering (user → student → enrollment → audit → notification), seat-full, unverified-docs block, double decision conflict, reject reason required, notification insert failure propagates (Spring `@Transactional` provides the rollback; a DB round-trip asserts the boundary in integration).

Integration (Testcontainers, CI-run):

- `DecisionIntegrationTest`: full chain → login with the returned temp password **works**;
  the seven writes all exist; decision twice → 409; rejections leave counts unchanged
  (zero-partial-records verified across `users/students/enrollments/audit/notifications`
  between every failed attempt); two approvals → two distinct enrollment numbers;
  seat-full rejection after filling seats through repeated approvals.
- `AdmissionRoleTest`: 401 anonymous, 403 STUDENT/FACULTY, 200 ADMISSION_OFFICER.

## 5. Frontend

- `types.ts` / `resources.ts`: application, document, enrollment, student, approval
  contract types + API functions.
- `ApplicationsPage`: paged list, status/program/year filters, search, create modal,
  row action → detail. `ApplicationDetailPage`: applicant + choices, document checklist
  with verify actions, approve (guard result view showing student ID + one-time temp
  password) / reject (reason dialog). Route + sidebar entries gated to
  SUPER_ADMIN / ADMISSION_OFFICER.

## 6. Acceptance criteria

1. `cd backend; mvn -q verify` green.
2. `cd frontend; npx tsc --noEmit; npm run lint; npm run build` green.
3. Approval is atomic: failure anywhere leaves zero partial records (tested at the DB boundary).
4. One ACTIVE enrollment per student enforced by partial unique index (DB floor, not service trust).
5. STUDENT/FACULTY get 403 on every `/admissions/**` path; anonymous 401.
6. Student login with the one-time password works end-to-end one approval later.
7. Audit + notification rows exist for every decision.

## 7. Risks / deferred

| Risk                                        | Mitigation                                                                           |
| ------------------------------------------- | ------------------------------------------------------------------------------------ |
| Concurrency on approval                     | pessimistic row lock + status guard; partial unique index remains the DB floor       |
| Temp password shown once                    | returned only in the approve response, never persisted in plaintext, never logged    |
| Username = email collisions                 | fail-closed on the UNIQUE constraint; officer creates a corrected application        |
| File storage                                | Phase 2 stores document _references_ only; real upload is a later-phase feature      |
| Subject prerequisites at admission          | no prerequisite semantics exist at this level yet (seat + document eligibility only) |
| Login rate limiting (Phase 1 deferred note) | still deferred, tracked in the phase-1 plan risk table                               |
