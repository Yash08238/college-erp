# Phase 2: Admission and Initial Enrollment

Rules for this phase (apply to every phase file):
- Read AGENTS.md first. Its rules and invariants are binding.
- Work on the branch named below (create from main if missing). Never commit to main.
- Step 1: write the architect plan to docs/plans/<phase>.md (files, schema, endpoints, acceptance criteria, risks) before any code.
- Step 2: build Part A (backend) fully, run `cd backend; mvn -q verify`, fix until green.
- Step 3: build Part B (frontend) for this phase, run `cd frontend; npx tsc --noEmit; npm run lint; npm run build`, fix until green.
- Step 4: self-audit the diff against the AGENTS.md invariants and OWASP basics; list any gaps honestly.
- Step 5: propose a conventional commit message and WAIT for my confirmation. Never commit or push on your own.
- Out of scope: anything from later phases. Note ideas, do not build them.

Branch: feat/admission

## Part A — Backend
- Admission application: student details, chosen program/batch/section/academic year, document checklist and verification, eligibility check (seat availability, prerequisites), approve/reject with reason.
- On approval, in ONE @Transactional operation: generate unique student ID, create student profile, create student login account (initial credentials flow), create active enrollment, write audit entries, create an admission-decision notification record. Any failure rolls back everything.
- ADMISSION_OFFICER-only endpoints; student role cannot access. List/search/filter applications with pagination.
- Flyway migration for students, admission_applications, documents, enrollments (one active enrollment per student enforced by constraint).
- Tests: approval creates all records; forced failure mid-way leaves zero partial records; duplicate student ID impossible; seat-full rejection; 401/403 cases.
## Part B — Frontend
- Admission Officer screens: application form, document verification, approve/reject with reason, application list with search/filter, result view showing generated student ID.
