# Phase 4 — Course Transfer

Branch: `feat/transfer` (cut from `feat/attendance`, which carries the committed Phase 1–3 code;
`main` holds only the scaffold, so branching from `main` would produce an unrunnable tree — same
documented deviation as Phases 2 and 3).

## Scope

Backend (Part A)

- A student submits a transfer request (target batch + section + reason). The server checks
  eligibility, prerequisites and seat availability at submission, and rechecks seats under a row
  lock at decision time.
- `SUPER_ADMIN` approves or rejects with a recorded reason. Only one request may be `PENDING` per
  student, enforced by the database, not just the service.
- Approval is ONE transaction: close the old enrollment (`CLOSED` + `end_date`), create the new
  active enrollment, issue an invoice stub for the new course, notify the student, write audit
  entries. Any failure rolls back all of it.
- Previous attendance, corrections, notifications, payments and invoices are never deleted or
  rewritten; a test proves the row counts and the old enrollment's data survive a transfer.
- Unit tests (Mockito) for every service and policy, plus an end-to-end integration suite
  including a concurrent last-seat approval.

Frontend (Part B)

- Student: submit a transfer request (course → batch → section cascade, reason), track own
  requests with status and decision reason.
- `SUPER_ADMIN`: pending queue with filters, detail modal, approve/reject with a mandatory reason.
- Role-gated routes, sidebar entries, dashboard shortcuts, status labels and badges.

Out of scope (later phases): subject-level timetable regeneration for the transferred student
(Phase 5), real invoices and fee ledgers (Phase 7), notification inbox UI (Phase 8), document
uploads, student-initiated cancellation of a pending request, transfer of individual subjects.

## Domain rules and decisions

1. **Transfer unit.** A transfer moves a student to a section. The target course and academic year
   are derived from `sections.batch`, never stored on the request, so the three values cannot drift
   apart. A request must actually change something: the target section may not be the student's
   current section.
2. **One pending request per student.** Partial unique index
   `(student_id) WHERE status = 'PENDING'`, plus a service pre-check that returns a readable `409`
   instead of a constraint error.
3. **Eligibility** (checked at submission and again at approval): the student has an `ACTIVE`
   enrollment; the `from_enrollment_id` on the request is still that enrollment; the target batch
   and section are `active`; the section belongs to the batch; the student is not already in the
   target section.
4. **Seats.** Section capacity is authoritative; the batch capacity is also checked, matching the
   admission flow. Both are pre-checked at submission for fast feedback and re-checked under a
   pessimistic lock at approval, because only the decision consumes the seat.
5. **Prerequisite policy is a port.** `TransferPrerequisitePolicy` is an interface; the Phase 4
   implementation (`CourseCoveragePrerequisitePolicy`) checks that every subject that the target
   course's subjects require as a prerequisite is offered by the student's current course — with no
   marks until Phase 6, "the student could have studied it" is the only honest test. The subject
   list is empty ⇒ pass. Phase 6 adds a marks/results-based implementation behind the same port;
   the transfer flow does not change.
6. **Invoice stub is a port.** `fee/port/TransferInvoiceIssuer` returns a reference string that is
   stored on the request (`invoice_stub_ref`) and audited. Phase 4 ships
   `StubTransferInvoiceIssuer`; Phase 7 replaces the bean with a real invoice writer and backfills
   the referenced transfers. No invoice table is invented in this phase.
7. **Old enrollment becomes `CLOSED` with `end_date`** — as the brief requires. `TRANSFERRED`
   already exists in the enum and stays unused for now; the request row is the record of why.
8. **Only `SUPER_ADMIN` decides.** `ADMISSION_OFFICER` may not read the queue or decide (`403`);
   the brief names one decision role and there is no implicit override.
9. **Students see only their own requests.** List and detail are scoped server-side to the signed-in
   student's profile; a foreign id yields `403` (no existence oracle).

## Database — `V5__init_transfers.sql`

| Object                                     | Definition / notes                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                           |
| ------------------------------------------ | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| `transfer_requests`                        | `id`, `student_id` FK → students (RESTRICT), `from_enrollment_id` FK → enrollments (RESTRICT), `to_batch_id` FK → batches (RESTRICT), `to_section_id` FK → sections (RESTRICT), `reason` VARCHAR(400) `CHECK (length(btrim(reason)) > 0)`, `status` VARCHAR(16) `CHECK IN ('PENDING','APPROVED','REJECTED')` default `PENDING`, `decided_by` FK → users (RESTRICT) NULL, `decided_at` TIMESTAMPTZ NULL, `decision_reason` VARCHAR(400) NULL, `resulting_enrollment_id` FK → enrollments (RESTRICT) NULL, `invoice_stub_ref` VARCHAR(64) NULL, audit columns. |
| `ck_transfer_requests_decision`            | `PENDING` ⇒ all decision columns NULL. `APPROVED` ⇒ `decided_by`, `decided_at`, `resulting_enrollment_id` set, `decision_reason` may be NULL. `REJECTED` ⇒ `decided_by`, `decided_at`, `decision_reason` set, `resulting_enrollment_id` NULL. Makes a half-decided row impossible.                                                                                                                                                                                                                                                                           |
| `ck_transfer_requests_decision_reason`     | `decision_reason IS NULL OR length(btrim(decision_reason)) > 0`, so a blank reason is rejected by the database too.                                                                                                                                                                                                                                                                                                                                                                                                                                          |
| `uq_transfer_requests_pending_per_student` | Partial unique index on `(student_id) WHERE status = 'PENDING'` — the one-pending rule does not depend on service code.                                                                                                                                                                                                                                                                                                                                                                                                                                      |
| indexes                                    | `student_id`, `status`, `from_enrollment_id`, `to_batch_id`, `to_section_id`, `decided_by`, and `(status, created_at)` for the admin queue.                                                                                                                                                                                                                                                                                                                                                                                                                  |
| `enrollments.end_date`                     | `DATE NULL`, additive. Set on the closed row at approval; `NULL` means the enrollment is still active or predates this phase. No `start_date` column: the new enrollment's `created_at` already carries that instant.                                                                                                                                                                                                                                                                                                                                        |

No existing table is rewritten and no column is dropped. `ON DELETE RESTRICT` on every new FK means
a transfer can never take attendance, marks or fee history with it.

## Endpoints

| Method | Path                             | Roles                | Rules                                                                                                                                                                                                                                                       |
| ------ | -------------------------------- | -------------------- | ----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `POST` | `/api/v1/transfers`              | `STUDENT`            | `toBatchId`, `toSectionId`, `reason`. Requires an active enrollment; rejects a same-section target (400), inactive target (409), no free seat (409), unmet prerequisite (409), existing pending request (409). Writes `TRANSFER_REQUESTED`.                 |
| `GET`  | `/api/v1/transfers/me`           | `STUDENT`            | Paginated own requests, newest first, with status and decision reason.                                                                                                                                                                                      |
| `GET`  | `/api/v1/transfers`              | `SUPER_ADMIN`        | Paginated queue; filters `status`, `search` (student name, enrollment number), `sort` whitelist (`createdAt`, `status`).                                                                                                                                    |
| `GET`  | `/api/v1/transfers/{id}`         | `SUPER_ADMIN`, owner | Record-level check; a student reading someone else's request gets 403.                                                                                                                                                                                      |
| `POST` | `/api/v1/transfers/{id}/approve` | `SUPER_ADMIN`        | One transaction: lock request → lock target batch → lock target section → recheck seats → lock and close old enrollment → create new active enrollment → issue invoice stub → notify → audit. A second decision on the same request is 409; no seat is 409. |
| `POST` | `/api/v1/transfers/{id}/reject`  | `SUPER_ADMIN`        | `reason` required (400 if blank). Only `PENDING` may be decided (409). Notifies the student, writes `TRANSFER_REJECTED`.                                                                                                                                    |

Lock order is fixed (request → batch → section → enrollment) so concurrent decisions cannot
deadlock, and two approvals competing for the last seat serialise on the section lock.

Audit actions: `TRANSFER_REQUESTED`, `TRANSFER_APPROVED`, `TRANSFER_REJECTED`,
`ENROLLMENT_CLOSED`, `ENROLLMENT_CREATED`, `TRANSFER_INVOICE_STUB_ISSUED` — each with the request id
in `details`.

## Backend file map

CREATE

- `db/migration/V5__init_transfers.sql`
- `transfer/domain/{TransferRequest,TransferStatus}.java`
- `transfer/repository/TransferRequestRepository.java` — active-request lookup, student page,
  queue page, `findByIdForUpdate` (`@Lock(PESSIMISTIC_WRITE)`).
- `transfer/dto/{TransferRequestInput,TransferRejectRequest,TransferResponse,TransferDecisionResponse}.java`
- `transfer/service/TransferService.java` — submit, list own, page queue, get with record check.
- `transfer/service/TransferDecisionService.java` — approve, reject.
- `transfer/service/TransferPrerequisitePolicy.java` + `CourseCoveragePrerequisitePolicy.java`
- `fee/port/TransferInvoiceIssuer.java` + `fee/service/StubTransferInvoiceIssuer.java`
- `transfer/controller/TransferController.java` (per-method `@PreAuthorize`)
- tests: `transfer/TransferServiceTest.java`, `transfer/TransferDecisionServiceTest.java`,
  `transfer/CourseCoveragePrerequisitePolicyTest.java`, `transfer/TransferIntegrationTest.java`

MODIFY

- `admission/domain/Enrollment.java` — `endDate` (`LocalDate`), mapped to `end_date`.
- `admission/repository/EnrollmentRepository.java` — `findFirstByStudentIdAndStatusForUpdate`
  (`@Lock(PESSIMISTIC_WRITE)`, `@EntityGraph` on section/batch/program) for the close step.
- `academic/repository/SectionRepository.java` — `findByIdForUpdate`, plus an `@EntityGraph` fetch of
  `batch` → `course` for target validation.
- `academic/repository/BatchRepository.java` — `findByIdForUpdate`.
- `academic/repository/SubjectRepository.java` — `findByCourseIdAndActiveTrue` (prerequisite policy).
- `academic/repository/SubjectPrerequisiteRepository.java` — projected query returning
  `(subjectId, prerequisiteSubjectId, prerequisiteCode, prerequisiteCourseId)` for a course.

## Frontend file map

CREATE

- `pages/MyTransfersPage.tsx` — request form (course → batch → section cascade from the active
  catalogue, reason), own request list with status badge, decision reason and dates.
- `pages/TransfersPage.tsx` — admin queue (`useResourceList`: status filter, search, pagination),
  detail modal, approve confirmation (`ConfirmDialog`, non-destructive tone) and reject form with a
  mandatory reason.

MODIFY

- `App.tsx` — `/transfers/me` (`STUDENT`), `/transfers` (`SUPER_ADMIN`), route constants.
- `components/Sidebar.tsx` — student "My transfers", admin "Transfers".
- `pages/DashboardPage.tsx` — shortcuts for both roles.
- `api/types.ts` — `TransferRequest`, `TransferStatus`, `TransferInput`, `TransferDecisionInput`.
- `api/resources.ts` — `submitTransfer`, `listMyTransfers`, `listTransfers`, `getTransfer`,
  `approveTransfer`, `rejectTransfer`.
- `lib/labels.ts` — `TRANSFER_STATUS_LABELS`, `TRANSFER_STATUS_TONES`.
- `lib/optionSources.ts` — a catalogue loader for the transfer form (active batches with their
  course, active sections with their batch, honouring the 100-row option convention).

## Test plan

Unit (Mockito)

- Submission: no active enrollment → 403; same section → 400; inactive target → 409; full section →
  409; pending request exists → 409; unmet prerequisite → 409; happy path persists one `PENDING`
  row and one audit row.
- Decision: approve on a non-pending request → 409; approve with no seat → 409; approve closes the
  old enrollment (`CLOSED`, `end_date` set) and creates one `ACTIVE` enrollment for the target
  batch/section/year; invoice reference stored and audited; notification written; approval never
  touches attendance repositories.
- Reject: blank reason → 400; non-pending → 409; writes reason, audit and notification.
- Policy: target course with no prerequisites passes; prerequisite offered by the current course
  passes; prerequisite owned by another course fails with the codes in the message.

Integration (Testcontainers, CI)

- Happy path with history: mark attendance and a correction before the transfer, then approve and
  assert attendance records, corrections, notifications and the old enrollment's program/batch/
  section are unchanged; exactly one `ACTIVE` enrollment remains; `end_date` set; audit rows and one
  new invoice-stub reference exist.
- Seat exhaustion: section at `seat_limit` ⇒ `409`, no enrollment change.
- Concurrent approval of the last seat: two requests for two students, one free seat, decided in
  parallel ⇒ exactly one succeeds, the other gets `409`, and the section count never exceeds the
  limit.
- RBAC: non-admin decide ⇒ `403`; student listing another student's request ⇒ `403`; anonymous ⇒
  `401`.
- Missing prerequisite and duplicate pending request over HTTP ⇒ `409`.

## Acceptance criteria

1. A student with an active enrollment can submit a request for a different section in the same or
   another course; the response carries the request id and `PENDING` status.
2. A second `PENDING` request for the same student is impossible: service `409` **and** partial
   unique index present in `V5`.
3. Approving a request, in one transaction, sets the old enrollment to `CLOSED` with `end_date`,
   creates exactly one `ACTIVE` enrollment for the target section, stores an invoice-stub
   reference, notifies the student and writes `TRANSFER_APPROVED`, `ENROLLMENT_CLOSED`,
   `ENROLLMENT_CREATED` audit rows.
4. Attendance records, corrections, notifications, payments and old invoices are byte-identical
   before and after a transfer (row counts and sampled values asserted).
5. Approving with no free seat returns `409` and changes nothing; two concurrent approvals for the
   last seat leave the section at `seat_limit`, never above it.
6. Rejecting without a reason returns `400`; with a reason it stores the reason, notifies the
   student and writes `TRANSFER_REJECTED`. A decided request cannot be decided again (`409`).
7. `ADMISSION_OFFICER` and `FACULTY` get `403` on the queue and on decisions; a student cannot read
   another student's request (`403`); anonymous access is `401`.
8. A target course whose subjects require a prerequisite the student's course does not offer is
   refused with `409` and an actionable message.
9. `cd backend; mvn -q verify` green; `cd frontend; npx tsc --noEmit; npm run lint; npm run build`
   green.

## Risks / notes

- The prerequisite policy is a deliberately weak proxy until marks exist (Phase 6). It is a port so
  the upgrade is one bean, and the limitation is stated in the plan rather than implied by silence.
- The invoice "stub" is a reference string plus an audit row, not an invoice record, so Phase 7's
  fee schema is not guessed at. Phase 7 must backfill from `transfer_requests.invoice_stub_ref`.
- Section capacity is enforced by a lock plus a count; PostgreSQL cannot express a "no more than N
  rows" CHECK, and a trigger was rejected as opaque. The concurrent integration test is the proof,
  not the comment.
- The old enrollment keeps its program/batch/section — historical attendance queries by section and
  subject keep working. Only `status` and `end_date` change.
- `end_date` is the decision date in UTC; enrollments created before this phase keep `NULL`, which
  reads as "unknown or still active" and is never backfilled with a guess.
- Notifications created here are not withdrawn; the inbox lands in Phase 8. Attendance flags behave
  as documented in Phase 3.
- Timetable consequences of a transfer (a student sitting in new lectures) belong to Phase 5 and are
  not handled here; the transfer only changes enrollment.
- Option lists follow the established convention: batches/sections come from a single page of 100
  active rows, which is the same limit already documented for the admission catalogue.
