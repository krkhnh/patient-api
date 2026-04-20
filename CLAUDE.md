# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Repository Layout

```
be2-backend/   Spring Boot 4 REST API (Java 21, Gradle)
terraform/     GCP infrastructure (Cloud Run + Firestore + Artifact Registry)
```

## Backend Commands (run from `be2-backend/`)

```bash
./gradlew build          # compile + test
./gradlew bootRun        # run locally (requires env vars — see below)
./gradlew test           # run all integration tests
./gradlew test --tests "com.inspline.be2backend.AuthIntegrationTest"  # run single test class
```

### Required env vars for `bootRun`

```bash
# Option A — Firestore emulator (no GCP credentials needed)
gcloud beta emulators firestore start --host-port=127.0.0.1:8090   # terminal 1
FIRESTORE_EMULATOR_HOST=127.0.0.1:8090 JWT_SECRET=<32-char-key> ./gradlew bootRun

# Option B — Real Firestore
GOOGLE_APPLICATION_CREDENTIALS=/path/to/key.json JWT_SECRET=<32-char-key> GCP_PROJECT_ID=inspline-be2 FIRESTORE_DB=be2-api-db ./gradlew bootRun
```

`FIRESTORE_DB` defaults to `(default)` if unset; set it to `be2-api-db` to match the Terraform-provisioned named database.

Tests mock the `Firestore` bean and use a hardcoded JWT secret — no GCP credentials needed.

### Dependency locking

The project uses Gradle dependency locking. After adding or upgrading dependencies, regenerate the lockfile:

```bash
./gradlew dependencies --write-locks
```

## Architecture

**Request flow:** `HTTPS → Cloud Run (be2-api) → Firestore (Native Mode)`

**Security:**
- `JwtAuthFilter` (`filter/`) extends `OncePerRequestFilter`, extracts the `Bearer` token, calls `AuthService.validateAndExtractUsername()`, and sets `SecurityContextHolder`. Expired tokens → 401; invalid tokens → 403.
- `SecurityConfig` instantiates `JwtAuthFilter` directly via `new` and registers it with `addFilterBefore` — it is **not** a Spring bean. Do not add `@Component`; that would cause it to run twice.
- `SecurityConfig` sets `STATELESS` session policy; `/auth/login`, `/health`, `/slow`, `/actuator/health` are public; `/patients/**` requires authentication.
- Hardcoded credentials live in `AuthService` (`admin/password123`, `doctor/secret456`).

**Graceful shutdown (12F-IX):**
- `ActiveRequestCounter` (`filter/`) is a plain servlet `Filter` that wraps every request with an `AtomicInteger` increment/decrement, providing a live in-flight count.
- `ShutdownLogger` (`lifecycle/`) implements `ApplicationListener<ContextClosedEvent>`: on context close it calls `HealthService.markShuttingDown()` (causing `/health` → 503) and logs the active count from `ActiveRequestCounter`. Its `@PreDestroy` method then closes the `Firestore` client after the drain window.
- `server.shutdown: graceful` + 15s drain in `application.yaml` ensures in-flight requests complete before JVM exits.

**Health API** (`/health`, public):
- Response body: `{status, db, uptime}` — `status` is `healthy | unhealthy | shutting_down`; `db` is `connected | disconnected | draining`; HTTP 200 or 503.
- `GET /slow?delay=N` (public) — sleeps N seconds (capped at 30) for graceful shutdown demos.

**Patient API** (`/patients/**`, requires JWT):
- `GET /patients` — list all
- `GET /patients/{id}` — get by ID (404 if missing)
- `POST /patients` — create; ID is server-generated UUID; body: `{name, age, diagnosis}`

**Firestore:**
- `FirestoreConfig` builds the `Firestore` client from `gcp.project-id` and `gcp.firestore-db` config properties; automatically uses the emulator when `FIRESTORE_EMULATOR_HOST` is set.
- The named database `be2-api-db` (not `(default)`) is used so `terraform destroy` can cleanly delete it.

## Infrastructure (run from `terraform/`)

```bash
terraform init                                           # once
terraform apply -var="jwt_secret=YOUR_32_CHAR_SECRET"   # provision everything
terraform destroy                                        # tear down everything
```

`terraform.tfvars` holds `project_id`, `region`, `billing_account_id`. Copy `terraform.tfvars.example` to set up.

`build.tf` triggers a Cloud Build job (`gcloud builds submit`) on every `terraform apply` — no local Docker push needed. The image URI is assembled as `{region}-docker.pkg.dev/{project}/{repo}/{app_name}:latest`.

## Key Technical Decisions

- **Logging profiles**: `logback-spring.xml` switches on the `cloud` Spring profile — structured JSON (via `spring-cloud-gcp-starter-logging`) for Cloud Run, human-readable console locally. Cloud Run sets `SPRING_PROFILES_ACTIVE=cloud` via the env var in `cloud_run.tf`.
- **Noble base image** (not Alpine): Firestore SDK uses gRPC + netty-tcnative which requires glibc; Alpine (musl) causes JVM SIGSEGV.
- **Cloud Build** (not local Docker push): avoids local Docker auth complexity; 120 free build-minutes/day.
- **No VPC/VPC Connector**: Cloud Run ↔ Firestore communicate over Google's internal network via ADC; VPC Connector adds ~$7/month with no benefit.
- **Cloud Run timeout = 5s** (`cloud_run.tf`): Cloud Run's own request timeout is short; the 15s graceful drain happens inside the JVM before Cloud Run kills the container.
