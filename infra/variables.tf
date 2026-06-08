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

variable "pg_engine" {
  description = "Managed PostgreSQL engine version."
  type        = string
  default     = "PostgreSQL-15"
}

variable "db_node_type" {
  description = "RDB node type. DB-DEV-S is the smallest — ample for a low-traffic weekly board."
  type        = string
  default     = "DB-DEV-S"
}

variable "db_name" {
  description = "Application database name."
  type        = string
  default     = "matchcut"
}

variable "db_admin_user" {
  description = "Bootstrap admin role created with the instance. The service never uses it."
  type        = string
  default     = "matchcut_admin"
}

variable "db_app_user" {
  description = "Least-privilege application role the service and migrations connect as."
  type        = string
  default     = "matchcut_app"
}

variable "server_image_tag" {
  description = "Tag of the matchcut-server image in the registry. The deploy pipeline (MCG-55) pushes an immutable tag and passes it here; defaults to latest for plan."
  type        = string
  default     = "latest"
}
