# BE-2: Stateless Patient API

Stateless REST API with JWT authentication, Firestore persistence, graceful shutdown, and multi-stage Docker build — deployed to GCP Cloud Run.

See the [root README](../README.md) for architecture diagram, Terraform IaC, and architecture decisions.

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

**Step 3 — Run**

Option A: Firestore emulator (no GCP credentials needed)
```bash
# Terminal 1: start emulator
gcloud beta emulators firestore start --host-port=127.0.0.1:8090

# Terminal 2: run app
FIRESTORE_EMULATOR_HOST=127.0.0.1:8090 \
JWT_SECRET=this-is-a-32-byte-secret-key-here \
./gradlew bootRun
```

Option B: Real Firestore (requires service account key)
```bash
GOOGLE_APPLICATION_CREDENTIALS=/path/to/key.json \
JWT_SECRET=this-is-a-32-byte-secret-key-here \
GCP_PROJECT_ID=inspline-be2 \
./gradlew bootRun
```

## Environment Variables

| Variable | Required | Description |
|---|---|---|
| `JWT_SECRET` | Yes | HMAC-SHA256 signing key (min 32 characters) |
| `GCP_PROJECT_ID` | Yes (prod) | GCP project ID. Defaults to `local-dev` |
| `FIRESTORE_DB` | No | Firestore database name. Defaults to `(default)` |
| `GOOGLE_APPLICATION_CREDENTIALS` | Local only | Path to service account JSON key |
| `FIRESTORE_EMULATOR_HOST` | Local only | Firestore emulator address (e.g. `127.0.0.1:8090`) |

## API Reference

| Method | Path | Auth | Description |
|---|---|---|---|
| `POST` | `/auth/login` | No | Authenticate and receive JWT |
| `GET` | `/patients` | JWT | List all patients |
| `GET` | `/patients/{id}` | JWT | Get patient by ID |
| `POST` | `/patients` | JWT | Create a new patient |
| `GET` | `/health` | No | Health check (200/503) |
| `GET` | `/slow?delay=N` | No | Simulates long request (max 30s) |

**Test credentials:** `admin` / `password123`, `doctor` / `secret456`

**Auth errors:**
- No token or tampered token -> `403 {"error": "Token invalid"}`
- Expired token -> `401 {"error": "Token expired"}`

## Docker (Multi-stage Build)

```bash
# Build
docker build -t be2:local .

# Run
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

## Graceful Shutdown (12-Factor IX)

```yaml
# application.yaml
server:
  shutdown: graceful
spring:
  lifecycle:
    timeout-per-shutdown-phase: 15s
```

On SIGTERM:
1. `@PreDestroy` marks health endpoint as 503 (`shutting_down`)
2. Spring stops accepting new connections
3. In-flight requests drain (up to 15s timeout)
4. Firestore connections close
5. JVM exits

**Demo:**
```bash
# Terminal 1: curl <service>/slow?delay=10    (starts long request)
# Terminal 2: curl <service>/health           (returns 200 healthy)
# Send SIGTERM to the process
# Terminal 2: curl <service>/health           (returns 503 shutting_down)
# Terminal 1: request completes normally after 10s
```

## Troubleshooting

| Problem | Cause | Resolution |
|---|---|---|
| JVM SIGSEGV crash on startup | Alpine Linux uses musl libc; Firestore SDK's gRPC transport (netty-tcnative) requires glibc — musl causes a native crash. | Switched base image from `eclipse-temurin:21-jre-alpine` to `eclipse-temurin:21-jre-noble` (Debian-based, glibc). |
| Requirement specified a three-stage Dockerfile (Build/Release/Run) | 12-Factor V defines these as **conceptual pipeline phases**, not Docker `FROM` stages. A third "Release" stage would only copy the same JAR and redeclare the same `ENV` placeholders — no-op complexity. | Kept two stages. The Release phase is correctly handled at `docker run -e` time, which is where the immutable artifact meets runtime config. |
| Requirement specified `DB_URL` as a runtime env var | `DB_URL` is a SQL-world convention (JDBC). Firestore connects via GCP project identity + ADC over gRPC — there is no connection URL concept. | Used `GCP_PROJECT_ID` instead. Satisfies the same 12F-V config-injection principle with the correct abstraction for this stack. |

## 12-Factor Compliance

| Factor | Principle | Implementation |
|---|---|---|
| II | Dependencies | Gradle manages all deps. `./gradlew build` from zero — no global installs. |
| V | Build, Release, Run | Multi-stage Dockerfile separates build (JDK + Gradle) from run (JRE only). Secrets injected at runtime via `-e` flags — never baked into the image. A third "Release" Docker stage was intentionally omitted; see Troubleshooting. |
| VI | Processes | `SessionCreationPolicy.STATELESS`. No server-side sessions. JWT is self-contained. |
| IX | Disposability | `server.shutdown: graceful` + 15s drain window. `@PreDestroy` flips health to 503. In-flight requests complete before exit. |

## Tests

```bash
./gradlew test    # 16 integration tests
```

| Test Class | Tests | Coverage |
|---|---|---|
| `AuthIntegrationTest` | 6 | Login, invalid creds, no token, tampered token, expired token, valid token flow |
| `PatientIntegrationTest` | 4 | List patients, get by ID, not found, create patient |
| `HealthIntegrationTest` | 5 | Healthy, DB disconnected, shutting down, slow endpoint, delay cap |
| `Be2BackendApplicationTests` | 1 | Spring context loads |

## AI Tool Usage

Claude Code was used for:
- Implementation plan and architecture design
- Spring Boot source code (controllers, services, filters, config)
- Dockerfile (multi-stage build)
- Terraform configuration (all `.tf` files)
- Integration test authoring
- Debugging: Alpine/musl gRPC crash, Spring Boot 4.x test API changes, Firestore mock setup
