variable "project_id" {
  description = "Scaleway MatchCut project id (NOT SpectraQC's default project 16e0dc56-…)."
  type        = string
  default     = "75af3548-f2d7-4a8b-a15c-357959a54360"
}

variable "organization_id" {
  description = "Scaleway organization id (the shared Swordstream org). Kept for the provider; this root manages no IAM resources since WBG-506 (see infra/iam/)."
  type        = string
  default     = "16e0dc56-6099-47e2-879b-05e4ea84ad23"
}

variable "region" {
  description = "Scaleway region (EU invariant). fr-par / nl-ams / pl-waw are all EU."
  type        = string
  default     = "fr-par"
}

variable "db_name" {
  description = "Serverless SQL database name."
  type        = string
  default     = "matchcut"
}

variable "db_max_cpu" {
  description = "Max vCPU the Serverless SQL DB may burst to (min is 0 = scale-to-zero). Small is ample for a weekly board."
  type        = number
  default     = 4
}

variable "runtime_application_id" {
  description = "Id of the matchcut-runtime IAM application (the Serverless SQL username, MCG-76). The application is managed in infra/iam/, a separate root applied by hand with an IAM-admin key, so this CI root (and its key) needs no IAM rights (WBG-506)."
  type        = string
  default     = "ddd3e069-ce7f-4b86-8dce-aaf632538cda"
}

variable "db_secret_key" {
  description = "API secret key of the matchcut-runtime application (infra/iam/) — the Serverless SQL connection password (MCG-76). Minted out-of-band (Scaleway shows the secret once) and supplied at deploy as TF_VAR_db_secret_key; never committed. Migrations use the matchcut-terraform identity separately (see docs/deployment.md), not this key."
  type        = string
  default     = ""
  sensitive   = true
}

variable "server_image_tag" {
  description = "Tag of the matchcut-server image in the registry. The deploy pushes an immutable tag and passes it here; defaults to latest for plan."
  type        = string
  default     = "latest"
}
