#!/usr/bin/env bash
# infra/create.sh — Creates all GCP infrastructure for be2-backend
# Usage: JWT_SECRET=<your-secret> ./infra/create.sh
# Prereqs: gcloud auth login && gcloud config set project YOUR_PROJECT_ID

set -euo pipefail

PROJECT_ID=$(gcloud config get-value project)
REGION="us-east1"
SERVICE_NAME="be2-api"
REPO_NAME="be2-repo"
IMAGE_NAME="be2"
SA_NAME="be2-cloudrun-sa"
SA_EMAIL="${SA_NAME}@${PROJECT_ID}.iam.gserviceaccount.com"
IMAGE_URI="${REGION}-docker.pkg.dev/${PROJECT_ID}/${REPO_NAME}/${IMAGE_NAME}:latest"

: "${JWT_SECRET:?JWT_SECRET env var is required (min 32 chars)}"

echo "=== Project: ${PROJECT_ID} / Region: ${REGION} ==="

echo ""
echo "=== [1/5] Creating Artifact Registry repository ==="
gcloud artifacts repositories create "${REPO_NAME}" \
  --repository-format=docker \
  --location="${REGION}" \
  --description="BE2 Docker images" \
  --quiet 2>/dev/null || echo "  (already exists, skipping)"

echo ""
echo "=== [2/5] Configuring Docker auth for Artifact Registry ==="
gcloud auth configure-docker "${REGION}-docker.pkg.dev" --quiet

echo ""
echo "=== [3/5] Building and pushing Docker image ==="
# Run from project root (one level up from infra/)
SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
docker build -t "${IMAGE_URI}" "${SCRIPT_DIR}/.."
docker push "${IMAGE_URI}"

echo ""
echo "=== [4/5] Creating IAM service account ==="
gcloud iam service-accounts create "${SA_NAME}" \
  --display-name="BE2 Cloud Run Service Account" \
  --quiet 2>/dev/null || echo "  (already exists, skipping)"

gcloud projects add-iam-policy-binding "${PROJECT_ID}" \
  --member="serviceAccount:${SA_EMAIL}" \
  --role="roles/datastore.user" \
  --quiet

echo ""
echo "=== [5/5] Deploying Cloud Run service ==="
gcloud run deploy "${SERVICE_NAME}" \
  --image="${IMAGE_URI}" \
  --platform=managed \
  --region="${REGION}" \
  --allow-unauthenticated \
  --service-account="${SA_EMAIL}" \
  --set-env-vars="JWT_SECRET=${JWT_SECRET},GCP_PROJECT_ID=${PROJECT_ID}" \
  --memory=512Mi \
  --cpu=1 \
  --min-instances=0 \
  --max-instances=3 \
  --timeout=60 \
  --quiet

SERVICE_URL=$(gcloud run services describe "${SERVICE_NAME}" \
  --platform=managed \
  --region="${REGION}" \
  --format="value(status.url)")

echo ""
echo "========================================"
echo "  DEPLOYMENT COMPLETE"
echo "  Service URL: ${SERVICE_URL}"
echo "  Health check: curl ${SERVICE_URL}/health"
echo "========================================"
