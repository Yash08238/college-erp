# Phase 3 — Lectures and Attendance

Branch: `feat/attendance` (cut from `feat/admission`, which carries the committed Phase 1 and
Phase 2 code; `main` holds only the scaffold, so branching from `main` would produce an
unrunnable tree — same documented deviation as Phase 2).

## Scope

Backend (Part A)

- Lecture sessions (date, start/end time, subject, faculty, room, student group) with create,
  list and detail. Faculty only see their own lectures; students only their section's.
- Attendance: exactly one record per student per lecture session, bulk marking by the assigned
  faculty, corrections that keep the previous value, require a reason and write an audit row.
- Subject-wise and overall attendance percentages for the signed-in student.
- Configurable threshold (default 75%). A student that falls below it on a subject gets an
  in-app notification, inserted idempotently (one unread flag per student and subject).
- Unit tests (Mockito) for every service and an end-to-end integration suite for the invariants.

Frontend (Part B)

- Lectures list (faculty/admin/coordinator) with date range, section and subject filters, plus
  a create modal for `SUPER_ADMIN` and `TIMETABLE_COORDINATOR`.
- Attendance marking screen for the assigned faculty: full roster, status per student,
  one-shot marking, later corrections with a mandatory reason.
- Student attendance page: overall + subject-wise percentages, low-attendance warnings and
  recent session history.
- Role-gated routes, sidebar entries, dashboard shortcuts, labels and badges.

Out of scope (later phases): timetable generation and conflict detection (Phase 5), exam marks
(Phase 6), fees (Phase 7), notification inbox UI (Phase 8), pagination of rosters beyond a
section, document uploads. Noted, not built.

## Database — `V4__init_attendance.sql`

| Object                     | Definition / notes                                                                                                                                                                                                                                                                                                                                                                                                                                        |
| -------------------------- | --------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `lecture_sessions`         | `id`, `subject_id` FK → subjects (RESTRICT), `section_id` FK → sections (RESTRICT), `faculty_user_id` FK → users (RESTRICT), `session_date` DATE, `start_time`/`end_time` TIME, `room` VARCHAR(60), audit columns. `CHECK (end_time > start_time)`. `UNIQUE (section_id, session_date, start_time)` stops double-booking a section slot; `UNIQUE (faculty_user_id, session_date, start_time)` stops double-booking a teacher. Room conflicts are Phase 5. |
| `attendance_records`       | `id`, `lecture_session_id` FK → lecture_sessions (RESTRICT), `student_id` FK → students (RESTRICT), `status` VARCHAR(16) `CHECK IN ('PRESENT','ABSENT','LATE')`, `marked_by` FK → users (RESTRICT), `marked_at` TIMESTAMPTZ, audit columns. `UNIQUE (student_id, lecture_session_id)` = the phase invariant. Index on `lecture_session_id` (roster lookups) and `(student_id, status)` for percentage queries.                                            |
| `attendance_corrections`   | `id`, `attendance_record_id` FK → attendance_records (RESTRICT), `previous_status`, `new_status`, `reason` VARCHAR(400) `CHECK (length(btrim(reason)) > 0)`, `corrected_by` FK → users, `corrected_at`, audit columns. `CHECK (previous_status <> new_status)`.                                                                                                                                                                                           |
| `notifications.dedupe_key` | `VARCHAR(120) NULL` added to the existing table, plus a partial unique index `(user_id, dedupe_key) WHERE dedupe_key IS NOT NULL AND read_at IS NULL`. Nullable and additive: no backfill, no rewrite, safe on a populated table.                                                                                                                                                                                                                         |

Attendance percentages count `PRESENT` and `LATE` as attended. A student with no recorded
sessions has `percentage = 0` but is **not** flagged (no data is not the same as absence).

## Endpoints

| Method  | Path                               | Roles                                  | Rules                                                                                                                                                                                                                             |
| ------- | ---------------------------------- | -------------------------------------- | --------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `GET`   | `/api/v1/lectures`                 | authenticated                          | Paginated. `from`, `to`, `sectionId`, `subjectId`, `facultyUserId`, `search` (subject code/name, room). `FACULTY` is forced to their own id, `STUDENT` to their active enrollment's section.                                      |
| `GET`   | `/api/v1/lectures/{id}`            | authenticated                          | Record-level check: assigned faculty, same-section student, or admin/coordinator.                                                                                                                                                 |
| `POST`  | `/api/v1/lectures`                 | `SUPER_ADMIN`, `TIMETABLE_COORDINATOR` | Subject and section must be active; the faculty account must hold `FACULTY`, be active and have an `active` `faculty_subject_assignments` row for (faculty, subject, section, section's batch academic year). Slot clashes → 409. |
| `GET`   | `/api/v1/lectures/{id}/attendance` | authenticated                          | Roster of active enrollments in the section with the existing marking (empty statuses before marking).                                                                                                                            |
| `PUT`   | `/api/v1/lectures/{id}/attendance` | `FACULTY` + record check               | Replace-style first marking: the payload must cover **every** active student of the section exactly once. 409 if already marked (corrections own later changes). Writes one audit row.                                            |
| `PATCH` | `/api/v1/attendance/{recordId}`    | `FACULTY` + record check               | Correction: `status` + `reason`. Rejects an unchanged status (400). Writes a correction row **and** an audit row; the previous value is never overwritten in history.                                                             |
| `GET`   | `/api/v1/attendance/me`            | `STUDENT`                              | Overall and subject-wise percentages + threshold flag for the signed-in student.                                                                                                                                                  |
| `GET`   | `/api/v1/attendance/me/sessions`   | `STUDENT`                              | Paginated session history with the recorded status.                                                                                                                                                                               |

Only the lecture's assigned faculty may mark or correct; `SUPER_ADMIN` is not an implicit
override, matching the phase brief ("only the assigned faculty may mark").

## Backend file map

CREATE

- `db/migration/V4__init_attendance.sql`
- `attendance/domain/{LectureSession,AttendanceRecord,AttendanceCorrection,AttendanceStatus}.java`
- `attendance/repository/{LectureSessionRepository,AttendanceRecordRepository,AttendanceCorrectionRepository,NotificationDao}.java`
- `attendance/dto/{LectureRequest,LectureResponse,MarkAttendanceRequest,MarkItemRequest,LectureAttendanceResponse,RosterEntryResponse,AttendanceCorrectionRequest,AttendanceRecordResponse,AttendanceSummaryResponse,SubjectAttendanceResponse,SessionAttendanceResponse}.java`
- `attendance/service/{LectureService,AttendanceService,AttendanceSummaryService,LowAttendanceNotifier}.java`
- `attendance/controller/{LectureController,AttendanceController}.java`
- `config/AttendanceProperties.java`
- tests: `attendance/LectureServiceTest.java`, `attendance/AttendanceServiceTest.java`,
  `attendance/AttendanceSummaryServiceTest.java`, `attendance/LowAttendanceNotifierTest.java`,
  `attendance/AttendanceIntegrationTest.java`

MODIFY

- `admission/repository/StudentRepository.java` — `findByUserId`
- `admission/repository/EnrollmentRepository.java` — active enrollments of a section with student+user fetched; `findFirstByStudentIdAndStatus`
- `academic/repository/FacultySubjectAssignmentRepository.java` — active assignment lookup for a quadruple
- `admission/domain/Notification.java` — `dedupeKey` column
- `resources/application.yml`, `test/resources/application-test.yml` — threshold property

## Acceptance criteria

1. `PUT /lectures/{id}/attendance` twice → the second call is `409`, and no second set of
   attendance rows exists.
2. Marking as a different faculty member, or as `SUPER_ADMIN`, is `403`.
3. A payload with a duplicate student, a student outside the section, or a missing active
   student is `400` with an actionable message; nothing is written.
4. `PATCH /attendance/{id}` without a reason is `400`; with a reason it stores the old and new
   status, the actor and timestamp, and exactly one `ATTENDANCE_CORRECTED` audit row.
5. `GET /attendance/me` returns `attended = PRESENT + LATE`, subject rows and an overall row,
   rounded to two decimals; `75%` exactly is not "below threshold".
6. A student dropping below the threshold gets at most one unread low-attendance notification
   per subject; calling the marking path again does not duplicate it.
7. A student cannot read another student's attendance, and cannot call the marking endpoint
   (403). A faculty member cannot read a lecture they do not teach (403).
8. `cd backend; mvn -q verify` green; `cd frontend; npx tsc --noEmit; npm run lint; npm run build`
   green.

## Risks / notes

- Percentage queries use a native projection grouped by subject; the threshold comparison lives
  in one service so the report and the notifier cannot drift.
- The roster is bounded by the section's active enrollments (one page at a time), not paginated;
  the request body is capped at 1000 marking rows as a size guard, well above any real section.
  A section that ever exceeds that cap fails loudly with a 400 instead of silently dropping rows.
- `ON CONFLICT DO NOTHING` in `NotificationDao` makes the flag insert idempotent without a
  thrown constraint error that would poison the transaction. The partial index covers unread
  rows only, so a warning the student has already opened does not suppress the next one.
- Lecture creation validates the faculty allocation, so attendance can never be marked for a
  teacher who is not assigned to that subject and section. Session/room conflict generation is
  deliberately deferred to the timetable phase.
- Concurrency: marking takes a row lock on the lecture (`findByIdForUpdate`) before checking
  "already marked", and a correction locks the attendance row, so two simultaneous requests
  serialise and the loser receives the intended `409`/history rather than a constraint error.
- The timetable coordinator may not read the user table (`GET /users` is `SUPER_ADMIN` only),
  so its faculty picker is the union of faculty who hold at least one active
  `faculty-assignments` row (up to 10 pages of 100, ordered by `id` so paging cannot skip a row).
  The endpoint still validates the exact (faculty, subject, section, academic year) quadruple,
  so the picker can offer a faculty member who is then rejected for the pair actually chosen.
- Known limitations: a correction stores the actor and the previous status but the record's
  `marked_by` reflects the latest change; low-attendance flags are not withdrawn when a student
  recovers (dismissing a flag is the notification inbox, Phase 8); list `search` is a plain
  `LIKE` and does not escape `%`/`_`; the roster is capped at 1000 rows, the faculty picker at
  1000 allocations, and the other option sources at a single page of 100.
