# Phase 6 - Exams and Results

Branch: `feat/exams` (cut from `feat/timetable` after Phase 5 is committed).

Source of scope: `docs/prompts/phase-6.md`. Every rule in `AGENTS.md` still applies; the
invariants that drive this phase are "marks corrections are recorded as new history rows, never
silent overwrites" and "results are visible to students only after explicit publication".

## 1. Goal

A faculty member enters the marks of an exam for their own section, the system derives the grade
and grade points from a configured scale, and a super admin publishes the exam so students can see
their marks, grades and semester GPA for the first time. Nothing is ever overwritten: every change
after entry is a correction row with a reason, an actor and a timestamp, and it is audited.

## 2. Scope

In scope

- Exam setup per subject and section: name, maximum marks, passing marks (super admin).
- One-shot marks entry for the whole active section, restricted to the faculty member who holds the
  active allocation for that subject, section and academic year.
- Automatic grade, grade points and PASS/FAIL from configurable bands (configuration, not a table).
- Corrections with reason, full history row, audit entry and a notification to the student.
- Controlled publication per exam, super admin only, audited, notifying every affected student.
- Student report card: published results only, grouped per semester, with semester GPA.
- Faculty view of their own exams and their section's sheet; admin publication control.

Out of scope (noted, not built)

- Database-managed grade scales and per-year scale history; this phase reads a validated
  configuration list. An admin settings screen belongs to Phase 8.
- Transcripts, CGPA across semesters, marksheets as documents, re-evaluation workflow, grace marks.
- Attendance-based exam eligibility. Attendance is already its own module; coupling marks entry to a
  75% rule would need a policy decision and a new failure mode, so it is deliberately absent.
- Admin viewing an arbitrary student's report card; the student endpoint is scoped to the caller.
- Fees, dashboards and the generalised audit log (Phases 7-8). Exam writes already use
  `AuditRecorder`, which is the entry point Phase 8 will surface.

## 3. Decisions and rationale

1. **One `exams` row per (subject, section, academic year, name).** That is the unit marks are
   entered in and the unit that can be published; a separate "exam type" table would add a lookup
   with no behaviour. The unique constraint names the duplicate precisely on a 409.
2. **Academic year is derived from `section.batch.academicYear`, not copied.** Same reasoning as
   Phase 5: one source of truth, no drifting year column. Listing filters by year through the join.
3. **Marks entry is one-shot for the whole active section**, mirroring attendance marking: the
   payload must cover every actively enrolled student exactly once, and a second entry is a 409.
   Any later change goes through the correction endpoint, which is how "never a silent overwrite"
   becomes structural rather than a convention.
4. **Grade, grade points and result status are computed at write time and stored on the result.**
   Deriving them on read would silently rewrite past results when the scale changes. The stored
   snapshot is what GPA uses; a scale change applies to future entry and correction only.
5. **The grade scale is configuration** (`app.exam.grade-scale`), validated at startup: bands in
   descending `min-percent` order, a band starting at 0 so every percentage maps, unique grade
   codes, integer points 0-10. A malformed scale fails the application at boot instead of
   producing wrong grades later.
6. **Publication is per exam and super-admin only.** It requires every active student of the section
   to have a result row (marks or an explicit absence), otherwise the published report card would
   have holes; the refusal names the missing count. Publishing twice is a 409.
7. **Corrections stay possible after publication.** A re-evaluation is a correction of a value, not
   a structural change, and `AGENTS.md` already requires marks corrections to be history rows. Each
   correction is audited and notifies the affected student. Holding marks hostage after publication
   would push corrections outside the system.
8. **Report card grouping key is `subject.semesterNumber`.** `enrollments` carries no semester, and
   adding one would be a schema change outside this phase. Grouping by the subject's semester number
   produces the same card for a regular student and survives a section transfer, because results are
   read by student and subject, never by current section.
9. **GPA = sum(gradePoints x credits) / sum(credits) over the semester's published results, 2 dp
   HALF_UP.** An absence scores 0 points and FAIL and still counts in the denominator, because the
   subject was attempted. A semester with no credits reports `0.00` rather than dividing by zero.
10. **Faculty visibility is the allocation predicate.** A faculty list only shows exams where an
    active `faculty_subject_assignments` row exists for the (subject, section, academic year), which
    is exactly what authorises entry. A faculty member can never open an exam they cannot mark.
11. **Marks entry and correction are FACULTY-only with the allocation check; publish is
    SUPER_ADMIN-only.** The prompt says marks entry is the assigned faculty's job, so a super admin
    receives 403 on the sheet and 403 on corrections. The admin's role is setup and publication.
12. **Correction writes take a row lock** (`findByIdForUpdate`), so two corrections cannot both
    claim the same previous value and produce a history that describes transitions which never
    happened. This is the same guard attendance corrections already use.
13. **Exam result reads are bounded** by the section seat limit and are not paginated (like the
    attendance roster); exam lists are paginated with a whitelisted sort.
14. **The migration is additive.** New tables only, no `ALTER` of an existing table, so there is
    nothing to backfill and no lock risk on populated tables.

## 4. Schema - `V7__init_exam.sql`

```sql
CREATE TABLE exams (
    id               BIGSERIAL PRIMARY KEY,
    subject_id       BIGINT        NOT NULL,
    section_id       BIGINT        NOT NULL,
    name             VARCHAR(64)   NOT NULL,
    max_marks        NUMERIC(6, 2) NOT NULL,
    pass_marks       NUMERIC(6, 2) NOT NULL,
    published_at     TIMESTAMPTZ,
    published_by     BIGINT,
    created_at       TIMESTAMPTZ   NOT NULL DEFAULT now(),
    updated_at       TIMESTAMPTZ   NOT NULL DEFAULT now(),
    CONSTRAINT uq_exams_subject_section_name UNIQUE (subject_id, section_id, name),
    CONSTRAINT ck_exams_max_marks CHECK (max_marks > 0),
    CONSTRAINT ck_exams_pass_marks CHECK (pass_marks > 0 AND pass_marks <= max_marks),
    CONSTRAINT ck_exams_name CHECK (length(btrim(name)) > 0),
    CONSTRAINT ck_exams_published CHECK (
        (published_at IS NULL AND published_by IS NULL)
        OR (published_at IS NOT NULL AND published_by IS NOT NULL)),
    CONSTRAINT fk_exams_subject FOREIGN KEY (subject_id) REFERENCES subjects (id) ON DELETE RESTRICT,
    CONSTRAINT fk_exams_section FOREIGN KEY (section_id) REFERENCES sections (id) ON DELETE RESTRICT,
    CONSTRAINT fk_exams_publisher FOREIGN KEY (published_by) REFERENCES users (id) ON DELETE RESTRICT
);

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
    CONSTRAINT ck_exam_corrections_changed CHECK (
        previous_marks IS DISTINCT FROM new_marks
        OR previous_absent <> new_absent
        OR previous_grade <> new_grade),
    CONSTRAINT ck_exam_corrections_reason CHECK (length(btrim(reason)) > 0),
    CONSTRAINT ck_exam_corrections_status CHECK (
        previous_status IN ('PASS', 'FAIL') AND new_status IN ('PASS', 'FAIL')),
    CONSTRAINT fk_exam_corrections_result
        FOREIGN KEY (exam_result_id) REFERENCES exam_results (id) ON DELETE RESTRICT,
    CONSTRAINT fk_exam_corrections_actor
        FOREIGN KEY (corrected_by) REFERENCES users (id) ON DELETE RESTRICT
);

CREATE INDEX idx_exam_corrections_result_id ON exam_result_corrections (exam_result_id);
```

`marks_obtained <= max_marks` cannot be a row-level CHECK because the bound lives on the parent row;
the service validates it and the tests prove the refusal. The column type keeps two decimals so 47.5
of 50 is representable, matching the money rule's precision discipline without reusing money types.

## 5. Backend file map

### CREATE

| File                                                       | Contents                                                                                                                                         |
| ---------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------ |
| `config/ExamGradingProperties.java`                        | `@ConfigurationProperties("app.exam")` record holding `List<GradeBand>`; nested `GradeBand(minPercent, grade, points)`                           |
| `exam/domain/Exam.java`                                    | subject, section, name, maxMarks, passMarks, publishedAt, publishedBy, `isPublished()`                                                           |
| `exam/domain/ExamResult.java`                              | exam, student, marksObtained, absent, grade, gradePoints, status, enteredBy, enteredAt                                                           |
| `exam/domain/ExamResultStatus.java`                        | `PASS`, `FAIL`                                                                                                                                   |
| `exam/domain/ExamResultCorrection.java`                    | previous/new marks, absence, grade, status, reason, actor, correctedAt                                                                           |
| `exam/repository/ExamRepository.java`                      | `findByIdForUpdate`, `existsBySubjectIdAndSectionIdAndName`, specification-friendly `JpaRepository`                                              |
| `exam/repository/ExamResultRepository.java`                | `findByExamId`, `findByIdForUpdate`, `findByExamIdInAndStudent`, `countByExamId`, bulk `findByStudentIdAndExamPublished`                         |
| `exam/repository/ExamResultCorrectionRepository.java`      | `findByExamResultIdOrderByCorrectedAtDesc`, `findByExamId`                                                                                       |
| `exam/dto/ExamRequest.java`                                | subjectId, sectionId, name, maxMarks, passMarks with Bean Validation                                                                             |
| `exam/dto/ExamResponse.java`                               | exam labels, marks policy, published state, result count                                                                                         |
| `exam/dto/ExamDetailResponse.java`                         | exam plus roster of `ExamResultResponse`                                                                                                         |
| `exam/dto/MarksEntryRequest.java` / `MarkItemRequest.java` | whole-roster payload: studentId, marks or absent                                                                                                 |
| `exam/dto/ExamResultResponse.java`                         | student labels, marks, max, percentage, grade, points, status, corrected flag                                                                    |
| `exam/dto/ExamResultCorrectionRequest.java`                | marks or absent, reason (max 400)                                                                                                                |
| `exam/dto/ExamCorrectionResponse.java`                     | previous/new values, reason, actor, timestamp                                                                                                    |
| `exam/dto/PublishExamResponse.java`                        | published state, results count, notified count                                                                                                   |
| `exam/dto/MyResultsResponse.java`                          | student header plus `List<SemesterResultResponse>`                                                                                               |
| `exam/dto/SemesterResultResponse.java`                     | semester number/name, credits, GPA, `List<SubjectResultResponse>`                                                                                |
| `exam/dto/SubjectResultResponse.java`                      | subject, credits, marks, max, grade, points, status, exam name                                                                                   |
| `exam/service/ExamGrading.java`                            | validates the configured bands once at startup; `Grade evaluate(marks, maxMarks, absent)`                                                        |
| `exam/service/ExamService.java`                            | list (role-scoped), get, create; specification on section/subject/year/published                                                                 |
| `exam/service/ExamResultService.java`                      | enter (one-shot), correct (lock + history + audit + notify), list, correction history                                                            |
| `exam/service/ExamPublishService.java`                     | publish: completeness check, status flip, audit, notify                                                                                          |
| `exam/service/ResultNotifier.java`                         | in-transaction notifications, clipped to column widths                                                                                           |
| `exam/controller/ExamController.java`                      | `/exams`, `/exams/{id}`, `/exams/{id}/results` (PUT), `/exams/{id}/results/{resultId}` (PATCH), `/exams/{id}/corrections`, `/exams/{id}/publish` |
| `exam/controller/ResultController.java`                    | `/results/me`                                                                                                                                    |

### MODIFY

| File                                                | Change                               |
| --------------------------------------------------- | ------------------------------------ |
| `src/main/resources/db/migration/V7__init_exam.sql` | the schema above                     |
| `src/main/resources/application.yml`                | default `app.exam.grade-scale` bands |

No existing Java class changes: `AuditRecorder`, `Notification`, `StudentContext`, `PageResponse`,
`PageRequests`, `SortSanitizer` and the typed exceptions already cover this phase.

## 6. API contract (`/api/v1`)

| Method | Path                             | Roles                            | Behaviour                                                                                                                                                           |
| ------ | -------------------------------- | -------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| GET    | `/exams`                         | SUPER_ADMIN, FACULTY             | page `page,size,sort,search,subjectId,sectionId,published`; faculty scoped to their active allocations; sort whitelist `name,publishedAt,subject.name,section.name` |
| POST   | `/exams`                         | SUPER_ADMIN                      | 201; section active, subject in the section's course; 409 on the unique name, 409 when pass marks exceed max marks or are not positive (400 for field validation)   |
| GET    | `/exams/{id}`                    | SUPER_ADMIN or allocated FACULTY | exam plus roster; 403 for any other faculty member                                                                                                                  |
| PUT    | `/exams/{id}/results`            | allocated FACULTY                | whole active roster exactly once; 409 if results exist; 403 wrong faculty; 400 unknown or duplicate student, marks out of range                                     |
| PATCH  | `/exams/{id}/results/{resultId}` | allocated FACULTY                | correction with reason; 400 blank reason or unchanged value; row locked; history row, audit, student notification                                                   |
| GET    | `/exams/{id}/corrections`        | SUPER_ADMIN or allocated FACULTY | correction history, newest first                                                                                                                                    |
| POST   | `/exams/{id}/publish`            | SUPER_ADMIN                      | 409 when already published or when any active student has no result; audits and notifies                                                                            |
| GET    | `/results/me`                    | STUDENT                          | published results only, grouped per semester, GPA per semester                                                                                                      |

Error envelope unchanged: one `@RestControllerAdvice`, typed exceptions, no new error type.

## 7. Frontend file map

| File                      | Change                                                                                                                                                                                                     |
| ------------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `api/types.ts`            | `Exam`, `ExamResult`, `ExamDetail`, `ExamInput`, `MarksEntryInput`, `ExamResultCorrectionInput`, `ExamCorrection`, `PublishExamResult`, `MyResults`, `SemesterResult`, `SubjectResult`, `ExamResultStatus` |
| `api/resources.ts`        | `listExams`, `getExam`, `createExam`, `enterExamMarks`, `correctExamResult`, `listExamCorrections`, `publishExam`, `fetchMyResults`                                                                        |
| `lib/labels.ts`           | `EXAM_RESULT_STATUS_LABELS/TONES`, `gradeTone` (FAIL is danger, anything else success)                                                                                                                     |
| `pages/ExamsPage.tsx`     | admin: paginated list, create modal, publish with confirmation; faculty: own exams only, no admin actions                                                                                                  |
| `pages/ExamMarksPage.tsx` | roster sheet: marks inputs, absent toggle, one-shot submit; read-only plus correction dialog once entered; correction history modal                                                                        |
| `pages/MyResultsPage.tsx` | student report card, per-semester tables with GPA, "nothing published yet" state                                                                                                                           |
| `App.tsx`                 | `/exams` (SUPER_ADMIN, FACULTY), `/exams/:id/results` (SUPER_ADMIN, FACULTY), `/results` (STUDENT)                                                                                                         |
| `components/Sidebar.tsx`  | nav entries and footer "Phase 6 - Exams and results"                                                                                                                                                       |
| `pages/DashboardPage.tsx` | shortcuts and role descriptions                                                                                                                                                                            |

No new dependency. Marks entry is a form per student, never a spreadsheet widget.

## 8. Tests

Unit (Mockito, always run)

- `ExamGradingTest`: exact band boundaries (89.99 and 90.00 map to different grades), 100% and 0%
  map to the outermost bands, absence always FAIL with 0 points, scale validation rejects gaps,
  duplicate codes and descending-order mistakes.
- `ExamServiceTest`: duplicate name -> 409; inactive section -> 409; subject from another course ->
  409; faculty list contains only allocated exams; faculty get of a foreign exam -> 403; publish
  filter.
- `ExamResultServiceTest`: entry requires every active student exactly once (missing, duplicate,
  foreign student each -> 400); second entry -> 409; marks below 0 or above max -> 400; wrong
  faculty -> 403; correction requires a reason, refuses an unchanged value, writes one history row
  with the previous values, audits and notifies; stored grade is not recomputed after a scale
  change.
- `ExamPublishServiceTest`: publish with a missing result -> 409 naming the count; publish flips the
  state, audits and notifies each student once; second publish -> 409.
- `ExamResultsQueryTest` (or a service test): semester GPA maths - weighted average, absence counted
  in the denominator at 0 points, empty semester 0.00, rounding HALF_UP at 2 dp; unpublished exams
  excluded.

Integration (`ExamIntegrationTest`, CI-only, Testcontainers)

- Faculty of the section enters marks, super admin publishes, then `/results/me` shows them.
- Before publication `/results/me` returns no results for that exam.
- A faculty member who is not allocated gets 403 on GET, PUT and PATCH.
- Student cannot create an exam or publish (403).
- Duplicate exam 409; second publish 409; correction after publication changes the shown mark and
  keeps the previous one in the history endpoint.
- Marks out of range 400 at the HTTP boundary.

## 9. Acceptance criteria

1. `mvn -q verify` green; each rule above has at least one test that tries to break it.
2. A faculty member can enter a whole section's marks once, and correcting one mark requires a
   reason, keeps the previous value and notifies the student.
3. Students see nothing until a super admin publishes, then see marks, grades and semester GPA.
4. Publish and every correction are audit rows; a duplicate or incomplete publish is refused.
5. `tsc --noEmit`, `eslint .`, `vite build` clean.

## 10. Risks and mitigations

| Risk                                          | Mitigation                                                                            |
| --------------------------------------------- | ------------------------------------------------------------------------------------- |
| Grade scale changed mid-year rewrites history | grade and points are stored per result; scale changes affect new writes only          |
| Marks outside 0..max corrupt GPA              | service validation plus tests at both boundaries; GPA derives from stored points only |
| Publish with holes in the roster              | completeness check before the state flip, one transaction                             |
| Correction races overwrite each other         | row lock on the result, history row records the previous value                        |
| Report card leaks unpublished marks           | every student query joins on `exams.published_at IS NOT NULL`; tested                 |
| Faculty sees another section's exam           | lists and reads are scoped by the allocation predicate; 403 tested                    |
| GPA arithmetic drift across services          | one `ExamGrading`/GPA helper used by publish and student read, 2 dp HALF_UP           |
| Notification burst on publish                 | one message per student with a result row; sections are seat-limited                  |
