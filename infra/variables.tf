variable "project_id" {
  description = "Scaleway MatchCut project id (NOT SpectraQC's default project 16e0dc56-…)."
  type        = string
  default     = "75af3548-f2d7-4a8b-a15c-357959a54360"
}

variable "organization_id" {
  description = "Scaleway organization id (the shared Swordstream org). Required so the IAM application/policy in iam.tf resolve to the right org (MCG-76)."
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

# Serverless SQL connection username = the IAM application id the container
# authenticates as. MCG-76 intends matchcut-runtime; deferred (see service.tf), so
# this defaults to the matchcut-terraform application id — the schema owner — until
# the in-DB grant that lets matchcut-runtime read the existing schema is run.
variable "db_app_user" {
  description = "IAM application id used as the Serverless SQL connection username. Defaults to matchcut-terraform (schema owner); set to the matchcut-runtime id once MCG-76's in-DB grant lands."
  type        = string
  default     = "02b3a7da-50b2-4887-bdcf-dafb289aab85"
}

variable "db_secret_key" {
  description = "Serverless SQL connection password = an API secret key of the db_app_user application. Supplied at deploy as TF_VAR_db_secret_key; never committed. (MCG-76 intent: a matchcut-runtime key; while deferred, a NON-leaked matchcut-terraform key.)"
  type        = string
  default     = ""
  sensitive   = true
}

variable "server_image_tag" {
  description = "Tag of the matchcut-server image in the registry. The deploy pushes an immutable tag and passes it here; defaults to latest for plan."
  type        = string
  default     = "latest"
}
