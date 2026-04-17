variable "project_id" {
  description = "GCP project ID"
  type        = string
}

variable "region" {
  description = "GCP region for all resources"
  type        = string
  default     = "us-east1"
}

variable "jwt_secret" {
  description = "JWT signing secret (min 32 characters)"
  type        = string
  sensitive   = true
}

variable "billing_account_id" {
  description = "GCP billing account ID (format: XXXXXX-XXXXXX-XXXXXX)"
  type        = string
}

variable "app_name" {
  description = "Application / Cloud Run service name"
  type        = string
  default     = "be2-api"
}
