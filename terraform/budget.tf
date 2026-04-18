# ── Billing budget alert ─────────────────────────────────────────────────────
# Alerts at 50% and 90% of $1 so any unexpected real spend is caught early.
# Free-tier credits are excluded from spend tracking by GCP automatically.

resource "google_billing_budget" "spend_alert" {
  provider        = google.with_quota
  billing_account = var.billing_account_id
  display_name    = "${var.app_name}-budget"

  budget_filter {
    projects = ["projects/${var.project_id}"]
  }

  amount {
    specified_amount {
      currency_code = "USD"
      units         = "1"
    }
  }

  threshold_rules {
    threshold_percent = 0.5
  }

  threshold_rules {
    threshold_percent = 0.9
  }

  all_updates_rule {
    monitoring_notification_channels = []
    disable_default_iam_recipients   = false
  }

  depends_on = [
    google_project_service.apis["billingbudgets.googleapis.com"],
    google_project_service.apis["cloudbilling.googleapis.com"],
  ]
}
