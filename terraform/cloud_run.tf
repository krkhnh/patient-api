# ── Cloud Run — Compute + Network ingress ────────────────────────────────────

resource "google_cloud_run_v2_service" "app" {
  name     = var.app_name
  location = var.region

  deletion_protection = false

  # Network: allow all inbound HTTPS traffic (firewall equivalent)
  ingress = "INGRESS_TRAFFIC_ALL"

  template {
    service_account = google_service_account.run_sa.email
    timeout         = "5s" # Allow in-flight requests to drain

    scaling {
      min_instance_count = 0 # Scale to zero (free tier)
      max_instance_count = 3
    }

    containers {
      image = local.image_uri

      ports {
        container_port = 8080
      }

      env {
        name  = "SPRING_PROFILES_ACTIVE"
        value = "cloud"
      }

      env {
        name  = "JWT_SECRET"
        value = var.jwt_secret
      }

      env {
        name  = "GCP_PROJECT_ID"
        value = var.project_id
      }

      env {
        name  = "FIRESTORE_DB"
        value = google_firestore_database.default.name
      }

      resources {
        limits = {
          memory = "512Mi"
          cpu    = "1"
        }
      }
    }
  }

  lifecycle {
    ignore_changes = [client]
  }

  depends_on = [
    null_resource.docker_build,
    google_firestore_database.default,
    google_project_iam_member.firestore_user,
    google_project_service.apis["run.googleapis.com"],
  ]
}

# Network: public access policy (security group equivalent)
resource "google_cloud_run_v2_service_iam_member" "public_access" {
  name     = google_cloud_run_v2_service.app.name
  location = var.region
  role     = "roles/run.invoker"
  member   = "allUsers"
}
