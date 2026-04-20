# Inspline BE-2: Stateless API + Graceful Lifecycle + IaC

Stateless REST API with JWT authentication, Firestore persistence, graceful shutdown, multi-stage Docker build, and Terraform IaC — deployed to GCP Cloud Run.

```
be2-backend/   Spring Boot 4 REST API (Java 21, Gradle)
terraform/     GCP infrastructure (Cloud Run + Firestore + Artifact Registry)
```

## Demo Video

[Watch on Dropbox](https://www.dropbox.com/scl/fi/h6mkm7y7fomk0aysi9q5h/Inspline-BE-2-5-mins-demo.mkv?rlkey=hyxsubwtoulv46rkiih54n0qd&st=4vklgxhs&dl=0)


## Table of Contents

- [Technologies and Resources Used](#technologies-and-resources-used)
- [Assignment Requirements](#assignment-requirements)
- [Environment Variables](#environment-variables)
- [Quick Start (Local)](#quick-start-local)
- [Deployed Service (GCP)](#deployed-service-gcp)
- [Infrastructure as Code (Terraform)](#infrastructure-as-code-terraform)
- [API / Backend](#api--backend)
- [Docker](#docker)

# Technologies and Resources Used

### Claude Code (Anthropic) — Primary AI assistant

Used via the Claude Code CLI throughout the entire development process:

| Area | What AI helped with |
|---|---|
| Spring Boot setup | Scaffolding `SecurityConfig`, `JwtAuthFilter`, `AuthService`; wiring `OncePerRequestFilter` correctly |
| Graceful shutdown | Designing `ActiveRequestCounter` + `ShutdownLogger` to satisfy 12F-IX; `@PreDestroy` ordering for Firestore close |
| Firestore integration | `FirestoreConfig` with emulator auto-detection via `FIRESTORE_EMULATOR_HOST`; named database vs `(default)` tradeoff |
| Terraform IaC | All `.tf` files — Cloud Run service, Firestore, Artifact Registry, Service Account, IAM bindings, Cloud Build trigger |
| Dockerfile | Multi-stage build with Noble base image; diagnosing Alpine/musl → JVM crash and switching to noble; diagnosing PID 1 SIGTERM forwarding bug (`sh -c` swallows signal) and fixing with `exec` |
| Integration tests | `AuthIntegrationTest`, `PatientIntegrationTest`, `HealthIntegrationTest` with Mockito Firestore mocks |
| Debugging | Billing budget GCP 400 error diagnosis; `source_hash` trigger to avoid redundant Cloud Build runs |
| Documentation | README structure, Mermaid architecture diagram, architecture decision table |

### Other Resources

| Resource | Purpose |
|---|---|
| GCP documentation | Cloud Run SIGTERM behavior, Firestore Native Mode limits, ADC authentication flow |
| Spring Boot docs | `server.shutdown=graceful`, `ApplicationListener<ContextClosedEvent>` lifecycle |
| Terraform Registry | `google_cloud_run_v2_service`, `google_firestore_database`, `null_resource` provider docs |
| Google Labs (Terraform) | Hands-on learning for first-time Terraform use; confirmed it's the de-facto industry standard and much easier to use than custom scripts |

# Assignment Requirements

## Architecture Diagram and Decisions

```mermaid
graph TB
    Client -->|HTTPS| CR[Cloud Run<br/>be2-api]
    CR -->|gRPC / ADC| FS[(Firestore<br/>Native Mode)]
    CB[Cloud Build] -->|push| AR[Artifact Registry]
    AR -->|deploy| CR

    subgraph GCP Project: inspline-be2
        CR
        FS
        AR
        CB
        SA[Service Account<br/>be2-api-sa<br/>roles/datastore.user]
    end

    SA -.->|identity| CR
    TF[Terraform] -->|provisions| CR
    TF -->|provisions| FS
    TF -->|provisions| AR
    TF -->|provisions| SA
```

| Decision | Rationale |
|---|---|
| GCP Cloud Run | Always Free tier (2M requests/month). Handles SIGTERM natively for graceful shutdown demo. |
| Firestore (not Cloud SQL) | Always Free tier (1GB + 50K reads/day). Cloud SQL has no free tier (~$7/month minimum). |
| Spring Boot 4.0.5 | Native `server.shutdown=graceful` covers 12F-IX without custom signal handling. |
| Terraform (not gcloud scripts) | First-time Terraform user — learned via Google Labs. Declarative, idempotent, single `apply`/`destroy` for all resources. |
| Cloud Build (not local Docker push) | Builds in GCP — no local Docker auth issues. 120 free build-minutes/day. |
| Build triggered by source hash | `null_resource` trigger uses a SHA-1 of `be2-backend/src/**` — Cloud Build only runs when source actually changes, not on every `terraform apply`. |
| `exec` in Dockerfile ENTRYPOINT | Without `exec`, `sh` is PID 1 and doesn't forward SIGTERM to Java — Spring Boot graceful shutdown never fires. `exec` replaces `sh` with the Java process directly. |

## Free Credit/Plan Usage

**Plan:** Claude Code Pro (Anthropic) — used throughout the entire project for all code generation, debugging, and documentation.

**GCP credits:** No paid credits used. All GCP resources run on Always Free tier (Cloud Run: 2M requests/month free; Firestore: 1GB + 50K reads/day free; Cloud Build: 120 build-minutes/day free). Total GCP spend: $0.

## Troubleshooting

| Problem                                                           | Cause | Resolution                                                                                                                                                                                                   |
|-------------------------------------------------------------------|---|--------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| JVM SIGSEGV crash on Docker startup                               | Alpine Linux uses musl libc; the Firestore SDK requires glibc — musl causes a native crash. | Switched base image from `eclipse-temurin:21-jre-alpine` to `eclipse-temurin:21-jre-noble` (Debian-based, glibc).                                                                                            |
| `ShutdownLogger` logs missing in Cloud Run                        | `ENTRYPOINT ["sh", "-c", "java ..."]` makes `sh` PID 1. Cloud Run sends SIGTERM to PID 1, but `sh -c` does not forward signals to its child — Java never receives SIGTERM, so Spring Boot's graceful shutdown never runs. Cloud Run then sends SIGKILL. | Prefixed with `exec`: `ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar app.jar"]`. `exec` replaces the shell with the Java process, making Java PID 1 and ensuring it receives SIGTERM directly.          |
| `[SHUTDOWN] Draining 0 connections` even with in-flight requests  | Cloud Run waits for all in-flight requests to finish **before** sending SIGTERM — by design. With the default 30s timeout, all `/slow` requests complete before shutdown begins, so the drain count is always 0. | Set Cloud Run request timeout to 5s (shorter than the `/slow` delay). Cloud Run sends SIGTERM after 2s even though requests are still running, and `ShutdownLogger` correctly logs the live in-flight count. |

## Implementation Notes

Places where the literal assignment wording was adapted to fit the actual stack:

| Assignment Wording | Implementation | Reason |
|---|---|---|
| Three-stage Dockerfile (Build/Release/Run) | Two-stage Dockerfile (Build + Run) | 12-Factor V defines these as **conceptual pipeline phases**, not Docker `FROM` stages. A third "Release" stage would only copy the same JAR and redeclare the same `ENV` placeholders — no-op complexity. The Release phase is correctly handled at `docker run -e` time, where the immutable artifact meets runtime config. |
| `DB_URL` as a runtime env var | `GCP_PROJECT_ID` instead | `DB_URL` is a SQL-world convention (JDBC). Firestore connects via GCP project identity + ADC — there is no connection URL concept. Satisfies the same 12F-V config-injection principle with the correct abstraction for this stack. |

## Personal Contribution

My role was **selecting the overall direction, reviewing and approving AI proposals, and prompting corrections when output was wrong or incomplete** — not manual code authoring.

Designed the README structure for both root and backend — deciding section organization, what belongs in each file, and how to cross-reference between them.

No significant lines of code were written manually. The AI (Claude Code) generated all source code, Terraform, and Dockerfile. I chose the task, chose GCP as the cloud provider, reviewed each output, and redirected when needed.

**Skipped / Abandoned Items:**

| Item | Reason                                                                                                                                                                                                                                                                                                                                |
|---|---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| Billing budget Terraform (`google_billing_budget`) | Attempted automation outside of the assignment's requirement. GCP API consistently returned `400 invalid argument` with no field-level detail despite correct config. Abandoned after multiple attempts; budget was created manually in GCP Console instead. This is not a required IaC item (IaC minimum is compute + DB + network). |

## BE-2 Checklist

| # | Requirement | Status | Implementation |
|---|---|---|---|
| 1 | 의존성 매니페스트 완전 명시 | ✅ | `be2-backend/build.gradle` declares all dependencies. `./gradlew build` from zero — no global installs. |
| 2 | JWT Stateless 인증 | ✅ | `JwtAuthFilter` + `AuthService`; `SessionCreationPolicy.STATELESS`. Login → JWT → protected endpoints. |
| 3 | Dockerfile + Build/Release/Run 분리 | ✅ | Two-stage Dockerfile (Build: JDK+Gradle; Run: JRE only). See Implementation Notes for why 2 stages, not 3. |
| 4 | Graceful Shutdown | ✅ | `server.shutdown: graceful` + `ShutdownLogger` + `ActiveRequestCounter`. See [`be2-backend/README.md`](be2-backend/README.md#graceful-shutdown-12-factor-ix). |
| 5 | IaC (Infrastructure as Code) | ✅ | Terraform provisions all GCP resources with a single `terraform apply`. |
| 6 | Health Check 엔드포인트 | ✅ | `GET /health` returns 200 (healthy) / 503 (shutting down / DB disconnected). |
| 7 | 클라우드 배포 | ✅ | Deployed to GCP Cloud Run: https://be2-api-zyx4xq2meq-ue.a.run.app |
| 8 | 데모 비디오 (5분 이내) | ✅ | [Demo Video](https://www.dropbox.com/scl/fi/h6mkm7y7fomk0aysi9q5h/Inspline-BE-2-5-mins-demo.mkv?rlkey=hyxsubwtoulv46rkiih54n0qd&st=4vklgxhs&dl=0) — covers all 6 scenarios (a)–(f). |

**Demo video scenarios (requirement 8):**

| # | Scenario |
|---|---|
| (a) | IaC로 인프라 생성 과정 (또는 이미 생성된 리소스 콘솔 확인) |
| (b) | Docker 빌드 → 클라우드 배포 |
| (c) | 로그인 → JWT 발급 → 보호된 API 호출 → 만료/변조 토큰 → 401/403 |
| (d) | `/slow?delay=10` 호출 직후 SIGTERM → Graceful shutdown 로그 |
| (e) | `/health` 엔드포인트의 정상/비정상 응답 |
| (f) | 리소스 정리(삭제) 명령 시연 |

# Environment Variables

| Variable | Required | Description |
|---|---|---|
| `JWT_SECRET` | Yes | HMAC-SHA256 signing key (min 32 characters) |
| `GCP_PROJECT_ID` | Yes (prod) | GCP project ID. Defaults to `local-dev` |
| `FIRESTORE_DB` | No | Firestore database name. Defaults to `(default)` |
| `GOOGLE_APPLICATION_CREDENTIALS` | Local only | Path to service account JSON key |
| `FIRESTORE_EMULATOR_HOST` | Local only | Firestore emulator address (e.g. `127.0.0.1:8090`) |

# Quick Start (Local)

**Step 1 — Clone**
```bash
git clone <repo-url>
```

**Step 2 — Install** (downloads all dependencies and compiles)
```bash
cd be2-backend
./gradlew build -x test
```

**Step 3 — Run**

Option A: Firestore emulator (no GCP credentials needed)
```bash
# Terminal 1: start emulator
gcloud beta emulators firestore start --host-port=127.0.0.1:8090

# Terminal 2: run app
cd be2-backend
FIRESTORE_EMULATOR_HOST=127.0.0.1:8090 \
JWT_SECRET=this-is-a-32-byte-secret-key-here \
./gradlew bootRun
```

Option B: Real Firestore (requires service account key)
```bash
cd be2-backend
GOOGLE_APPLICATION_CREDENTIALS=/path/to/key.json \
JWT_SECRET=this-is-a-32-byte-secret-key-here \
GCP_PROJECT_ID=inspline-be2 \
./gradlew bootRun
```

# Deployed Service (GCP)

**Deployed service:** https://be2-api-zyx4xq2meq-ue.a.run.app

```bash
# Health check
curl https://be2-api-zyx4xq2meq-ue.a.run.app/health

# Login (returns JWT)
TOKEN=$(curl -s -X POST https://be2-api-zyx4xq2meq-ue.a.run.app/auth/login \
  -H "Content-Type: application/json" \
  -d '{"username":"admin","password":"password123"}' | jq -r '.token')

# Call protected endpoint
curl -H "Authorization: Bearer $TOKEN" \
  https://be2-api-zyx4xq2meq-ue.a.run.app/patients
```

# Infrastructure as Code (Terraform)

All infrastructure is defined in `terraform/` and can be created or destroyed with a single command.

### Prerequisites

```bash
gcloud auth login
gcloud auth application-default login
gcloud config set project inspline-be2
cd terraform/
terraform init          # run once, from terraform/ directory
```

### Create all infrastructure

```bash
cd terraform/
terraform apply # jwt_secret set in .tfvars
```

This single command provisions:

| Resource | Terraform Resource | Purpose |
|---|---|---|
| GCP APIs (5) | `google_project_service` | Enable run, firestore, artifactregistry, iam, cloudbuild |
| Artifact Registry | `google_artifact_registry_repository` | Docker image storage |
| Firestore | `google_firestore_database` | Native mode document database |
| Service Account | `google_service_account` | Cloud Run identity with `roles/datastore.user` |
| Docker Image | `null_resource` + Cloud Build | Builds and pushes container image |
| Cloud Run | `google_cloud_run_v2_service` | Serverless compute, `INGRESS_TRAFFIC_ALL` |
| Public Access | `google_cloud_run_v2_service_iam_member` | `allUsers` invoker policy |

### Delete all infrastructure

```bash
terraform destroy
```

Uses a named Firestore database (`be2-api-db`) instead of `(default)`, so `terraform destroy` cleanly deletes it.


# API / Backend

See [`be2-backend/README.md`](be2-backend/README.md) for API reference, environment variables, 12-Factor compliance, and test details.

# Docker

```bash
# Build
docker build -t be2:local ./be2-backend

# Run (with Firestore emulator)
docker run -p 8080:8080 \
  -e JWT_SECRET=this-is-a-32-byte-secret-key-here \
  -e GCP_PROJECT_ID=local-dev \
  -e FIRESTORE_EMULATOR_HOST=host.docker.internal:8090 \
  be2:local
```

| Stage | Base Image | Purpose |
|---|---|---|
| Build | `eclipse-temurin:21-jdk-noble` | Gradle build, produces fat JAR |
| Run | `eclipse-temurin:21-jre-noble` | JRE only, non-root `appuser` |

Secrets are never baked into the image — injected at runtime via `-e` flags or Cloud Run env config.
