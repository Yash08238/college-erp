# Phase 8: Dashboards, Notifications, Audit Logs

Rules for this phase (apply to every phase file):
- Read AGENTS.md first. Its rules and invariants are binding.
- Work on the branch named below (create from main if missing). Never commit to main.
- Step 1: write the architect plan to docs/plans/<phase>.md (files, schema, endpoints, acceptance criteria, risks) before any code.
- Step 2: build Part A (backend) fully, run `cd backend; mvn -q verify`, fix until green.
- Step 3: build Part B (frontend) for this phase, run `cd frontend; npx tsc --noEmit; npm run lint; npm run build`, fix until green.
- Step 4: self-audit the diff against the AGENTS.md invariants and OWASP basics; list any gaps honestly.
- Step 5: propose a conventional commit message and WAIT for my confirmation. Never commit or push on your own.
- Out of scope: anything from later phases. Note ideas, do not build them.

Branch: feat/dashboards-audit

## Part A — Backend
- Notification service completed: admission decisions, timetable changes, low attendance, published results, fee dues, transfer decisions; list/mark-read per user.
- Audit log completed and verified for: admissions, enrollments, transfers, timetable changes, attendance corrections, marks changes, result publication, payments, role changes (action, user, timestamp, affected record, change details). Read-only, filterable, paginated, SUPER_ADMIN only. Add a test per audited action.
- Per-role dashboard endpoints with aggregate queries (no N+1, indexed).
## Part B — Frontend
- Dashboards for all 6 roles, notification bell/list, audit log viewer for Super Admin.
- Final pass: README with Docker setup, Swagger link, GitHub Actions CI (backend verify + frontend build), seed/demo data script.
