# ── Billing budget alert ─────────────────────────────────────────────────────
# Disabled: google_billing_budget consistently returns 400 "invalid argument"
# despite correct billing_account, numeric project number, and minimal config.
# Root cause unknown — GCP's error gives no field-level detail.
# Set up the budget manually:
#   GCP Console → Billing → Budgets & alerts → Create budget
#   Recommended: $1 limit, alert at 50% and 90%.
