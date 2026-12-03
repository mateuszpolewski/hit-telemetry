variable "aws_region" {
  description = "AWS region for all resources."
  type        = string
  default     = "eu-central-1"
}

variable "environment" {
  description = "Deployment environment name (e.g. dev, prod)."
  type        = string
  default     = "dev"
}

variable "imports_bucket_name" {
  description = "Name of the private S3 bucket receiving raw CSV imports."
  type        = string
  default     = "hit-telemetry-imports"
}

variable "imports_key_prefix" {
  description = "Object key prefix under which pre-signed uploads are written."
  type        = string
  default     = "imports/"
}

variable "frontend_allowed_origins" {
  description = "Origins allowed to upload CSVs directly to S3 via pre-signed URLs."
  type        = list(string)
  default     = ["http://localhost:4200"]
}

variable "raw_import_retention_days" {
  description = "Days after which raw CSV uploads are expired from S3."
  type        = number
  default     = 30
}

variable "sqs_visibility_timeout_seconds" {
  description = "Visibility timeout for the import queue; must exceed worst-case import processing time."
  type        = number
  default     = 120
}

variable "sqs_max_receive_count" {
  description = "Receives before a message is moved to the DLQ."
  type        = number
  default     = 3
}

variable "vpc_id" {
  description = "VPC hosting the RDS instance and application workloads."
  type        = string
}

variable "private_subnet_ids" {
  description = "Private subnet IDs (at least two AZs) for the RDS subnet group."
  type        = list(string)

  validation {
    condition     = length(var.private_subnet_ids) >= 2
    error_message = "RDS requires private subnets in at least two availability zones."
  }
}

variable "db_allowed_security_group_ids" {
  description = "Security groups (API / worker) allowed to connect to PostgreSQL."
  type        = list(string)
  default     = []
}

variable "db_instance_class" {
  description = "RDS instance class."
  type        = string
  default     = "db.t4g.micro"
}

variable "db_engine_version" {
  description = "PostgreSQL major engine version."
  type        = string
  default     = "17"
}

variable "db_allocated_storage_gb" {
  description = "Initial allocated storage in GiB."
  type        = number
  default     = 20
}

variable "db_max_allocated_storage_gb" {
  description = "Upper bound for storage autoscaling in GiB."
  type        = number
  default     = 100
}

variable "db_name" {
  description = "Initial database name."
  type        = string
  default     = "hit_telemetry"
}

variable "db_username" {
  description = "Master username; the password is generated and stored in Secrets Manager by RDS."
  type        = string
  default     = "hit_admin"
}

variable "db_multi_az" {
  description = "Deploy RDS in Multi-AZ mode."
  type        = bool
  default     = false
}

variable "db_deletion_protection" {
  description = "Protect the RDS instance from accidental deletion."
  type        = bool
  default     = true
}

variable "workload_principal_services" {
  description = "AWS service principals allowed to assume the API and worker roles."
  type        = list(string)
  default     = ["ecs-tasks.amazonaws.com"]
}

variable "cognito_domain_prefix" {
  description = "Globally unique prefix of the Cognito hosted sign-in domain (<prefix>.auth.<region>.amazoncognito.com)."
  type        = string
  default     = "hit-telemetry"

  validation {
    condition     = can(regex("^[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?$", var.cognito_domain_prefix)) && !strcontains(var.cognito_domain_prefix, "aws") && !strcontains(var.cognito_domain_prefix, "cognito")
    error_message = "Use lowercase letters, digits and hyphens, and avoid the reserved words \"aws\" and \"cognito\"."
  }
}
