# Remote Terraform state on Scaleway Object Storage (S3-compatible), fr-par/EU.
# Durable, multi-machine state — replaces the old local+gitignored tfstate.
# Credentials are supplied via env (AWS_ACCESS_KEY_ID / AWS_SECRET_ACCESS_KEY set to
# the matchcut-terraform Scaleway key); never committed. The skip_* flags + the
# explicit s3 endpoint are required for a non-AWS S3 implementation.
terraform {
  backend "s3" {
    bucket                      = "matchcut-tfstate"
    key                         = "matchcut/infra/terraform.tfstate"
    region                      = "fr-par"
    endpoints                   = { s3 = "https://s3.fr-par.scw.cloud" }
    skip_credentials_validation = true
    skip_region_validation      = true
    skip_requesting_account_id  = true
    skip_metadata_api_check     = true
    skip_s3_checksum            = true
  }
}
