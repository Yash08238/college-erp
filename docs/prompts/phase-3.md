# Phase 3: Lectures and Attendance

Rules for this phase (apply to every phase file):
- Read AGENTS.md first. Its rules and invariants are binding.
- Work on the branch named below (create from main if missing). Never commit to main.
- Step 1: write the architect plan to docs/plans/<phase>.md (files, schema, endpoints, acceptance criteria, risks) before any code.
- Step 2: build Part A (backend) fully, run `cd backend; mvn -q verify`, fix until green.
- Step 3: build Part B (frontend) for this phase, run `cd frontend; npx tsc --noEmit; npm run lint; npm run build`, fix until green.
- Step 4: self-audit the diff against the AGENTS.md invariants and OWASP basics; list any gaps honestly.
- Step 5: propose a conventional commit message and WAIT for my confirmation. Never commit or push on your own.
- Out of scope: anything from later phases. Note ideas, do not build them.

Branch: feat/attendance

## Part A — Backend
- Lecture sessions (date, time, subject, faculty, room, student group) with basic create/list; faculty see only their assigned lectures.
- Attendance: one record per student per lecture (PRESENT/ABSENT/LATE), UNIQUE(student_id, lecture_session_id) at DB level, bulk marking per lecture, only the assigned faculty may mark.
- Corrections require a reason, keep the previous value, and write an audit row (attendance_corrections history table).
- Subject-wise and overall percentage; configurable threshold (default 75%) auto-flags low attendance and creates a notification record.
- Student endpoints: own attendance only (record-level check).
- Tests: duplicate prevention at DB and API level, wrong-faculty 403, correction without reason rejected, percentage math, threshold flagging.
## Part B — Frontend
- Faculty: lecture list, mark-attendance screen. Student: lecture-wise and subject-wise attendance with low-attendance warning.
