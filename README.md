# HIT Telemetry

[![CI](https://github.com/mateuszpolewski/hit-telemetry/actions/workflows/ci.yml/badge.svg)](https://github.com/mateuszpolewski/hit-telemetry/actions/workflows/ci.yml)
[![License: MIT](https://img.shields.io/badge/License-MIT-blue.svg)](LICENSE)
![Java 25](https://img.shields.io/badge/Java-25_LTS-orange)
![Spring Boot 4.2](https://img.shields.io/badge/Spring_Boot-4.2-6db33f)

Performance analytics for **High-Intensity Training (HIT)** — the training style built around a single
working set taken to momentary muscular failure. Upload the workout history exported from your tracking
app, and HIT Telemetry ingests it idempotently, normalizes exercise names, computes estimated one-rep max
(e1RM) and time under tension (TUT), and exposes progression data for a dashboard.

> **Status:** ingestion, progression analytics, the three core screens (import, progress dashboard,
> session editor), a year in review and data-cleanup tools are complete and tested end to end — see
> [Roadmap](#roadmap).

![A walk through HIT Telemetry: an exercise's e1RM chart, a session opened in the drawer, a copy-paste suggestion reviewed in the exclude dialog, the year in review for 2026 and 2025, the import history and the theme switch](docs/media/walkthrough.gif)

## What it does

- **Import** — drop a CSV from Strong, Hevy, FitNotes or the [canonical format](#csv-format). The file
  goes straight to S3, a worker processes it in the background, and the job list shows which app the file
  came from, the span of workouts it holds and how many sets were new or already known.
- **Progress** — per exercise: e1RM, working weight and time under tension over time on charts that share
  one crosshair, personal records marked, and a trend badge: *progressing*, *plateau* (no record in three
  sessions), or *inactive* (not trained for six weeks before your latest workout, i.e. dropped or swapped).
  A record history lists each personal record with the e1RM it added and how many sessions it took, and
  every value is also available as a table.
- **Session drawer** — open any workout from a chart, the record history or the table to see every set of that day, with the
  exercise you came from highlighted. Add time under tension per set and post-workout notes, or mark a set
  as *not performed*.
- **Clean up copied workouts** — tracking apps make it easy to copy last week's workout forward and never
  fix it. HIT Telemetry flags runs of ten or more sessions whose sets are identical down to the drop set,
  and offers to exclude them in one step, or to dismiss the hint when the workouts were real. Any date
  range can also be excluded by hand. Excluded sessions stay visible but stop counting toward records,
  plateaus and the year in review.
- **Year in review** — workouts and weeks trained, longest streak, typical rest, a weekly rhythm chart with
  automatically detected frequency phases (e.g. twice a week, later once a week), the biggest e1RM gains,
  records per phase, and the plateaus still open at year end.

The interface is dark by default with a light theme, works on phones, and uses view transitions and
small motion cues that switch off when the system asks for reduced motion.

## Screenshots

All screenshots show the author's real training history, imported from a FitNotes export.

<table>
  <tr>
    <td width="50%"><img src="docs/media/progress.png" alt="Progress dashboard for Back Row Machine: best and latest e1RM, sessions, e1RM and working weight charts with personal records"><br><sub><b>Progress</b> — e1RM and working weight over 79 sessions, records marked</sub></td>
    <td width="50%"><img src="docs/media/copy-suggestion.png" alt="Rack Pull with a possible copy-paste notice for 14 identical sessions and a plateau alert"><br><sub><b>Copy-paste suggestion</b> — 14 sessions repeating one workout exactly</sub></td>
  </tr>
  <tr>
    <td><img src="docs/media/exclude-dialog.png" alt="Exclude a date range dialog prefilled with the 14 suspected sessions"><br><sub><b>Exclude dialog</b> — prefilled from the suggestion, with a preview</sub></td>
    <td><img src="docs/media/session-drawer.png" alt="Session drawer listing every set of one workout, the opened exercise highlighted"><br><sub><b>Session drawer</b> — every set of the day, TUT and the performed flag per set</sub></td>
  </tr>
  <tr>
    <td><img src="docs/media/year-review.png" alt="Year in review 2025: stat tiles, weekly training rhythm with frequency phases, rest between workouts, biggest e1RM gains, records by phase and plateaus"><br><sub><b>Year in review</b> — rhythm, phases, rests, gains and plateaus</sub></td>
    <td><img src="docs/media/imports.png" alt="Import page with a drop zone and two completed FitNotes imports"><br><sub><b>Imports</b> — source app, workout span and row counts per file</sub></td>
  </tr>
</table>

<p align="center">
  <img src="docs/media/mobile-progress.png" width="260" alt="Progress on a phone with the exercise picker">
  &nbsp;
  <img src="docs/media/mobile-review.png" width="260" alt="Year in review on a phone">
  &nbsp;
  <img src="docs/media/mobile-session-drawer.png" width="260" alt="Session drawer on a phone with an excluded Leg Press set">
</p>

## How an import works

```mermaid
sequenceDiagram
    autonumber
    participant B as Browser
    participant API as Spring Boot API
    participant S3 as S3 (private bucket)
    participant Q as SQS queue
    participant W as Import worker
    participant DB as PostgreSQL

    B->>API: POST /api/imports {filename}
    API->>DB: insert import job (PENDING)
    API-->>B: pre-signed PUT URL (10 min)
    B->>S3: PUT CSV directly (never touches the API)
    S3->>Q: s3:ObjectCreated event
    Q->>W: deliver message
    W->>S3: download CSV
    W->>DB: upsert exercises & sessions,<br/>insert sets ON CONFLICT DO NOTHING,<br/>mark job COMPLETED — one transaction
    B->>API: GET /api/imports/{id}
    API-->>B: COMPLETED · 9 inserted · 0 duplicates
```

Failed messages are retried by SQS; after 3 attempts they move to a dead-letter queue.

## Design highlights

- **Idempotent by construction.** Every set gets a SHA-256 *row hash* over its performance-defining
  fields (date, exercise, set position, weight, reps, TUT). A unique `(user_id, row_hash)` constraint
  means re-uploading the same history — or SQS delivering an event twice — never duplicates data; the
  job simply reports the rows as duplicates.
- **Tenant isolation in the schema, not just the code.** Every user-owned table carries `user_id`, and
  child rows reference parents through composite `(id, user_id)` foreign keys, so the database itself
  rejects a set pointing at another user's session.
- **Failures are classified.** A malformed CSV fails the job immediately with a line-numbered error
  (`Line 3: unrecognised date '14/03/2026'`) because retrying cannot help. Transient S3/database errors
  are rethrown for SQS to retry, and the job is marked `FAILED` on the final attempt before the message
  is dead-lettered, so a failing import ends in a visible state instead of hanging in `PROCESSING`.
- **Uploads bypass the API.** Browsers upload straight to a private bucket using short-lived pre-signed
  URLs; the API's IAM role can only `PutObject` under `imports/`, the worker's only `GetObject`.
- **Provider-agnostic sign-in.** The Angular app uses the OpenID Connect authorization code flow with
  PKCE and reads its provider from a runtime `config.json`, so the same build signs in against Keycloak
  locally and Amazon Cognito on AWS. The backend validates the JWT and uses its `sub` claim as the
  tenant id. Tokens go only to the app's own API, never to the pre-signed S3 uploads.
- **Suggest, never decide.** A genuine HIT plateau looks exactly like a copied workout: the same weight
  for the same reps, session after session. So copy-paste detection only raises a hint, and only for runs
  far longer than this kind of training produces naturally; excluding is always the athlete's call.
- **Modular monolith.** `ingestion` and `analytics` are separate modules that communicate through a
  small public interface (`WorkoutSetImporter`) — no JPA entities cross the boundary.
- **Modern Java.** Records for DTOs and value objects, a `sealed` `ImportStatus` state machine with
  exhaustive pattern-matching `switch`, JSpecify null-safety annotations, RFC 9457 `ProblemDetail` errors.

## Tech stack

| Area | Technology |
|---|---|
| Backend | Java 25, Spring Boot 4.2, Spring Security (OAuth2 JWT resource server), Spring Data JPA, Flyway |
| Messaging & storage | Spring Cloud AWS 4.2 (S3, SQS), PostgreSQL 17 |
| CSV | OpenCSV |
| Testing | JUnit 5, AssertJ, Mockito, Testcontainers (PostgreSQL + LocalStack), Awaitility |
| Local AWS | LocalStack 4.14 and Keycloak 26 via Docker Compose |
| Infrastructure | Terraform (AWS provider 6): S3, SQS + DLQ, RDS PostgreSQL, IAM, Cognito |
| Frontend | Angular 22 — standalone, zoneless, signals, `httpResource`, Signal Forms; oidc-client-ts; Vitest |

## Repository layout

```
backend/      Spring Boot application (modules: shared, ingestion, analytics)
frontend/     Angular single-page app
infra/        Terraform for AWS (eu-central-1 by default)
keycloak/     Local sign-in realm (web client, test user) and login theme, loaded on start
localstack/   Init script that provisions S3, SQS, DLQ and event wiring locally
samples/      Example CSV for trying an import
```

## Getting started

**Prerequisites:** Java 25, Node 22+ and Docker. Maven is provided by the wrapper (`./mvnw`).

```bash
# 1. Start PostgreSQL 17, LocalStack (S3 + SQS are provisioned automatically) and Keycloak
docker compose up -d --wait

# 2. Run the backend with the local profile (Flyway migrates the database on startup)
cd backend
./mvnw spring-boot:run -Dspring-boot.run.profiles=local

# 3. In another terminal, run the frontend (proxies /api to the backend on :8080)
cd frontend
npm ci
npm start      # http://localhost:4200
```

Open http://localhost:4200/imports and sign in as **athlete / athlete**, the local test user from
`keycloak/hit-telemetry-realm.json` (Keycloak's admin console is at http://localhost:8180, admin / admin).
Then drop `samples/hit-history-sample.csv` onto the import screen. The
browser uploads the file straight to S3 (LocalStack) and the job list refreshes itself until the worker
finishes. The **Progress** screen then shows each exercise's e1RM, working weight and time under tension
over time, with personal records marked and plateaus called out. Select any point, bar or table row to
open that session and edit its time under tension or post-workout notes.

### Without signing in

For quick API work, add the `dev` profile. The backend then also accepts requests without a token,
treating them as the local test user, or as the user in an `X-Dev-User-Id: <uuid>` header. To skip the
login in the browser as well, set `"auth": null` in `frontend/public/config.json`. Never enable `dev` in
a deployed environment: anyone could then choose which user they are.

```bash
./mvnw spring-boot:run -Dspring-boot.run.profiles=local,dev
```

### Try an import

With the backend running under `local,dev`:

```bash
# Create an import job — the response contains a pre-signed uploadUrl and the job id
curl -s -X POST localhost:8080/api/imports \
  -H 'Content-Type: application/json' -d '{"filename":"hit-history-sample.csv"}'

# Upload the sample file to the uploadUrl from the response (the Content-Type is part of the signature)
curl -X PUT -H 'Content-Type: text/csv' --data-binary @samples/hit-history-sample.csv '<uploadUrl>'

# Check the job — it completes within a couple of seconds
curl -s localhost:8080/api/imports/<job-id>
```

### API

| Method | Path | Description |
|---|---|---|
| `POST` | `/api/imports` | Create an import job; returns a pre-signed S3 upload URL |
| `GET` | `/api/imports` | List your 50 most recent import jobs |
| `GET` | `/api/imports/{id}` | Job status with row counts or error message |
| `GET` | `/api/exercises` | Exercises with session count, latest and best e1RM and trend, most recently trained first |
| `GET` | `/api/exercises/{id}/progression` | Top set per session (weight, reps, TUT, e1RM) with personal-record flags and trend |
| `GET` | `/api/sessions/{id}` | One workout session with all its sets |
| `PATCH` | `/api/sessions/{id}` | Replace post-workout notes (`{"notes": "..."}`; blank clears) |
| `PATCH` | `/api/sets/{id}` | Replace a set's time under tension (`{"tutSeconds": 90}`; `null` clears, max 3600) |
| `PUT` | `/api/sets/{id}/performed` | Mark one set as performed or not (`{"performed": false}`) |
| `PUT` | `/api/exercises/{id}/performed` | Mark every set of an exercise in a date range (`{"from", "to", "performed"}`) |
| `GET` | `/api/copy-suggestions` | Runs of identical sessions that look copied forward |
| `POST` | `/api/copy-suggestions/dismissals` | Stop suggesting a run the athlete confirmed as real |
| `GET` | `/api/copy-suggestions/dismissals` | Runs confirmed as real, most recent first |
| `DELETE` | `/api/copy-suggestions/dismissals/{exerciseId}/{originalDate}` | Undo a confirmation so the run is suggested again |
| `GET` | `/api/year-reviews` | Years with workouts, most recent first |
| `GET` | `/api/year-reviews/{year}` | Year in review: weekly rhythm, frequency phases, rests, e1RM gains, records and plateaus |

All errors are returned as RFC 9457 `application/problem+json`.

**Records and plateaus.** Each session is represented by its top set (highest e1RM). A session is a
personal record when its e1RM beats every earlier session; the first session is the baseline. Because HIT
aims to progress almost every workout, three consecutive sessions without a new record mark the exercise
as a **plateau**. An exercise not trained in the six weeks before the athlete's latest workout is
**inactive** instead: measuring from the latest workout, not from today, keeps a holiday from marking every
exercise as dropped. Sets marked as not performed are left out of all of this. Import jobs whose file
never arrives are failed automatically once the upload link expires.

**Copy-paste suggestions.** A session is compared with the one before it on every set, drop sets
included. Ten or more identical sessions in a row form a suggestion; the first session of the run is taken
as the real one. The threshold is a server property (`HIT_COPY_SUGGESTIONS_MIN_RUN`).

**Year in review.** HIT is low-frequency (one or two workouts a week), so regularity is measured per week,
not per day: weeks trained, the longest run of weeks with a workout, and the rest before each workout.
Frequency phases (for example twice a week, later once a week) come from a 4-week window over the weekly
counts, and each phase reports its typical rest and how often a workout set a record. Rests of two weeks
or more count as breaks. Records and plateaus are judged as they stood at the end of the year.

**Edits survive re-imports.** Editing TUT or notes, or marking a set as not performed, never changes its
row hash, so importing the same CSV again still counts those rows as duplicates and leaves your edits in
place.

## CSV format

Columns are matched by name, ignoring case and punctuation, so exports from **Strong**, **Hevy**,
**FitNotes** and the canonical format below all work. Extra columns are ignored. The source app is
recognized from the columns only that app exports (a file name says nothing reliable); a file that matches
none, or more than one, is shown simply as CSV.

| Column | Required | Accepted names | Notes |
|---|---|---|---|
| Date | ✔ | `date`, `start_time`, `workout_date` | ISO dates/timestamps, `14 Mar 2026, 18:30`, `14.03.2026` |
| Exercise | ✔ | `exercise`, `exercise_name`, `exercise_title` | Normalized: `Leg Press (Machine)` ≡ `leg press machine` |
| Weight | ✔ | `weight_kg`, `weight` or `weight_lbs` | Pounds are converted to kg; blank means bodyweight |
| Weight unit | | `weight_unit`, `unit` | Per-row `kg`/`kgs` or `lb`/`lbs` for the `weight` column (FitNotes) |
| Reps | ✔ | `reps`, `repetitions` | Rows without reps (e.g. cardio) are skipped |
| TUT | | `tut_seconds`, `seconds`, `duration_seconds` | Time under tension in seconds |
| Failure | | `reached_failure`, `failure` | Defaults to `true` — this is HIT |
| Notes | | `notes`, `exercise_notes` | Free text |

```csv
date,exercise,weight_kg,reps,tut_seconds,reached_failure,notes
2026-03-17,Leg Press (Machine),140,8,97,true,4/4 cadence
```

## Testing

```bash
cd backend
./mvnw test     # unit tests: parsing, hashing, normalization, e1RM, state machine, retry logic
./mvnw verify   # + integration tests against real PostgreSQL and LocalStack containers (needs Docker)

cd ../frontend
npm test -- --watch=false   # component, API-client and auth tests (Vitest)
```

Integration tests never mock AWS: they run the full flow — REST call, pre-signed upload to S3, S3 event,
SQS delivery, worker, database — against Testcontainers.

## Deploying to AWS

The `infra/` directory defines the production architecture: a private S3 bucket (CORS, encryption,
30-day expiry of raw uploads), SQS with a dead-letter queue, encrypted RDS PostgreSQL in private
subnets with a Secrets Manager–managed password, separate least-privilege IAM roles for the API
and the worker, and a Cognito user pool for sign-in (Lite tier, admin-created accounts only, so a
personal deployment stays in Cognito's free tier).

```bash
cd infra
cp terraform.tfvars.example terraform.tfvars   # set your VPC, private subnets and frontend origin
terraform init
terraform plan
```

> `terraform apply` creates billable resources (notably RDS). Review the plan first.

After applying, point the backend's `JWT_ISSUER_URI` at the `jwt_issuer_uri` output, put the
`frontend_auth_config` output into the deployed frontend's `config.json`, and create your account with
`aws cognito-idp admin-create-user`.

## Roadmap

- [x] Local infrastructure (Docker Compose + LocalStack) and Terraform for AWS
- [x] Idempotent CSV ingestion: pre-signed uploads, SQS worker, job tracking, e1RM
- [x] Progression API: e1RM / working weight / TUT history, personal records, plateau detection
- [x] Angular import screen: direct-to-S3 upload with progress, self-refreshing job tracker
- [x] Angular progress dashboard: e1RM / weight / TUT charts, PR markers, plateau alerts, table view
- [x] Session detail drawer: edit TUT and post-workout notes
- [x] Sign-in: OpenID Connect with PKCE, Keycloak locally and Cognito on AWS
- [x] Year in review: weekly training rhythm, frequency phases, e1RM gains, records and plateaus
- [x] Not-performed sets, date-range exclusion and copy-paste suggestions
- [x] Import source and workout span detection; phone layouts; motion and light/dark themes

## How it was built

Built by me with [Claude Code](https://claude.com/claude-code) as a pair programmer: I set the product
direction, the domain rules (what counts as a record, a plateau or a copied workout) and the
architecture standards in `CLAUDE.md`, tested every screen against my own training history and reviewed
each change through a pull request with CI.

## License

[MIT](LICENSE)
