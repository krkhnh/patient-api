# Inspline BE-2: Stateless Patient API

Stateless REST API with JWT authentication, Firestore persistence, graceful shutdown, and multi-stage Docker build — deployed to GCP Cloud Run.

See the [root README](../README.md) for project overview, architecture, IaC, quick start, and Docker.

## Table of Contents

- [Environment Variables](#environment-variables)
- [API Reference](#api-reference)
- [12-Factor Compliance](#12-factor-compliance)
- [Tests](#tests)

# Environment Variables

| Variable | Required | Description |
|---|---|---|
| `JWT_SECRET` | Yes | HMAC-SHA256 signing key (min 32 characters) |
| `GCP_PROJECT_ID` | Yes (prod) | GCP project ID. Defaults to `local-dev` |
| `FIRESTORE_DB` | No | Firestore database name. Defaults to `(default)` |
| `GOOGLE_APPLICATION_CREDENTIALS` | Local only | Path to service account JSON key |
| `FIRESTORE_EMULATOR_HOST` | Local only | Firestore emulator address (e.g. `127.0.0.1:8090`) |

# API Reference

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
- No token or tampered token → `403 {"error": "Token invalid"}`
- Expired token → `401 {"error": "Token expired"}`

# 12-Factor Compliance

| Factor | Principle | Implementation |
|---|---|---|
| II | Dependencies | Gradle manages all deps. `./gradlew build` from zero — no global installs. |
| V | Build, Release, Run | Multi-stage Dockerfile separates build (JDK + Gradle) from run (JRE only). Secrets injected at runtime via `-e` flags — never baked into the image. A third "Release" Docker stage was intentionally omitted; see root README [Implementation Notes](../README.md#implementation-notes). |
| VI | Processes | `SessionCreationPolicy.STATELESS`. No server-side sessions. JWT is self-contained. |
| IX | Disposability | `server.shutdown: graceful` + 15s drain window. `@PreDestroy` flips health to 503. In-flight requests complete before exit. |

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

# Tests

```bash
./gradlew test    # 16 integration tests
```

| Test Class | Tests | Coverage |
|---|---|---|
| `AuthIntegrationTest` | 6 | Login, invalid creds, no token, tampered token, expired token, valid token flow |
| `PatientIntegrationTest` | 4 | List patients, get by ID, not found, create patient |
| `HealthIntegrationTest` | 5 | Healthy, DB disconnected, shutting down, slow endpoint, delay cap |
| `Be2BackendApplicationTests` | 1 | Spring context loads |
