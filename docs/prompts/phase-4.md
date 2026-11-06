# Phase 4: Course Transfer

Rules for this phase (apply to every phase file):
- Read AGENTS.md first. Its rules and invariants are binding.
- Work on the branch named below (create from main if missing). Never commit to main.
- Step 1: write the architect plan to docs/plans/<phase>.md (files, schema, endpoints, acceptance criteria, risks) before any code.
- Step 2: build Part A (backend) fully, run `cd backend; mvn -q verify`, fix until green.
- Step 3: build Part B (frontend) for this phase, run `cd frontend; npx tsc --noEmit; npm run lint; npm run build`, fix until green.
- Step 4: self-audit the diff against the AGENTS.md invariants and OWASP basics; list any gaps honestly.
- Step 5: propose a conventional commit message and WAIT for my confirmation. Never commit or push on your own.
- Out of scope: anything from later phases. Note ideas, do not build them.

Branch: feat/transfer

## Part A — Backend
- Student submits a transfer request with a reason. System checks eligibility, prerequisites, seat availability.
- SUPER_ADMIN approves or rejects with a recorded reason. Approval in ONE transaction: close old enrollment (status CLOSED, end date), create new active enrollment, generate a new invoice stub for the new course (invoice module arrives in Phase 7: create a minimal hook/interface now), notify student, write audit entries.
- NEVER delete or modify previous attendance, marks, payments, or old invoices. Add tests proving it.
- Prevent race conditions on seat count (locking or constraint). Only one pending request per student.
- Tests: approve, reject, no-seat, missing prerequisite, concurrent approvals on the last seat, history preserved, 403 for non-admin decisions.
## Part B — Frontend
- Student: submit and track transfer requests. Super Admin: pending queue, decision screen with reason, history.
