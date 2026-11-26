# Phase 5 — Timetable with Conflict Detection

Branch: `feat/timetable` (cut from `feat/transfer`).
Binding rules: `AGENTS.md` (invariant 4 + 7), `docs/prompts/phase-5.md`.

## 1. Goal

A timetable coordinator builds a **weekly** schedule per section, the server refuses every
collision (faculty, room, student group) with an overlap check that still allows back-to-back
classes, publishing turns the weekly pattern into individual `lecture_sessions` (Phase 3), and
either kind of session can be cancelled or rescheduled with a reason that students and faculty can
read. Faculty and students get a read-only weekly view; an unpublished timetable is never visible
to a student.

## 2. Scope

In scope

- `timetables` header per section with `DRAFT` / `PUBLISHED` state.
- `timetable_slots`: subject, faculty, day of week, start/end time, room.
- Overlap detection on slot create/update, on lecture create, and on lecture reschedule.
- Publishing generates `lecture_sessions` for a bounded horizon, idempotently.
- Cancel and reschedule of a single lecture with a mandatory reason, history row and audit.
- Notifications on publish, cancel and reschedule (affected students + faculty).
- Coordinator grid editor; faculty and student weekly views.

Out of scope (noted, not built)

- Regenerating or unpublishing a published timetable (lecture-level cancel/reschedule is the
  supported correction path — the school year is long, sessions are cheap, and republishing would
  have to cancel an unknown set of already-held classes).
- Drag-and-drop grid editing, room master data (rooms stay free text, as in Phase 3), holiday
  calendars, recurring exceptions, exam timetables (Phase 6), substitution of a faculty member
  mid-term.

## 3. Decisions and rationale

1. **One timetable per section.** `timetables.section_id` is unique. Academic year is derived from
   `sections.batch.academic_year` (same reasoning as the Phase 4 transfer target), so the header can
   never disagree with its section about the year.
2. **Draft/published lives on the header, not on the slot.** Publishing is one atomic decision for a
   whole section, and it is what creates the lecture rows — a per-slot flag would allow half a week
   to be live.
3. **Published timetables are immutable in Phase 5.** Slot create/update/delete answers 409 once the
   header is `PUBLISHED`; the coordinator uses lecture cancel/reschedule instead. This keeps the
   generated sessions and the weekly pattern from drifting apart without a regeneration engine.
4. **Slot conflicts are checked against every timetable, not only published ones.** A room or a
   teacher is physically held by a draft as well, so filtering on `PUBLISHED` would let two
   coordinators double-book while planning.
5. **Overlap predicate is half-open: `start < other.end AND other.start < end`.** A 10:00-11:00
   lecture followed by 11:00-12:00 is therefore legal, while 10:00-11:00 overlapping 10:30-11:30 is
   rejected. This is the single definition used by slots, lecture create and lecture reschedule.
6. **Overlap pre-checks are serialised by a transaction-scoped PostgreSQL advisory lock** taken by
   every timetable write (`pg_advisory_xact_lock(hashtext('timetable-write'))`). Without it two
   concurrent requests can both pass the "no overlap" read and both insert. Timetable edits are
   human-paced, so a single coarse lock costs nothing and closes the race; the existing
   `uq_lecture_sessions_*` constraints remain as a backstop.
7. **Conflict reporting is a 409 with a precise sentence** naming the colliding subject, section,
   teacher, room, day/date and time band. The response envelope's `details` map stays reserved for
   bean-validation failures, so no new exception type is introduced.
8. **Publishing generates a bounded horizon.** `app.timetable.generate-weeks` (default 12, 1-52)
   from `max(today, academic-year start)`, clipped to the academic-year end. Generating the whole
   year would write hundreds of rows that a later timetable change would immediately invalidate.
9. **Generation is idempotent and never fails the publish on a pre-existing session.** A date is
   skipped when the slot already has a session, or when a manual lecture already occupies the same
   section, teacher or room. The publish response reports `generated` and `skipped` counts and both
   numbers are audited.
10. **Cancellation is only allowed before attendance is marked.** Attendance is the evidence a class
    happened; cancelling it afterwards would corrupt the attendance percentage. Marking a cancelled
    lecture is refused for the same reason.
11. **Reasons are stored twice on purpose:** on `lecture_sessions.cancelled_reason` (so the schedule
    view can show why a slot is dark) and in `lecture_changes` (so a reschedule keeps its reason and
    its previous time after the session row has moved). Both also go to the audit log.
12. **Lecture status is additive.** `lecture_sessions.status` defaults to `SCHEDULED`, so Phase 3
    rows and every existing query keep working unchanged.

## 4. Schema — `V6__init_timetable.sql`

```
timetables
  id, section_id UNIQUE, status ('DRAFT'|'PUBLISHED'), published_at, published_by,
  created_at, updated_at
  CHECK: DRAFT => no published_*; PUBLISHED => both published_* present
  FK section -> sections(id) RESTRICT, published_by -> users(id) RESTRICT

timetable_slots
  id, timetable_id, subject_id, faculty_user_id, day_of_week INT (1=Mon..7=Sun),
  start_time, end_time, room VARCHAR(60), created_at, updated_at
  CHECK: day_of_week between 1 and 7; end_time > start_time; room not blank
  UNIQUE (timetable_id, day_of_week, start_time)
  FK timetable -> timetables(id) CASCADE, subject/faculty RESTRICT
  INDEX (subject_id), (faculty_user_id, day_of_week), (room, day_of_week)

lecture_sessions (ALTER, additive)
  + timetable_slot_id BIGINT NULL  FK -> timetable_slots(id) RESTRICT
  + status VARCHAR(16) NOT NULL DEFAULT 'SCHEDULED'
  + cancelled_reason VARCHAR(400) NULL
  + cancelled_at TIMESTAMPTZ NULL
  CHECK status in ('SCHEDULED','CANCELLED')
  CHECK status='CANCELLED' <=> cancelled_reason and cancelled_at present
  UNIQUE (timetable_slot_id, session_date)      -- generation idempotency
  INDEX (timetable_slot_id), (status, session_date)

lecture_changes
  id, lecture_session_id, change_type ('CANCELLED'|'RESCHEDULED'), reason VARCHAR(400),
  previous_date/start_time/end_time/room, new_date/start_time/end_time/room, actor_id, timestamps
  CHECK reason not blank; change_type shape (CANCELLED has no new_*, RESCHEDULED has all of them)
  FK lecture_session RESTRICT, actor -> users RESTRICT
  INDEX (lecture_session_id)
```

`seed` / backfill: none. Existing lectures keep `status='SCHEDULED'`, `timetable_slot_id NULL`.
`ddl-auto=validate` stays on; Hibernate never creates these.

## 5. Backend file map

### CREATE

| File                                                     | Contents                                                                      |
| -------------------------------------------------------- | ----------------------------------------------------------------------------- |
| `common/locking/TimetableWriteLock.java`                 | `acquire()` — `pg_advisory_xact_lock`, `MANDATORY` propagation                |
| `config/TimetableProperties.java`                        | `@ConfigurationProperties("app.timetable")` record, `generateWeeks` 1-52      |
| `timetable/domain/TimetableStatus.java`                  | `DRAFT`, `PUBLISHED`                                                          |
| `timetable/domain/Timetable.java`                        | header entity                                                                 |
| `timetable/domain/TimetableSlot.java`                    | weekly slot entity                                                            |
| `timetable/domain/LectureChange.java`                    | change history row (`changeType`, reason, before/after)                       |
| `timetable/domain/LectureChangeType.java`                | `CANCELLED`, `RESCHEDULED`                                                    |
| `timetable/repository/TimetableRepository.java`          | spec + graph finders, `findBySectionId`, `findByIdForUpdate`                  |
| `timetable/repository/TimetableSlotRepository.java`      | `findByTimetableId...`, 3 overlap projections with `excludeId`                |
| `timetable/repository/SlotOverlapRow.java`               | projection: slot + subject/section/faculty labels                             |
| `timetable/repository/LectureChangeRepository.java`      | `findByLectureIdOrderByCreatedAtDesc` (graph on actor)                        |
| `timetable/dto/TimetableRequest.java`                    | `sectionId`                                                                   |
| `timetable/dto/TimetableSlotRequest.java`                | subject, faculty, day, start, end, room (validated)                           |
| `timetable/dto/TimetableSlotResponse.java`               | slot + `dayName`                                                              |
| `timetable/dto/TimetableResponse.java`                   | header + section/batch/course/year labels + `slotCount`                       |
| `timetable/dto/TimetableDetailResponse.java`             | header + slots                                                                |
| `timetable/dto/MyTimetableResponse.java`                 | `published`, section labels, slots                                            |
| `timetable/dto/PublishResultResponse.java`               | `generatedSessions`, `skippedSessions`, status, `publishedAt`                 |
| `timetable/dto/LectureCancelRequest.java`                | `reason` (required)                                                           |
| `timetable/dto/LectureRescheduleRequest.java`            | date, start, end, room, reason                                                |
| `timetable/dto/LectureChangeResponse.java`               | history row + `changedByName`                                                 |
| `timetable/service/TimetableConflictChecker.java`        | slot-level `requireNoConflict(...)`, message builder                          |
| `timetable/service/TimetableService.java`                | list, get (record-level), `readMine`, create, addSlot, updateSlot, removeSlot |
| `timetable/service/TimetablePublishService.java`         | publish + `generateSessions` + notifications                                  |
| `timetable/service/LectureChangeService.java`            | cancel, reschedule, history (record-level read)                               |
| `timetable/controller/TimetableController.java`          | 7 endpoints                                                                   |
| `attendance/service/LectureScheduleGuard.java`           | date-level `requireNoConflict(...)` used by create + reschedule               |
| `attendance/domain/LectureStatus.java`                   | `SCHEDULED`, `CANCELLED`                                                      |
| `attendance/dto/LectureOverlapRow.java` (repository pkg) | projection for lecture overlap messages                                       |

### MODIFY

| File                                                          | Change                                                                                                                                                                                            |
| ------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `attendance/domain/LectureSession.java`                       | `timetableSlotId`, `status`, `cancelledReason`, `cancelledAt`                                                                                                                                     |
| `attendance/repository/LectureSessionRepository.java`         | 3 overlap queries (`SCHEDULED`, date, `id <> excludeId`), `findSessionDatesBySlotId`, `findForSectionInRange`, `findForFacultyInRange`, `findForRoomsInRange`, `findByIdForUpdate` already exists |
| `attendance/dto/LectureResponse.java`                         | `status`, `cancelledReason`, `cancelledAt`, `timetableSlotId`                                                                                                                                     |
| `attendance/service/LectureService.java`                      | take write lock, use `LectureScheduleGuard` instead of same-start `existsBy*`, new `list` filter `status`? (no)                                                                                   |
| `attendance/service/AttendanceService.java`                   | refuse marking a `CANCELLED` lecture                                                                                                                                                              |
| `attendance/controller/LectureController.java`                | `POST /{id}/cancel`, `POST /{id}/reschedule`, `GET /{id}/changes`                                                                                                                                 |
| `academic/repository/FacultySubjectAssignmentRepository.java` | (reuse existing `existsBy...ActiveTrue`)                                                                                                                                                          |
| `resources/application.yml`                                   | `app.timetable.generate-weeks`                                                                                                                                                                    |
| `backend/src/test/.../attendance/LectureServiceTest.java`     | conflict expectations move to the guard                                                                                                                                                           |

No existing endpoint changes shape except `LectureResponse`, which only gains fields.

## 6. API contract (`/api/v1`)

| Method | Path                              | Roles                              | Behaviour                                                                                     |
| ------ | --------------------------------- | ---------------------------------- | --------------------------------------------------------------------------------------------- |
| GET    | `/timetables`                     | SUPER_ADMIN, TIMETABLE_COORDINATOR | page `page,size,sort,search,status,sectionId`; sort whitelist `createdAt,status,section.name` |
| GET    | `/timetables/mine`                | FACULTY, STUDENT                   | own weekly view; student slots only when published                                            |
| GET    | `/timetables/{id}`                | authenticated                      | oversight: all slots; faculty: own slots only; student: own section, published only           |
| POST   | `/timetables`                     | SUPER_ADMIN, TIMETABLE_COORDINATOR | create DRAFT for a section; 409 if one exists                                                 |
| POST   | `/timetables/{id}/slots`          | SUPER_ADMIN, TIMETABLE_COORDINATOR | add slot; DRAFT only; 409 on conflict                                                         |
| PUT    | `/timetables/{id}/slots/{slotId}` | SUPER_ADMIN, TIMETABLE_COORDINATOR | update slot; DRAFT only; 409 on conflict                                                      |
| DELETE | `/timetables/{id}/slots/{slotId}` | SUPER_ADMIN, TIMETABLE_COORDINATOR | remove slot; DRAFT only                                                                       |
| POST   | `/timetables/{id}/publish`        | SUPER_ADMIN, TIMETABLE_COORDINATOR | generate sessions, notify, audit                                                              |
| POST   | `/lectures/{id}/cancel`           | SUPER_ADMIN, TIMETABLE_COORDINATOR | reason required; 409 if marked/cancelled                                                      |
| POST   | `/lectures/{id}/reschedule`       | SUPER_ADMIN, TIMETABLE_COORDINATOR | conflict re-check; 409 if marked/cancelled                                                    |
| GET    | `/lectures/{id}/changes`          | authenticated (lecture visibility) | change history                                                                                |

Status/error mapping follows Phase 4: unknown id → 404, inactive/blocked rule → 409
`BUSINESS_RULE_VIOLATION`, overlap/duplicate → 409 `CONFLICT`, malformed/unknown enum → 400
`INVALID_REQUEST`.

## 7. Frontend file map

| File                           | Change                                                                                                                                                                                                                                                                                             |
| ------------------------------ | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `api/types.ts`                 | `TimetableStatus`, `Timetable`, `TimetableSlot`, `TimetableDetail`, `TimetableInput`, `TimetableSlotInput`, `PublishResult`, `MyTimetable`, `LectureStatus`, `LectureCancelInput`, `LectureRescheduleInput`, `LectureChange`; `Lecture` gains `status/cancelledReason/cancelledAt/timetableSlotId` |
| `api/resources.ts`             | `listTimetables`, `getTimetable`, `fetchMyTimetable`, `createTimetable`, `addTimetableSlot`, `updateTimetableSlot`, `removeTimetableSlot`, `publishTimetable`, `cancelLecture`, `rescheduleLecture`, `listLectureChanges`                                                                          |
| `lib/labels.ts`                | `TIMETABLE_STATUS_LABELS/OPTIONS/TONES`, `LECTURE_STATUS_LABELS/TONES`, `DAY_LABELS/DAY_OPTIONS`, `dayLabel`                                                                                                                                                                                       |
| `lib/timetable.ts`             | pure helpers: `sortSlots`, `groupSlotsByDay`, `timeBands`, `gridDays`, `slotsInBand`, `slotTimeLabel` (no network)                                                                                                                                                                                 |
| `components/TimetableGrid.tsx` | day columns x distinct time bands, optional per-slot actions; no drag-and-drop                                                                                                                                                                                                                     |
| `lib/optionSources.ts`         | unchanged: the editor reuses `loadSectionOptions`, `loadSubjectOptions`, `loadFacultyOptions`/`loadAssignedFacultyOptions`                                                                                                                                                                         |
| `pages/TimetablePage.tsx`      | coordinator: list with status/section filters, create header, detail editor with add/edit/remove slot, publish + publish result banner, frozen-week read-only mode                                                                                                                                 |
| `pages/MyTimetablePage.tsx`    | faculty + student weekly grid and the "not published yet" notice                                                                                                                                                                                                                                   |
| `pages/LecturesPage.tsx`       | status badge and cancelled reason; cancel, reschedule and change history for SUPER_ADMIN/TIMETABLE_COORDINATOR                                                                                                                                                                                     |
| `App.tsx`                      | `/timetables` (oversight), `/my-timetable` (faculty, student)                                                                                                                                                                                                                                      |
| `components/Sidebar.tsx`       | nav entries + footer "Phase 5 - Weekly timetable"                                                                                                                                                                                                                                                  |
| `pages/DashboardPage.tsx`      | shortcuts and role descriptions                                                                                                                                                                                                                                                                    |

No new dependency. Grid is a Tailwind table (days as columns, ordered slots as rows), no drag-and-drop.

## 8. Tests

Unit (Mockito, always run)

- `TimetableConflictCheckerTest`: back-to-back allowed; 1-minute overlap rejected; each of the three
  dimensions produces its own message; `excludeId` lets a slot update keep its own time.
- `TimetableServiceTest`: create duplicate → 409; create on inactive section → 409; slot subject from
  another course → 409; faculty without allocation → 409; add/update/delete on a PUBLISHED header →
  409; update of a slot from another timetable → 404; `readMine` for a student with an unpublished
  timetable returns `published=false` and no slots; student detail of another section → 403;
  faculty detail filters foreign slots; role without access → 403.
- `TimetablePublishServiceTest`: generation walks every matching weekday in the window, skips the
  slot's existing dates and colliding manual lectures, flips status, notifies students+faculty,
  audits counts, second publish → 409, empty timetable → 409.
- `LectureChangeServiceTest`: cancel writes status+reason+history+audit+notification; cancel of a
  marked lecture → 409; cancel twice → 409; reschedule into a conflict → 409 (nothing changed);
  reschedule updates the session and records previous values; reschedule of a cancelled lecture → 409.
- `LectureServiceTest` (modified): conflict cases now assert the guard's message; creation takes the
  write lock.
- `AttendanceServiceTest` (modified): marking a cancelled lecture → 409.

Integration (`TimetableIntegrationTest`, CI-only, Testcontainers)

- Student sees the timetable only after publish; before publish `published=false` and no slots.
- Student cannot read another section's timetable (403).
- Faculty sees only their own slots.
- RBAC: faculty/student/admission officer cannot create a timetable or a slot (403).
- Faculty conflict across two sections → 409 with the other section named in the message.
- Room conflict, section conflict, back-to-back accepted.
- Publish twice → 409; publish generates sessions that then appear in `/lectures`.
- Reschedule into a clash → 409; successful reschedule is visible in `/lectures/{id}`.
- Cancel then mark attendance → 409.

## 9. Acceptance criteria

1. `mvn -o verify` green; every new rule above has at least one test that tries to break it.
2. A coordinator can build a week for a section, see a conflict message naming the colliding record,
   publish, and the lectures appear in the existing lecture list.
3. A student sees nothing until publish, then sees only their own section; a faculty member sees only
   their own classes.
4. Cancel and reschedule require a reason, keep the old time in history, notify the affected people
   and are audited.
5. `tsc --noEmit`, `eslint .`, `vite build` clean.

## 10. Risks and mitigations

| Risk                                                | Mitigation                                                                                              |
| --------------------------------------------------- | ------------------------------------------------------------------------------------------------------- |
| Overlap race between two coordinators               | advisory lock on every timetable write, plus existing unique constraints                                |
| Publish generates a huge number of rows             | bounded horizon (`generate-weeks`, default 12, max 52), clipped to the academic year                    |
| Duplicate session on republish                      | skipped dates + `UNIQUE (timetable_slot_id, session_date)`                                              |
| Cancellation after attendance corrupts percentages  | 409 until attendance is marked; marking a cancelled lecture also 409                                    |
| `ddl-auto=validate` drift                           | migration and entities written together, verified against real PostgreSQL 16                            |
| Existing Phase 3 tests coupled to same-start checks | rewritten against the shared guard, same user-visible 409 semantics                                     |
| Notification burst on publish                       | one notification per active student of the section plus one per slot teacher; sections are seat-limited |
