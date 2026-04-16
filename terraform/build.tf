# ── Docker image build via Cloud Build ────────────────────────────────────────

locals {
  image_uri = "${var.region}-docker.pkg.dev/${var.project_id}/${google_artifact_registry_repository.repo.repository_id}/${var.app_name}:latest"
}

resource "null_resource" "docker_build" {
  triggers = {
    always_rebuild = timestamp()
  }

  provisioner "local-exec" {
    interpreter = ["bash", "-c"]
    command     = "sleep 30 && gcloud builds submit --project=${var.project_id} --region=${var.region} --tag=${local.image_uri} ${path.module}/../be2-backend"
  }

  depends_on = [
    google_artifact_registry_repository.repo,
    google_project_service.apis["cloudbuild.googleapis.com"],
    google_project_iam_member.cloudbuild_editor,
  ]
}
