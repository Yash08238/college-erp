# Phase 1: Auth, RBAC, Academic Structure

Rules for this phase (apply to every phase file):
- Read AGENTS.md first. Its rules and invariants are binding.
- Work on the branch named below (create from main if missing). Never commit to main.
- Step 1: write the architect plan to docs/plans/<phase>.md (files, schema, endpoints, acceptance criteria, risks) before any code.
- Step 2: build Part A (backend) fully, run `cd backend; mvn -q verify`, fix until green.
- Step 3: build Part B (frontend) for this phase, run `cd frontend; npx tsc --noEmit; npm run lint; npm run build`, fix until green.
- Step 4: self-audit the diff against the AGENTS.md invariants and OWASP basics; list any gaps honestly.
- Step 5: propose a conventional commit message and WAIT for my confirmation. Never commit or push on your own.
- Out of scope: anything from later phases. Note ideas, do not build them.

Branch: feat/auth-academic

## Part A — Backend
- Scaffold backend/ (Spring Boot 3, Java 21, Maven, JPA, Flyway, Spring Security, springdoc), application.yml via env vars, Dockerfile, root docker-compose.yml with PostgreSQL, .env.example.
- Flyway V1: users, roles, academic_years, departments, programs, courses, subjects, semesters, batches, sections, faculty_subject_assignments, subject_prerequisites; seat limits on batches/sections. Full PK/FK/NOT NULL/CHECK/UNIQUE + indexes.
- Auth: login, JWT with short expiry, BCrypt, activate/deactivate accounts (deactivated cannot log in), @PreAuthorize for the 6 roles, seeded SUPER_ADMIN from env vars.
- Super Admin CRUD for all academic entities with pagination, filtering, search, validation. Deleting something that has dependent history must be rejected (deactivate instead).
- Global @RestControllerAdvice, typed exceptions, one response envelope, Swagger docs.
- Tests: unit + integration per endpoint (success, 400, 401, 403), role enforcement, deactivated login rejected.
## Part B — Frontend
- Scaffold frontend/ (Vite, React, TypeScript strict, Tailwind, router, typed API client with JWT handling).
- Login page, role-based layout/menu, Super Admin screens for users and every academic entity (table with pagination/search/filter, create/edit forms, loading/empty/error states). Responsive.
