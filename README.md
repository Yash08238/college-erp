# College ERP

A centralized college management platform that unifies admissions, academic
structure, timetabling, per-lecture attendance, course transfer, examinations,
fees, dashboards, and audit logging behind role-based access control.

The requirement specification is [plan.md](./plan.md).

> **Phase numbering.** "Phase N" throughout this repository refers to the phased
> implementation plan agreed during planning. It is not defined in `plan.md`,
> which is a requirement specification with no phases and no file list. The
> implementation plan is not yet committed.

---

## Current status

**Scaffold only.** This repository is at the start of Phase 0 of the implementation
plan. No application code exists yet.

| Component | Status |
| --- | --- |
| Repository scaffold | Done |
| Toolchain (JDK 21, Maven, PostgreSQL 17) | **Not yet installed on this machine** |
| `backend/` (Spring Boot) | Not started — Phase 1 |
| `frontend/` (React + TypeScript) | Not started — Phase 11 |

Because no build tooling is present yet, `.github/workflows/ci.yml` detects the
project layout and skips the build jobs until `backend/` and `frontend/` exist.

---

## Planned stack

| Layer | Choice |
| --- | --- |
| Runtime | Java 21 (Temurin LTS) |
| Build | Maven |
| Framework | Spring Boot 3.3.x (Web, Data JPA, Validation, Security) |
| Migrations | Flyway |
| Database | PostgreSQL 17 |
| Auth | Spring Security + JWT (HS256) |
| API docs | springdoc-openapi |
| Tests | JUnit 5, Mockito, `@SpringBootTest`, MockMvc |
| Frontend | React + TypeScript (strict) + Vite + Tailwind CSS |

---

## Prerequisites

Required to build and run the backend. Not yet installed on this machine.

```powershell
winget install --id EclipseAdoptium.Temurin.21.JDK -e
winget install --id Apache.Maven -e
winget install --id PostgreSQL.PostgreSQL.17 -e
```

Open a **new shell** afterwards so PATH refreshes, then verify:

```powershell
java -version   # expect: openjdk version "21.x"
mvn -v          # expect: Apache Maven 3.9.x, Java 21
psql --version  # expect: psql (PostgreSQL) 17.x
$env:JAVA_HOME  # must be set
```

Node.js and npm are required for the frontend and are already available.

---

## Repository layout

```
.
|-- plan.md                     # source-of-truth requirement specification
|-- docker-compose.yml          # PostgreSQL 17 for local development and CI
|-- docker/initdb/              # creates college_erp_test on first container start
|-- .env.example                # environment variable contract (copy to .env)
|-- .github/workflows/ci.yml    # layout-aware CI
`-- docs/
    `-- agent-sessions/         # dated engineering decision log
```

`backend/` and `frontend/` are created in Phases 1 and 11 respectively.

---

## Environment variables

Copy `.env.example` to `.env` and fill in real values. `.env` is git-ignored, so
**never commit real secrets**. The backend fails fast at startup when a required
value is absent — there are no secret defaults in the repository.

| Variable | Purpose |
| --- | --- |
| `POSTGRES_*` | Credentials consumed by `docker-compose.yml` |
| `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` | Backend datasource |
| `JWT_SECRET` | HS256 signing key, at least 256 bits |
| `JWT_ACCESS_TOKEN_TTL`, `JWT_REFRESH_TOKEN_TTL` | ISO-8601 token lifetimes |
| `VITE_API_BASE_URL` | Frontend API base URL |

Generate a signing key with PowerShell:

```powershell
$b = New-Object byte[] 48
[Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($b)
[Convert]::ToBase64String($b)
```

---

## Local development

### Database

```powershell
docker compose up -d postgres
```

The compose service provisions both `college_erp` and `college_erp_test` through
the initialisation script in `docker/initdb/`.

Without Docker, create the databases directly:

```powershell
psql -U postgres -c "CREATE DATABASE college_erp;"
psql -U postgres -c "CREATE DATABASE college_erp_test;"
```

`college_erp_test` is the target for integration tests. Docker is not installed on
this machine, so integration tests run against a local `college_erp_test` database
for now. Providing a database for the CI backend job is tracked as open item O7 in
`docs/agent-sessions/`.

### Backend — Phase 1, not yet available

```powershell
cd backend
mvn spring-boot:run -Dspring-boot.run.profiles=local
```

API documentation will be served at `/swagger-ui`.

### Frontend — Phase 11, not yet available

```powershell
cd frontend
npm install
npm run dev
```

---

## Verification

Current (scaffold) — confirm only intended files are present:

```powershell
git status -s
```

Once `backend/` exists:

```powershell
cd backend
mvn -q clean verify
```

Once `frontend/` exists:

```powershell
cd frontend
npx tsc --noEmit
npm run lint
npm run build
```

---

## Security notes

- No credentials, tokens, or keys are committed. `docker-compose.yml` requires
  `POSTGRES_PASSWORD` to be supplied from the environment and refuses to start
  without it.
- `.gitignore` blocks `.env`, key material, and build output.
- Engineering decisions and the list of unresolved pre-build items are tracked in
  `docs/agent-sessions/`.
