# College ERP

Centralised college management platform — one backend, one database, six roles.

Phase 1 (this branch) delivers **authentication, RBAC and the academic structure**:
users and roles, academic years, departments, programs, courses, semesters, batches,
sections, subjects, faculty-subject assignments and subject prerequisites.

## Stack

| Layer    | Choice                                                                                               |
| -------- | ---------------------------------------------------------------------------------------------------- |
| Backend  | Java 21, Spring Boot 3.3, Spring Security (JWT), Bean Validation, Spring Data JPA, Flyway, springdoc |
| Database | PostgreSQL 16                                                                                        |
| Frontend | React 18, TypeScript (strict), Vite, Tailwind CSS, React Router                                      |
| Tests    | JUnit 5, Mockito, Spring Boot integration tests on PostgreSQL via Testcontainers                     |
| DevOps   | Docker / docker-compose, GitHub Actions                                                              |

## Layout

```
backend/    Spring Boot app, package-by-module (com.college.erp.<module>)
frontend/   React + TypeScript app
docs/       plans (docs/plans), phase briefs (docs/prompts), session notes
docker/     initdb scripts for the local database
```

Backend modules: `auth` (as `security`), `academic`, plus `common` and `config`.
Later phases add admission, attendance, transfer, timetable, exam, fee, dashboard,
notification and audit.

## Quick start (Docker)

```bash
cp .env.example .env          # then edit the values — JWT_SECRET must be >= 32 chars
docker compose up -d --build  # PostgreSQL + backend
# API:      http://localhost:8080
# Swagger:  http://localhost:8080/swagger-ui/index.html
```

The first `SUPER_ADMIN` is created from `SUPER_ADMIN_*` on startup; no password is stored
in the repository.

```bash
cd frontend
npm install
cp .env.example .env          # VITE_API_BASE_URL=http://localhost:8080
npm run dev                   # http://localhost:5173
```

## Local development without Docker

Requires JDK 21, Maven 3.9+, PostgreSQL 16 and Node 20+.

```bash
# database (or point DB_URL at an existing PostgreSQL instance)
createdb college_erp

cd backend
export $(grep -v '^#' ../.env | xargs)   # PowerShell: see docs for setting env vars
mvn spring-boot:run

cd ../frontend
npm install
npm run dev
```

Schema is managed exclusively by Flyway (`backend/src/main/resources/db/migration`,
forward-only). `spring.jpa.hibernate.ddl-auto=validate` — Hibernate never creates schema.

## Environment variables

| Variable                                                            | Required  | Meaning                                                       |
| ------------------------------------------------------------------- | --------- | ------------------------------------------------------------- |
| `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`                              | yes       | PostgreSQL connection                                         |
| `JWT_SECRET`                                                        | yes       | HS256 signing key, at least 32 bytes; startup fails otherwise |
| `JWT_TTL_MINUTES`                                                   | no (30)   | Access token lifetime                                         |
| `SUPER_ADMIN_USERNAME`, `SUPER_ADMIN_EMAIL`, `SUPER_ADMIN_PASSWORD` | first run | Bootstrapped administrator                                    |
| `CORS_ALLOWED_ORIGINS`                                              | no        | Comma-separated browser origins                               |
| `SERVER_PORT`                                                       | no (8080) | HTTP port                                                     |
| `VITE_API_BASE_URL`                                                 | frontend  | Backend base URL                                              |

## API

All endpoints live under `/api/v1` and share one envelope:

```json
{
  "success": true,
  "data": {},
  "error": null,
  "timestamp": "2026-11-04T10:15:30Z"
}
```

Lists accept `page`, `size` (max 100), `sort` (`field:asc;field:desc`), `search` and
resource-specific filters. Errors carry a stable `error.code` plus field-level `error.details`.

| Resource            | Path                                                                                                                                                             |
| ------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Auth                | `POST /auth/login`, `GET /auth/me`                                                                                                                               |
| Users (SUPER_ADMIN) | `/users`, `/users/{id}`, `/users/{id}/status`, `/users/{id}/password`                                                                                            |
| Academic            | `/academic-years`, `/departments`, `/programs`, `/courses`, `/semesters`, `/batches`, `/sections`, `/subjects`, `/faculty-assignments`, `/subject-prerequisites` |

Reads require authentication; academic mutations require `SUPER_ADMIN`. Deleting a record that
still has dependents returns `409` and tells the caller to deactivate it instead.

## Tests

```bash
cd backend; mvn -q verify            # unit tests + integration tests (Testcontainers)
cd frontend; npx tsc --noEmit; npm run lint; npm run build
```

Integration tests are annotated `@Testcontainers(disabledWithoutDocker = true)`: they run
wherever Docker is available (CI does this on every push) and are skipped on machines without it.

## Conventions

- Conventional commits, one branch per phase (`feat/<phase>`), no commits to `main`.
- No secrets in code, logs or committed files.
- Controllers thin, business rules in services, entities never serialised.
