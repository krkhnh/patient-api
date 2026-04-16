# ── IAM — Service account + least-privilege roles (access control) ───────────

resource "google_service_account" "run_sa" {
  account_id   = "${var.app_name}-sa"
  display_name = "Cloud Run identity for ${var.app_name}"

  depends_on = [google_project_service.apis["iam.googleapis.com"]]
}

# Firestore read/write — least privilege
resource "google_project_iam_member" "firestore_user" {
  project = var.project_id
  role    = "roles/datastore.user"
  member  = "serviceAccount:${google_service_account.run_sa.email}"
}

# Cloud Build — allow the caller to submit builds
data "google_client_openid_userinfo" "me" {}

resource "google_project_iam_member" "cloudbuild_editor" {
  project = var.project_id
  role    = "roles/cloudbuild.builds.editor"
  member  = "user:${data.google_client_openid_userinfo.me.email}"

  depends_on = [google_project_service.apis["cloudbuild.googleapis.com"]]
}
