# ── Firestore ───────────────

resource "google_firestore_database" "default" {
  name            = "${var.app_name}-db"
  location_id     = var.region
  type            = "FIRESTORE_NATIVE"
  deletion_policy = "DELETE"

  depends_on = [google_project_service.apis["firestore.googleapis.com"]]
}
