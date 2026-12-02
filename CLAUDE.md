# HIT Telemetry — High-Intensity Training Performance Analytics Engine

## Project Overview
HIT Telemetry is an asynchronous, multi-tenant-ready analytics engine for High-Intensity Training (HIT — single working set to muscular failure). Users upload workout history CSV exports from mobile tracking apps via S3 Pre-signed URLs; an SQS worker idempotently ingests the sets, normalizes exercise names, computes estimated 1RM (e1RM) and Time Under Tension (TUT) metrics, detects training plateaus, and exposes progression telemetry to a lightweight dashboard.

## Repository Structure (Monorepo)
- `backend/` — Java 25 (LTS) + Spring Boot 4.2.0 modular monolith (Maven)
- `frontend/` — Angular 22 standalone SPA (Node 22+)
- `infra/` — Terraform AWS definitions (S3, SQS, DLQ, RDS PostgreSQL, IAM)
- `docker-compose.yml` — Local PostgreSQL 17 + LocalStack (S3 & SQS/DLQ)

## Strict Technical Standards & Stack Rules

### Backend (`backend/`)
- **Language & Framework:** Java 25 (LTS), Spring Boot 4.2.0, Jakarta EE 11, Jackson 3.
- **Idiomatic Java 25:** Use `record` for DTOs, value objects, and domain events; use `sealed interface` with exhaustive `switch` pattern matching for state machines (e.g., `ImportStatus`) and domain errors.
- **Null Safety:** Use JSpecify annotations (`@NullMarked` at package level, `@Nullable` where needed) — do NOT use `org.springframework.lang.Nullable`.
- **Architecture (Modular Monolith):** Organize by business capability under `dev.polewski.hittelemetry`:
  - `shared/` (security context, `CurrentUser`, `ProblemDetail` exception handler, domain primitives)
  - `ingestion/` (S3 pre-signed URLs, import job tracking, SQS listener, idempotent CSV parser)
  - `analytics/` (exercises, workout sessions, HIT sets, e1RM calculators, plateau detection, PR tracking)
  - Keep modules decoupled: `ingestion` communicates with `analytics` via clean domain interfaces or Spring ApplicationEvents—never leak JPA entities across modules.
- **Multi-Tenancy & Security:** Every user-owned table MUST include `user_id UUID NOT NULL`. Secure endpoints with Spring Security OAuth2 Resource Server (JWT) and include a `dev` security profile with a mock/local JWT or dev user header so local testing works friction-free.
- **Database & Migrations:** PostgreSQL with Flyway (`src/main/resources/db/migration/V1__init_schema.sql`, etc.). Never use `spring.jpa.hibernate.ddl-auto=create` or `update` (always `validate`).
- **Error Handling:** Return RFC 9457 `ProblemDetail` for all REST API errors.
- **Testing:**
  - Unit tests (`*Test.java`) for domain logic (e1RM formulas, plateau detection, CSV row hashing/normalization).
  - Integration tests (`*IT.java`) using **Testcontainers** (`PostgreSQLContainer` + `LocalStackContainer` for S3 & SQS/DLQ). Never mock S3 or SQS in integration tests.

### Frontend (`frontend/`)
- **Framework:** Angular 22 (Node 22+).
- **Modern Angular 22 Conventions (MANDATORY):**
  - Standalone components only—NEVER generate `NgModule`.
  - Zoneless change detection (`provideZonelessChangeDetection()`) and default `OnPush`.
  - Use Signals (`signal()`, `computed()`, `effect()`), signal inputs/outputs (`input()`, `output()`), `httpResource` / `rxResource` for reactive data fetching, and Signal Forms (`FormField`)—avoid legacy `@Input()`/`@Output()` decorators and heavy RxJS boilerplate where signals fit cleanly.
  - Use built-in control flow (`@if`, `@for`, `@switch`)—never `*ngIf` or `*ngFor`.
- **Scope:** Keep UI crisp, dark-mode-friendly, and focused on 3 core views:
  1. CSV Import & Job Status tracker (direct browser upload via S3 Pre-signed URL).
  2. Exercise Progression Dashboard (e1RM, working weight, TUT chart, PR badges, plateau alerts).
  3. Session Detail Drawer/Modal (quick inline edit for `tut_seconds` and post-workout `notes`).

### Infrastructure (`infra/`)
- **Terraform:** Target AWS (`eu-central-1` default variable). Prefix AWS resources with `hit-telemetry-`.
- **Resources:**
  - Private S3 bucket `hit-telemetry-imports` (`block_public_acls = true`, CORS configured for frontend uploads, Lifecycle rule expiring raw CSVs after 30 days).
  - SQS queue `hit-telemetry-import-queue` + Dead Letter Queue `hit-telemetry-import-dlq` with `maxReceiveCount = 3`, plus S3 bucket event notification (`s3:ObjectCreated:*` -> SQS).
  - RDS PostgreSQL instance (private subnet group, encrypted storage).
  - Least-privilege IAM policies separating API permissions (generate S3 `PutObject` pre-signed URL) from Worker permissions (`GetObject` on S3, `ReceiveMessage`/`DeleteMessage` on SQS).

## Workflow Rules for Claude Code
1. Build incrementally in vertical slices. After creating or modifying code, ALWAYS run verification commands (`./mvnw test`, `npm run build`, `terraform validate`) before declaring a step done.
2. Never hardcode AWS credentials; use local profiles/environment variables compatible with LocalStack locally and IAM roles on AWS.
3. Keep code concise, production-grade, and free of placeholder `TODO` comments.