output "service_url" {
  description = "Cloud Run service HTTPS URL"
  value       = google_cloud_run_v2_service.app.uri
}

output "service_account_email" {
  description = "Cloud Run service account email"
  value       = google_service_account.run_sa.email
}

output "budget_name" {
  description = "GCP billing budget display name"
  value       = google_billing_budget.monthly.display_name
}
