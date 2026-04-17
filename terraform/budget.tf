# ── Budget Alert — Free-tier spending guard ──────────────────────────────────

data "google_billing_account" "account" {
  provider        = google.with_quota
  billing_account = var.billing_account_id

  depends_on = [
    google_project_service.apis["cloudbilling.googleapis.com"],
  ]
}

data "google_project" "project" {
  project_id = var.project_id
}

resource "google_billing_budget" "monthly" {
  provider        = google.with_quota
  billing_account = data.google_billing_account.account.id
  display_name    = "${var.app_name} monthly budget"

  budget_filter {
    projects = ["projects/${data.google_project.project.number}"]
  }

  amount {
    specified_amount {
      currency_code = "USD"
      units         = "1"
    }
  }

  threshold_rules {
    threshold_percent = 0.5
    spend_basis       = "CURRENT_SPEND"
  }

  threshold_rules {
    threshold_percent = 0.8
    spend_basis       = "CURRENT_SPEND"
  }

  threshold_rules {
    threshold_percent = 1.0
    spend_basis       = "CURRENT_SPEND"
  }

  depends_on = [google_project_service.apis["billingbudgets.googleapis.com"]]
}
