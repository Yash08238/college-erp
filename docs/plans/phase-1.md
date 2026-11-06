# Phase 1 — Auth, RBAC, Academic Structure

Branch: `feat/auth-academic` (created from `main` at `b3d0eb1`).
Status: implementation plan, written before code (phase-1 Step 1).

## 1. Scope

Part A: Spring Boot 3 / Java 21 backend — auth, JWT, RBAC, Super Admin CRUD for the whole
academic structure, Flyway schema, one response envelope, typed errors, OpenAPI docs.
Part B: Vite + React + TypeScript frontend — login, role-based shell, Super Admin user and
academic CRUD screens.

Explicitly out of scope (later phases): students, admission, attendance, transfer, timetable,
exams, fees, notifications, dashboards, audit-log persistence (invariant 7 is wired in phases
that mutate those records; Phase 1 records role changes only through user CRUD and will be
back-filled with the audit module in Phase 8).

## 2. Backend structure

```
backend/src/main/java/com/college/erp/
  CollegeErpApplication.java
  common/   api/{ApiResponse,ApiError,PageResponse}  exception/{...}  domain/BaseEntity
            query/{SortSanitizer}
  config/   {OpenApiConfig, AdminSeeder, CorsProperties}
  security/ {SecurityConfig, JwtService, JwtAuthenticationFilter} domain/{UserAccount,Role}
            repository/{UserAccountRepository,RoleRepository} service/{AuthService,UserService}
            dto/*  controller/{AuthController,UserController}
  academic/ domain/* repository/* service/* dto/* controller/*
```

Conventions (binding for every module):

- Controller: `@Valid` on input, delegate to service, return `ApiResponse<...>`; never an entity.
- Service: `@Transactional`, `readOnly = true` for reads; record-level checks live here.
- Repository: `JpaRepository` + `JpaSpecificationExecutor` for list/filter/search.
- Requests are `record`s with Bean Validation; responses are `record`s with a static `from(entity)`.
- Money as `BigDecimal` (none in Phase 1); all timestamps `Instant`, stored UTC.
- Errors: single `@RestControllerAdvice`; typed exceptions; no bare `catch (Exception)`.
- Pagination on every list, `page`/`size`/`sort` capped at 100.

## 3. Schema (Flyway V1)

Tables: `roles`, `users`, `academic_years`, `departments`, `programs`, `courses`, `semesters`,
`batches`, `sections`, `subjects`, `faculty_subject_assignments`, `subject_prerequisites`.
V2 seeds the six role codes. `ddl-auto=validate` — Hibernate never generates schema.

Key constraints:

| Table                       | Integrity rules                                                                        |
| --------------------------- | -------------------------------------------------------------------------------------- |
| users                       | UNIQUE(username), UNIQUE(email), FK role RESTRICT, CHECK status IN (ACTIVE, INACTIVE)  |
| academic_years              | UNIQUE(code), CHECK end_date > start_date, partial UNIQUE(is_current) WHERE is_current |
| departments                 | UNIQUE(code), UNIQUE(name)                                                             |
| programs                    | UNIQUE(department_id, code), CHECK degree_level, CHECK duration_years BETWEEN 1 AND 6  |
| courses                     | UNIQUE(program_id, code), CHECK semester_count BETWEEN 1 AND 16                        |
| semesters                   | UNIQUE(course_id, number), CHECK number > 0                                            |
| batches                     | UNIQUE(course_id, academic_year_id, name), seat_limit CHECK > 0                        |
| sections                    | UNIQUE(batch_id, name), seat_limit CHECK > 0                                           |
| subjects                    | UNIQUE(course_id, code), CHECK credits BETWEEN 1 AND 20, semester_number > 0           |
| faculty_subject_assignments | UNIQUE(faculty, subject, year, section); all four FKs NOT NULL                         |
| subject_prerequisites       | UNIQUE(subject_id, prerequisite_subject_id), CHECK the two differ                      |

Every FK column and every filter/search column is indexed. All FKs are `ON DELETE RESTRICT`;
services additionally return `409` with an actionable message ("deactivate instead") when a
dependent record exists, so the failure is not left to a raw constraint violation.

## 4. API surface (`/api/v1`)

| Method          | Path                             | Access        | Notes                                                        |
| --------------- | -------------------------------- | ------------- | ------------------------------------------------------------ |
| POST            | /auth/login                      | permitAll     | 401 on bad credentials, 401 `ACCOUNT_DISABLED` when inactive |
| GET             | /auth/me                         | authenticated | current principal                                            |
| GET/POST        | /users                           | SUPER_ADMIN   | list (page, size, search, role, status) / create             |
| GET/PUT/DELETE  | /users/{id}                      | SUPER_ADMIN   | delete rejected if it would orphan history                   |
| PATCH           | /users/{id}/status               | SUPER_ADMIN   | activate / deactivate                                        |
| PATCH           | /users/{id}/password             | SUPER_ADMIN   | admin password reset                                         |
| GET             | /{academic-resource}             | authenticated | page, size, sort, search, active, parent filter              |
| POST/PUT/DELETE | /{academic-resource}[/{id}]      | SUPER_ADMIN   | DELETE 409 when dependents exist                             |
| PATCH           | /{academic-resource}/{id}/status | SUPER_ADMIN   | activate / deactivate                                        |
| POST            | /subject-prerequisites           | SUPER_ADMIN   | create link                                                  |
| DELETE          | /subject-prerequisites/{id}      | SUPER_ADMIN   | remove link                                                  |

Resources: `academic-years`, `departments`, `programs`, `courses`, `semesters`, `batches`,
`sections`, `subjects`, `faculty-assignments`, `subject-prerequisites`.

Envelope for every response:

```json
{ "success": true, "data": {}, "error": null, "timestamp": "2026-11-04T00:00:00Z" }
{ "success": false, "data": null, "error": { "code": "CONFLICT", "message": "…", "details": {} }, "timestamp": "…" }
```

Deactivation is the default for anything with dependents; hard delete is allowed only for
records nothing references. Status codes: 200, 201, 204, 400 (validation), 401, 403, 404,
409, 500.

## 5. Security

- BCrypt (strength 10), JWT HS256, subject = username, claims `uid` + `role`, TTL default 30 min
  (`JWT_TTL_MINUTES`), secret from `JWT_SECRET` (>= 32 chars, validated at startup, never in repo).
- Stateless: no session, CSRF disabled for the JSON API, CORS limited to `CORS_ALLOWED_ORIGINS`.
- `@EnableMethodSecurity` + `@PreAuthorize` on every endpoint; deactivated users cannot authenticate
  (`UserDetails.isEnabled()` false → 401) and existing tokens are rejected because the filter
  re-loads the account on each request.
- Seeded SUPER_ADMIN from `SUPER_ADMIN_USERNAME`/`SUPER_ADMIN_EMAIL`/`SUPER_ADMIN_PASSWORD`
  at startup, idempotent; skipped with a warning when the env vars are absent.

## 6. Tests

Unit (Mockito, always run): `JwtServiceTest`, `AuthServiceTest`, `UserServiceTest`,
`DepartmentServiceTest`, `ProgramServiceTest`, `SubjectServiceTest`, `SortSanitizerTest`.
Integration (Spring Boot + PostgreSQL via Testcontainers): auth (success, bad password 401,
deactivated 401), authorization (401 without token, 403 for STUDENT on admin route), users CRUD,
departments CRUD, one nested-resource CRUD (`semesters`), validation 400, delete-with-dependents 409. Integration tests are annotated `@Testcontainers(disabledWithoutDocker = true)`; CI runs them.

## 7. Acceptance criteria

1. `cd backend; mvn -q verify` green (unit tests executed, integration tests compiled; executed
   automatically wherever Docker is present).
2. `cd frontend; npx tsc --noEmit`, `npm run lint`, `npm run build` all clean.
3. Every endpoint enforces 401/403 server-side; deactivated login rejected.
4. No secrets, no entity exposed from a controller, no unbounded list, no `TODO`.
5. Swagger UI reachable at `/swagger-ui/index.html` in dev.

## 8. Risks

| Risk                                                             | Mitigation                                                                                                                                    |
| ---------------------------------------------------------------- | --------------------------------------------------------------------------------------------------------------------------------------------- |
| No Docker on this machine → Testcontainers suite skipped locally | Keep unit coverage meaningful; CI (GitHub Actions with Postgres service) is the authority; report skip honestly                               |
| `ddl-auto=validate` vs hand-written SQL drift                    | Explicit `@Column`/`@JoinColumn` on every field; validate runs on first startup/CI                                                            |
| Self-referencing prerequisite cycles                             | Phase 1 stores links only; cycle detection is enforced where prerequisites are applied (Phase 2 admission eligibility)                        |
| Generic CRUD temptation                                          | Kept per-entity services with explicit validation; no reflective/`any`-style abstractions                                                     |
| JWT revocation                                                   | Short TTL + per-request account reload covers deactivation; token blacklist is out of scope                                                   |
| Login brute force                                                | No rate limiting on `POST /api/v1/auth/login` in Phase 1; IP/username bucket filter is a Phase 2 item (BCrypt already throttles each attempt) |
| Swagger/actuator exposure                                        | `/v3/api-docs`, `/swagger-ui/**` and `/actuator/health` are public for development; gate or remove them before any production deployment      |
