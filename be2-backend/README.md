# Patient API — Backend

Stateless REST API with JWT authentication, Firestore persistence, graceful shutdown, and multi-stage Docker build.

See the [root README](../README.md) for project overview, architecture, IaC, quick start, and Docker.

## Table of Contents

- [Environment Variables](#environment-variables)
- [API Reference](#api-reference)
- [12-Factor Compliance](#12-factor-compliance)
- [Graceful Shutdown](#graceful-shutdown-12-factor-ix)
- [Tests](#tests)

# Environment Variables

| Variable | Required | Description |
|----------|----------|-------------|
| `JWT_SECRET` | Yes | HMAC-SHA256 signing key (min 32 characters) |
| `GCP_PROJECT_ID` | Yes (prod) | GCP project ID. Defaults to `local-dev` |
| `FIRESTORE_DB` | No | Firestore database name. Defaults to `(default)` |
| `GOOGLE_APPLICATION_CREDENTIALS` | Local only | Path to service account JSON key |
| `FIRESTORE_EMULATOR_HOST` | Local only | Firestore emulator address (e.g. `127.0.0.1:8090`) |

# API Reference

| Method | Path | Auth | Description |
|--------|------|------|-------------|
| `POST` | `/auth/login` | No | Authenticate and receive JWT |
| `GET` | `/patients` | JWT | List all patients |
| `GET` | `/patients/{id}` | JWT | Get patient by ID (404 if missing) |
| `POST` | `/patients` | JWT | Create a new patient (server-generated UUID) |
| `GET` | `/health` | No | Health check — `200` healthy / `503` shutting down or DB disconnected |
| `GET` | `/slow?delay=N` | No | Sleeps N seconds (max 30) — graceful shutdown demo |

**Demo credentials:** `admin` / `password123`, `doctor` / `secret456`

**Auth errors:**
- No token or tampered token → `403 {"error": "Token invalid"}`
- Expired token → `401 {"error": "Token expired"}`

**Health response body:**
```json
{ "status": "healthy | unhealthy | shutting_down", "db": "connected | disconnected | draining", "uptime": "<seconds>" }
```

# 12-Factor Compliance

| Factor | Principle | Implementation |
|--------|-----------|----------------|
| II | Dependencies | Gradle manages all deps. `./gradlew build` from zero — no global installs. Lockfile committed. |
| V | Build, Release, Run | Multi-stage Dockerfile: Build stage (JDK + Gradle) produces fat JAR; Run stage (JRE only) copies it. Secrets injected at runtime via `-e` — never baked into the image. |
| VI | Processes | `SessionCreationPolicy.STATELESS`. No server-side sessions. JWT is self-contained. |
| IX | Disposability | `server.shutdown: graceful` + 15s drain window. Health → 503 on shutdown. In-flight requests complete before JVM exits. |

# Graceful Shutdown (12-Factor IX)

```yaml
# application.yaml
server:
  shutdown: graceful
spring:
  lifecycle:
    timeout-per-shutdown-phase: 15s
```

On SIGTERM:
1. `ShutdownLogger` marks health endpoint as `503 shutting_down` (load balancer stops routing)
2. `ActiveRequestCounter` tracks in-flight request count
3. Spring stops accepting new connections
4. In-flight requests drain (up to 15s)
5. `@PreDestroy` closes Firestore client
6. JVM exits

**Demo:**
```bash
# Terminal 1: start a long request
curl <host>/slow?delay=10

# Terminal 2: watch health
curl <host>/health   # → 200 healthy

# Send SIGTERM to the Java process
kill -SIGTERM <pid>

# Terminal 2: health now returns 503 shutting_down
# Terminal 1: request completes normally after 10s
```

# Tests

```bash
cd be2-backend
./gradlew test
```

| Test Class | Tests | Coverage |
|------------|-------|----------|
| `AuthIntegrationTest` | 6 | Login, invalid creds, no token, tampered token, expired token, valid token flow |
| `PatientIntegrationTest` | 4 | List patients, get by ID, not found, create patient |
| `HealthIntegrationTest` | 5 | Healthy, DB disconnected, shutting down, slow endpoint, delay cap |
| `ActiveRequestCounterIntegrationTest` | 1 | Counter increments/decrements correctly |
| `PatientApiApplicationTests` | 1 | Spring context loads |

All tests mock the `Firestore` bean — no GCP credentials or emulator needed to run tests.
