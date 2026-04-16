# ── Artifact Registry — Docker image storage ────────────────────────────────

resource "google_artifact_registry_repository" "repo" {
  repository_id = "${var.app_name}-repo"
  location      = var.region
  format        = "DOCKER"
  description   = "Container images for ${var.app_name}"

  depends_on = [google_project_service.apis["artifactregistry.googleapis.com"]]
}
