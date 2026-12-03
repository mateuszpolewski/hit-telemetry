output "imports_bucket_name" {
  description = "S3 bucket receiving raw CSV imports."
  value       = aws_s3_bucket.imports.bucket
}

output "imports_bucket_arn" {
  description = "ARN of the imports bucket."
  value       = aws_s3_bucket.imports.arn
}

output "import_queue_url" {
  description = "URL of the import SQS queue."
  value       = aws_sqs_queue.import.id
}

output "import_queue_arn" {
  description = "ARN of the import SQS queue."
  value       = aws_sqs_queue.import.arn
}

output "import_dlq_url" {
  description = "URL of the import dead-letter queue."
  value       = aws_sqs_queue.import_dlq.id
}

output "db_endpoint" {
  description = "PostgreSQL connection endpoint (host:port)."
  value       = aws_db_instance.main.endpoint
}

output "db_security_group_id" {
  description = "Security group attached to the RDS instance."
  value       = aws_security_group.db.id
}

output "db_master_secret_arn" {
  description = "Secrets Manager ARN holding the RDS master credentials."
  value       = aws_db_instance.main.master_user_secret[0].secret_arn
}

output "api_role_arn" {
  description = "IAM role for the REST API workload."
  value       = aws_iam_role.api.arn
}

output "worker_role_arn" {
  description = "IAM role for the SQS import worker."
  value       = aws_iam_role.worker.arn
}

output "jwt_issuer_uri" {
  description = "Token issuer for the backend's JWT_ISSUER_URI."
  value       = "https://${aws_cognito_user_pool.main.endpoint}"
}

output "frontend_auth_config" {
  description = "The \"auth\" entry of the deployed frontend's config.json."
  value = {
    authority  = "https://${aws_cognito_user_pool.main.endpoint}"
    clientId   = aws_cognito_user_pool_client.web.id
    signOutUrl = "https://${aws_cognito_user_pool_domain.main.domain}.auth.${var.aws_region}.amazoncognito.com/logout"
  }
}
