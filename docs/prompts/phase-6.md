# Phase 6: Exams and Results

Rules for this phase (apply to every phase file):
- Read AGENTS.md first. Its rules and invariants are binding.
- Work on the branch named below (create from main if missing). Never commit to main.
- Step 1: write the architect plan to docs/plans/<phase>.md (files, schema, endpoints, acceptance criteria, risks) before any code.
- Step 2: build Part A (backend) fully, run `cd backend; mvn -q verify`, fix until green.
- Step 3: build Part B (frontend) for this phase, run `cd frontend; npx tsc --noEmit; npm run lint; npm run build`, fix until green.
- Step 4: self-audit the diff against the AGENTS.md invariants and OWASP basics; list any gaps honestly.
- Step 5: propose a conventional commit message and WAIT for my confirmation. Never commit or push on your own.
- Out of scope: anything from later phases. Note ideas, do not build them.

Branch: feat/exams

## Part A — Backend
- Exam setup (subject, max marks, passing criteria), marks entry by the assigned FACULTY only with validation (0..max), automatic grade and GPA calculation (configurable grade scale), report card per student per semester.
- Marks corrections keep full history (old value, new value, reason, who, when) and are audited.
- Controlled result publication: students can see results only after SUPER_ADMIN/authorized publish; publish is audited and triggers notifications.
- Tests: validation bounds, wrong-faculty 403, unpublished results hidden from students, GPA math with edge cases, correction history.
## Part B — Frontend
- Faculty marks entry, admin publication control, student results and report card view.
