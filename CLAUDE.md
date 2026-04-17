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
./gradlew test           # run all 16 integration tests
./gradlew test --tests "com.inspline.be2backend.AuthIntegrationTest"  # run single test class
```

### Required env vars for `bootRun`

```bash
# Option A — Firestore emulator (no GCP credentials needed)
gcloud beta emulators firestore start --host-port=127.0.0.1:8090   # terminal 1
FIRESTORE_EMULATOR_HOST=127.0.0.1:8090 JWT_SECRET=<32-char-key> ./gradlew bootRun

# Option B — Real Firestore
GOOGLE_APPLICATION_CREDENTIALS=/path/to/key.json JWT_SECRET=<32-char-key> GCP_PROJECT_ID=inspline-be2 ./gradlew bootRun
```

Tests use a hardcoded JWT secret and mock the `Firestore` bean — no GCP credentials needed.

## Architecture

**Request flow:** `HTTPS → Cloud Run (be2-api) → Firestore (Native Mode)`

**Security:**
- `JwtAuthFilter` (`filter/`) intercepts every request, extracts the `Bearer` token, calls `AuthService.validateAndExtractUsername()`, and sets `SecurityContextHolder`. Expired tokens → 401; invalid tokens → 403.
- `SecurityConfig` sets `STATELESS` session policy; `/auth/login`, `/health`, `/slow`, `/actuator/health` are public; `/patients/**` requires authentication.
- Hardcoded credentials live in `AuthService` (`admin/password123`, `doctor/secret456`).

**Graceful shutdown (12F-IX):**
- `HealthService` tracks a `shutting_down` flag; `ShutdownLogger` sets it via `@PreDestroy`.
- `server.shutdown: graceful` + 15s drain in `application.yaml` ensures in-flight requests complete before JVM exits.
- `HealthController` returns 503 once shutdown begins (Cloud Run stops routing new traffic to the instance).

**Firestore:**
- `FirestoreConfig` builds the `Firestore` client from `gcp.project-id` and `gcp.firestore-db` config properties; automatically uses the emulator when `FIRESTORE_EMULATOR_HOST` is set.
- The named database `be2-api-db` (not `(default)`) is used so `terraform destroy` can cleanly delete it.

## Infrastructure (run from `terraform/`)

```bash
terraform init                                           # once
terraform apply -var="jwt_secret=YOUR_32_CHAR_SECRET"   # provision everything
terraform destroy -var="jwt_secret=YOUR_32_CHAR_SECRET" # tear down everything
```

`terraform.tfvars` holds `project_id`, `region`, `billing_account_id`. Copy `terraform.tfvars.example` to set up.

`build.tf` triggers a Cloud Build job (`gcloud builds submit`) on every `terraform apply` — no local Docker push needed. The image URI is assembled as `{region}-docker.pkg.dev/{project}/{repo}/{app_name}:latest`.

## Key Technical Decisions

- **Noble base image** (not Alpine): Firestore SDK uses gRPC + netty-tcnative which requires glibc; Alpine (musl) causes JVM SIGSEGV.
- **Cloud Build** (not local Docker push): avoids local Docker auth complexity; 120 free build-minutes/day.
- **No VPC/VPC Connector**: Cloud Run ↔ Firestore communicate over Google's internal network via ADC; VPC Connector adds ~$7/month with no benefit.
- **Cloud Run timeout = 30s**: covers 15s graceful drain + `/slow?delay=N` (max ~10s demo).
