variable "project_id" {
  description = "Scaleway MatchCut project id (NOT SpectraQC's default project 16e0dc56-…)."
  type        = string
  default     = "75af3548-f2d7-4a8b-a15c-357959a54360"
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

variable "db_application_id" {
  description = "IAM application whose id is the Serverless SQL connection username (it holds the ServerlessSQL permission). Defaults to matchcut-terraform."
  type        = string
  default     = "02b3a7da-50b2-4887-bdcf-dafb289aab85" # matchcut-terraform
}

variable "db_secret_key" {
  description = "API secret key of db_application_id — the Serverless SQL connection password. Sensitive; supplied at deploy (TF_VAR_db_secret_key), never committed."
  type        = string
  default     = ""
  sensitive   = true
}

variable "server_image_tag" {
  description = "Tag of the matchcut-server image in the registry. The deploy pushes an immutable tag and passes it here; defaults to latest for plan."
  type        = string
  default     = "latest"
}
