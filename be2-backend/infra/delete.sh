#!/usr/bin/env bash
# infra/delete.sh — Destroys all GCP infrastructure created by create.sh
# Usage: ./infra/delete.sh
# WARNING: This deletes the Cloud Run service, Artifact Registry repo, and IAM service account.
#          Firestore data and the GCP project itself are NOT deleted.

set -euo pipefail

PROJECT_ID=$(gcloud config get-value project)
REGION="us-east1"
SERVICE_NAME="be2-api"
REPO_NAME="be2-repo"
SA_NAME="be2-cloudrun-sa"
SA_EMAIL="${SA_NAME}@${PROJECT_ID}.iam.gserviceaccount.com"

echo "=== Project: ${PROJECT_ID} ==="
echo "WARNING: This will delete all be2 infrastructure. Ctrl+C within 5s to abort."
sleep 5

echo ""
echo "=== [1/3] Deleting Cloud Run service ==="
gcloud run services delete "${SERVICE_NAME}" \
  --platform=managed \
  --region="${REGION}" \
  --quiet

echo ""
echo "=== [2/3] Deleting Artifact Registry repository ==="
gcloud artifacts repositories delete "${REPO_NAME}" \
  --location="${REGION}" \
  --quiet

echo ""
echo "=== [3/3] Deleting IAM service account ==="
gcloud iam service-accounts delete "${SA_EMAIL}" --quiet

echo ""
echo "========================================"
echo "  TEARDOWN COMPLETE"
echo "  Note: Firestore data still exists."
echo "  To delete: Firebase Console → Firestore → Delete collection"
echo "========================================"
