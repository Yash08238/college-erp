# Phase 5: Timetable with Conflict Detection

Rules for this phase (apply to every phase file):
- Read AGENTS.md first. Its rules and invariants are binding.
- Work on the branch named below (create from main if missing). Never commit to main.
- Step 1: write the architect plan to docs/plans/<phase>.md (files, schema, endpoints, acceptance criteria, risks) before any code.
- Step 2: build Part A (backend) fully, run `cd backend; mvn -q verify`, fix until green.
- Step 3: build Part B (frontend) for this phase, run `cd frontend; npx tsc --noEmit; npm run lint; npm run build`, fix until green.
- Step 4: self-audit the diff against the AGENTS.md invariants and OWASP basics; list any gaps honestly.
- Step 5: propose a conventional commit message and WAIT for my confirmation. Never commit or push on your own.
- Out of scope: anything from later phases. Note ideas, do not build them.

Branch: feat/timetable

## Part A — Backend
- Weekly timetable slots (subject, faculty, classroom, batch/section, day, start/end time) generating individual lecture sessions (reuse Phase 3 lecture_sessions).
- Conflict detection on create/update/reschedule for faculty, room, and student group using proper overlap logic (back-to-back allowed). Return clear conflict details.
- Cancel and reschedule lectures (with reason), publish timetable (draft vs published), notify affected students/faculty, audit all changes.
- TIMETABLE_COORDINATOR manages; faculty and students get read-only views of their own schedule.
- Tests: each conflict type, boundary overlap cases, reschedule into a conflict rejected, unpublished timetable hidden from students.
## Part B — Frontend
- Coordinator weekly grid editor with conflict messages, cancel/reschedule, publish. Faculty and student weekly/daily views.
