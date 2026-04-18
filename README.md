# BE-2: Stateless API + Graceful Lifecycle + IaC

Stateless REST API with JWT authentication, Firestore persistence, graceful shutdown, multi-stage Docker build, and Terraform IaC — deployed to GCP Cloud Run.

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

See [`be2-backend/README.md`](be2-backend/README.md) for full API docs, Docker instructions, environment variables, and architecture decisions.

## Infrastructure (Terraform)

```bash
cd terraform/
terraform init
terraform apply -var="jwt_secret=YOUR_32_CHAR_SECRET"   # create all infra
terraform destroy                                        # delete all infra
```

## Repository Layout

```
be2-backend/   Spring Boot 4 REST API (Java 21, Gradle)
terraform/     GCP infrastructure (Cloud Run + Firestore + Artifact Registry)
```
