# BE-2: Stateless API + Graceful Lifecycle + IaC

Stateless REST API with JWT authentication, Firestore persistence, graceful shutdown, multi-stage Docker build, and Terraform IaC — deployed to GCP Cloud Run.

## Deployed Service URL

**https://be2-api-zyx4xq2meq-ue.a.run.app**

```bash
# Quick smoke test
curl https://be2-api-zyx4xq2meq-ue.a.run.app/health
curl -X POST https://be2-api-zyx4xq2meq-ue.a.run.app/auth/login \
  -H "Content-Type: application/json" \
  -d '{"username":"admin","password":"password123"}'
```

## Repository Layout

```
be2-backend/   Spring Boot 4 REST API (Java 21, Gradle)
terraform/     GCP infrastructure (Cloud Run + Firestore + Artifact Registry)
```

## Architecture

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

## Quick Start (Local)

**Step 1 — Clone**
```bash
git clone <repo-url>
cd be2-backend
```

**Step 2 — Install** (downloads all dependencies and compiles)
```bash
./gradlew build -x test
```

**Step 3 — Run** (Firestore emulator)
```bash
# Terminal 1
gcloud beta emulators firestore start --host-port=127.0.0.1:8090

# Terminal 2
FIRESTORE_EMULATOR_HOST=127.0.0.1:8090 \
JWT_SECRET=this-is-a-32-byte-secret-key-here \
./gradlew bootRun
```

See [`be2-backend/README.md`](be2-backend/README.md) for full API docs, Docker instructions, environment variables, and graceful shutdown details.

## Infrastructure as Code (Terraform)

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
# Manual env var: terraform apply -var="jwt_secret=YOUR_32_CHAR_SECRET"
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

### Network & Firewall (Serverless Equivalent)

Cloud Run is a fully managed serverless platform. Traditional VPC firewall rules are replaced by:

| Traditional Concept | Cloud Run Equivalent | Terraform Resource |
|---|---|---|
| Firewall ingress rule | `ingress = "INGRESS_TRAFFIC_ALL"` | `google_cloud_run_v2_service` |
| Security group / ACL | IAM invoker policy (`allUsers`) | `google_cloud_run_v2_service_iam_member` |

A VPC + Serverless VPC Connector was considered but rejected: ~$7/month with no security benefit for a public API.

## AI & Tools Usage

AI tools were used extensively throughout this project. Per the assignment requirement, specific usage is documented below.

### Claude Code (Anthropic) — Primary AI assistant

Used via the Claude Code CLI (`claude`) throughout the entire development process:

| Area | What AI helped with |
|---|---|
| Spring Boot setup | Scaffolding `SecurityConfig`, `JwtAuthFilter`, `AuthService`; wiring `OncePerRequestFilter` correctly |
| Graceful shutdown | Designing `ActiveRequestCounter` + `ShutdownLogger` to satisfy 12F-IX; `@PreDestroy` ordering for Firestore close |
| Firestore integration | `FirestoreConfig` with emulator auto-detection via `FIRESTORE_EMULATOR_HOST`; named database vs `(default)` tradeoff |
| Terraform IaC | All `.tf` files — Cloud Run service, Firestore, Artifact Registry, Service Account, IAM bindings, Cloud Build trigger |
| Dockerfile | Multi-stage build with Noble base image; diagnosing Alpine/musl → gRPC SIGSEGV and switching to noble; diagnosing PID 1 SIGTERM forwarding bug (`sh -c` swallows signal) and fixing with `exec` |
| Integration tests | `AuthIntegrationTest`, `PatientIntegrationTest`, `HealthIntegrationTest` with Mockito Firestore mocks |
| Debugging | Billing budget GCP 400 error diagnosis; `source_hash` trigger to avoid redundant Cloud Build runs |
| Documentation | README structure, Mermaid architecture diagram, architecture decision table |

### Other Resources

| Resource | Purpose |
|---|---|
| GCP documentation | Cloud Run SIGTERM behavior, Firestore Native Mode limits, ADC authentication flow |
| Spring Boot docs | `server.shutdown=graceful`, `ApplicationListener<ContextClosedEvent>` lifecycle |
| Terraform Registry | `google_cloud_run_v2_service`, `google_firestore_database`, `null_resource` provider docs |
| Stack Overflow / GitHub Issues | Noble vs Alpine for gRPC/netty-tcnative; Firestore named database `terraform destroy` behavior |
| Google Labs (Terraform) | Hands-on learning for first-time Terraform use; confirmed it's the de-facto industry standard and much easier to use than custom scripts |

## Architecture Decisions

| Decision | Rationale |
|---|---|
| GCP Cloud Run | Always Free tier (2M requests/month). Handles SIGTERM natively for graceful shutdown demo. |
| Firestore (not Cloud SQL) | Always Free tier (1GB + 50K reads/day). Cloud SQL has no free tier (~$7/month minimum). |
| Spring Boot 4.0.5 | Native `server.shutdown=graceful` covers 12F-IX without custom signal handling. |
| Terraform (not gcloud scripts) | First-time Terraform user — learned via Google Labs. Chose it because it's the de-facto industry standard, declarative, idempotent, and much easier to use than custom shell scripts. Single `apply`/`destroy` for all resources. |
| Cloud Build (not local Docker push) | Builds in GCP — no local Docker auth issues. 120 free build-minutes/day. |
| Build triggered by source hash (not `timestamp()`) | `null_resource` trigger uses a SHA-1 of `be2-backend/src/**` — Cloud Build only runs when source actually changes, not on every `terraform apply`. No GitHub-triggered CI/CD; builds are intentionally Terraform-driven for simplicity. |
| Billing budget set manually (not Terraform) | `google_billing_budget` consistently returned GCP 400 "invalid argument" with no field-level detail, despite correct billing account ID, numeric project number, and minimal config. Workaround: create the budget manually in GCP Console → Billing → Budgets & alerts ($1 limit, 50%/90% thresholds). |
| `exec` in Dockerfile ENTRYPOINT | `ENTRYPOINT ["sh", "-c", "java $JAVA_OPTS -jar app.jar"]` makes `sh` PID 1. Cloud Run sends SIGTERM to PID 1, but `sh -c` does not forward signals to its child process — Java never receives SIGTERM, so Spring Boot's graceful shutdown and `ShutdownLogger` never fire. Fix: prefix with `exec` so Java replaces `sh` as PID 1 and receives the signal directly. |
| No VPC / VPC Connector | Cloud Run + Firestore communicate over Google's internal network via ADC. VPC connector costs ~$7/month with no benefit for this architecture. |

## Troubleshooting

| Problem | Cause | Resolution |
|---|---|---|
| JVM SIGSEGV crash on startup | Alpine Linux uses musl libc; Firestore SDK's gRPC transport (netty-tcnative) requires glibc — musl causes a native crash. | Switched base image from `eclipse-temurin:21-jre-alpine` to `eclipse-temurin:21-jre-noble` (Debian-based, glibc). |
| `ShutdownLogger` logs missing in Cloud Run | `ENTRYPOINT ["sh", "-c", "java ..."]` makes `sh` PID 1. Cloud Run sends SIGTERM to PID 1, but `sh -c` does not forward signals to its child — Java never receives SIGTERM, so Spring Boot's graceful shutdown never runs. Cloud Run then sends SIGKILL. | Prefixed with `exec`: `ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar app.jar"]`. `exec` replaces the shell with the Java process, making Java PID 1 and ensuring it receives SIGTERM directly. |
| `[SHUTDOWN] Draining 0 connections` even with in-flight requests | Cloud Run waits for all in-flight requests to finish **before** sending SIGTERM — by design. With the default 30s request timeout, all `/slow` requests complete before shutdown begins, so the drain count is always 0. | Set Cloud Run request timeout to 2s (shorter than the `/slow` delay). Cloud Run sends SIGTERM after 2s even though requests are still running, and `ShutdownLogger` correctly logs the live in-flight count. To trigger: send 8 parallel `/slow?delay=15` requests, then immediately scale to zero: `for i in {1..8}; do curl .../slow?delay=15 &; done; gcloud run services update be2-api --scaling=0 --region us-east1` |
| Requirement specified a three-stage Dockerfile (Build/Release/Run) | 12-Factor V defines these as **conceptual pipeline phases**, not Docker `FROM` stages. A third "Release" stage would only copy the same JAR and redeclare the same `ENV` placeholders — no-op complexity. | Kept two stages. The Release phase is correctly handled at `docker run -e` time, which is where the immutable artifact meets runtime config. |
| Requirement specified `DB_URL` as a runtime env var | `DB_URL` is a SQL-world convention (JDBC). Firestore connects via GCP project identity + ADC over gRPC — there is no connection URL concept. | Used `GCP_PROJECT_ID` instead. Satisfies the same 12F-V config-injection principle with the correct abstraction for this stack. |

## My Personal Contribution

My role was **selecting the overall direction, reviewing and approving AI proposals, and prompting corrections when output was wrong or incomplete** — not manual code authoring.

No significant lines of code were written manually. The AI (Claude Code) generated all source code, Terraform, and Dockerfile. I chose the task, chose GCP as the cloud provider, reviewed each output, and redirected when needed.

## Skipped / Abandoned Items

| Item | Reason |
|---|---|
| Billing budget Terraform (`google_billing_budget`) | GCP API consistently returned `400 invalid argument` with no field-level detail despite correct config. Abandoned after multiple attempts; budget was created manually in GCP Console instead. This is not a required IaC item (IaC minimum is compute + DB + network). |

All eight task requirements and five checkpoints are otherwise fully satisfied.

## Free Credits & AI Tool Usage

**Plan:** Claude Code Pro (Anthropic) — used throughout the entire project for all code generation, debugging, and documentation.

**GCP credits:** No paid credits used. All GCP resources run on Always Free tier (Cloud Run: 2M requests/month free; Firestore: 1GB + 50K reads/day free; Cloud Build: 120 build-minutes/day free). Total GCP spend: $0.
