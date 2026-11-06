# College ERP — Project Rules

> Project-level rules. These override the global Jarvis `AGENTS.md` where they conflict
> (the global TypeScript/Python/npm/pytest assumptions do NOT apply to the backend).

## Product
Centralized college management platform. 6 roles: SUPER_ADMIN, ADMISSION_OFFICER,
TIMETABLE_COORDINATOR, FACULTY, ACCOUNTS_STAFF, STUDENT.
Priority: data integrity > security > usability > feature count.

## Stack
- Backend: Java 21, Spring Boot 3, Spring Security (JWT), Bean Validation, Spring Data JPA, Maven
- DB: PostgreSQL 16, **Flyway** migrations
- Frontend: React + TypeScript (strict) + Tailwind CSS, Vite
- Tests: JUnit 5, Mockito, Spring Boot integration tests (Testcontainers/Postgres)
- DevOps: Docker + docker-compose, OpenAPI/Swagger (springdoc), GitHub Actions

## Repo Layout
```
backend/    Spring Boot app (package-by-module: com.college.erp.<module>)
frontend/   React + TS app
docs/       plans, ADRs, API notes (TACTIX plans go in docs/plans/)
docker-compose.yml
```
Backend modules: auth, academic, admission, timetable, attendance, transfer, exam, fee, dashboard, notification, audit.
Each module has: `controller/ service/ repository/ domain/ dto/ mapper/`.

## Commands (run from repo root)
| Purpose | Command |
|---|---|
| Backend tests | `cd backend; mvn -q test` |
| Full verify | `cd backend; mvn -q verify` |
| Run backend | `cd backend; mvn spring-boot:run` |
| Frontend typecheck | `cd frontend; npx tsc --noEmit` |
| Frontend lint/build | `cd frontend; npm run lint; npm run build` |
| Frontend tests | `cd frontend; npm test` |
| Local stack | `docker compose up -d` |

Shell is PowerShell on Windows: use `;` not `&&`.

## Backend Rules
- Controllers are thin: validate (`@Valid`), delegate to service, return DTOs. **Never expose JPA entities.**
- Business logic and `@Transactional` live in services. Read-only methods use `@Transactional(readOnly = true)`.
- Authorization on EVERY endpoint: `@PreAuthorize` role check plus record-level checks
  (a student sees only their own data; faculty only their assigned subjects/lectures).
- One API response envelope for all endpoints; errors via a single `@RestControllerAdvice`
  with typed exceptions (NotFound, Conflict, Validation, Forbidden, BusinessRule). Never catch bare `Exception`.
- List endpoints: pagination (`Pageable`), filtering and search. No unbounded lists.
- Money = `BigDecimal` / `NUMERIC(12,2)`. Never `double`/`float`.
- Time = `Instant` / `LocalDate`/`LocalTime` with explicit timezone policy (store UTC).
- Passwords: BCrypt. JWT: short expiry, secret from env, never in repo.
- No secrets, tokens, or passwords in code, logs, or committed files. Config via env vars / `.env` (gitignored).

## Database Rules (Flyway)
- Migrations in `backend/src/main/resources/db/migration/V<n>__<desc>.sql`. Forward-only.
- **NEVER edit a migration that has been applied/committed.** Add a new one.
- `spring.jpa.hibernate.ddl-auto=validate`. Hibernate never generates schema.
- Every table: PK, FKs with explicit `ON DELETE` policy, NOT NULL, CHECK and UNIQUE constraints.
- Index every FK and every column used in filters/search.

## Domain Invariants (never violate; SENTINEL blocks on these)
1. **Admission** = ONE transaction: student ID + profile + login account + enrollment. All or nothing.
2. **Attendance**: UNIQUE(student_id, lecture_session_id). Corrections require a reason and write an audit row.
3. **Transfer**: approval closes old enrollment and creates a new active one. Attendance, marks, payments,
   and old invoices are NEVER deleted or modified. New invoice for the new course.
4. **Timetable**: reject conflicts for faculty, room, and student group (overlap check, back-to-back allowed).
5. **Seat limits** and prerequisites enforced server-side; guard against races (locking or constraint).
6. **Fees/Marks corrections** are recorded as new history rows, never silent overwrites.
7. **Audit log** (action, user, timestamp, record, change details) for: admissions, enrollments, transfers,
   timetable changes, attendance corrections, marks changes, result publication, payments, role changes.
8. Results are visible to students only after explicit publication.

## Testing Rules
- Every service has unit tests (Mockito). Every controller/endpoint has an integration test covering:
  success, validation failure, 401, 403 (wrong role), and record-level access denial.
- Every invariant above has at least one test that tries to break it.
- No feature is "done" until `mvn -q verify` passes. If a check can't run, say so; never claim a pass.

## Frontend Rules
- TypeScript strict, no `any`. API client generated from or typed against the OpenAPI spec.
- Role-based routing and menus (UI hiding is UX only; backend is the real enforcement).
- Responsive Tailwind. Handle loading, empty, and error states on every data view.

## Workflow
- Build order: 1 Auth/roles/academic → 2 Admission → 3 Lectures/attendance → 4 Transfer →
  5 Timetable → 6 Exams → 7 Fees → 8 Dashboards/notifications/audit. One phase per branch (`feat/<phase>`).
- `/plan` → save the approved plan to `docs/plans/<phase>.md` → `/implement` → `/review` → commit.
- Conventional commits. Never commit to `main`. Never commit or push without my confirmation.
- Scope discipline: finish the current phase; note out-of-scope ideas, don't build them.
