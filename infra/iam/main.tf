# Match Cut — IAM for the score container, in its OWN Terraform root (WBG-506).
#
# Applied BY HAND with an IAM-admin Scaleway key, never by CI. Until 2026-10-16
# these resources lived in the CI root (../), which forced the CI key
# (matchcut-terraform, a forge secret) to hold an org-wide IAMApplicationManager
# policy: it could mint API keys for EVERY application in the org, so a CI
# compromise was an org-wide compromise. Scaleway permission sets can't be
# scoped to one application, so the only fix was to stop CI managing IAM.
#
# Usage (admin key in the environment, state creds as AWS_*):
#   cd infra/iam && terraform init && terraform plan
# The CI root takes the runtime application id as var.runtime_application_id;
# change it there if this application is ever replaced.

terraform {
  required_version = ">= 1.5"
  required_providers {
    scaleway = {
      source  = "scaleway/scaleway"
      version = "~> 2.0"
    }
  }
  backend "s3" {
    bucket                      = "matchcut-tfstate"
    key                         = "matchcut/iam/terraform.tfstate"
    region                      = "fr-par"
    endpoints                   = { s3 = "https://s3.fr-par.scw.cloud" }
    skip_credentials_validation = true
    skip_region_validation      = true
    skip_requesting_account_id  = true
    skip_metadata_api_check     = true
    skip_s3_checksum            = true
  }
}

provider "scaleway" {
  region          = "fr-par"
  project_id      = var.project_id
  organization_id = var.organization_id
}

variable "project_id" {
  description = "Scaleway MatchCut project id."
  type        = string
  default     = "75af3548-f2d7-4a8b-a15c-357959a54360"
}

variable "organization_id" {
  description = "Scaleway organization id (the shared Swordstream org)."
  type        = string
  default     = "16e0dc56-6099-47e2-879b-05e4ea84ad23"
}

output "runtime_application_id" {
  description = "Id of the matchcut-runtime IAM application: the Serverless SQL username, and the value of the CI root's var.runtime_application_id."
  value       = scaleway_iam_application.runtime.id
}
