data "aws_iam_policy_document" "workload_assume_role" {
  statement {
    effect  = "Allow"
    actions = ["sts:AssumeRole"]

    principals {
      type        = "Service"
      identifiers = var.workload_principal_services
    }

    condition {
      test     = "StringEquals"
      variable = "aws:SourceAccount"
      values   = [data.aws_caller_identity.current.account_id]
    }
  }
}

locals {
  imports_objects_arn = "${aws_s3_bucket.imports.arn}/${var.imports_key_prefix}*"
}

# API: may only sign pre-signed PUT URLs for new CSV uploads under the imports prefix.
resource "aws_iam_role" "api" {
  name               = "hit-telemetry-api"
  description        = "HIT Telemetry REST API"
  assume_role_policy = data.aws_iam_policy_document.workload_assume_role.json
}

data "aws_iam_policy_document" "api" {
  statement {
    sid       = "PresignImportUploads"
    effect    = "Allow"
    actions   = ["s3:PutObject"]
    resources = [local.imports_objects_arn]
  }
}

resource "aws_iam_role_policy" "api" {
  name   = "hit-telemetry-api-s3-presign"
  role   = aws_iam_role.api.id
  policy = data.aws_iam_policy_document.api.json
}

# Worker: reads uploaded CSVs and consumes import notifications; cannot write to S3.
resource "aws_iam_role" "worker" {
  name               = "hit-telemetry-worker"
  description        = "HIT Telemetry SQS import worker"
  assume_role_policy = data.aws_iam_policy_document.workload_assume_role.json
}

data "aws_iam_policy_document" "worker" {
  statement {
    sid       = "ReadImportObjects"
    effect    = "Allow"
    actions   = ["s3:GetObject"]
    resources = [local.imports_objects_arn]
  }

  statement {
    sid    = "ConsumeImportQueue"
    effect = "Allow"
    actions = [
      "sqs:ReceiveMessage",
      "sqs:DeleteMessage",
      "sqs:ChangeMessageVisibility",
      "sqs:GetQueueUrl",
      "sqs:GetQueueAttributes",
    ]
    resources = [aws_sqs_queue.import.arn]
  }
}

resource "aws_iam_role_policy" "worker" {
  name   = "hit-telemetry-worker-import"
  role   = aws_iam_role.worker.id
  policy = data.aws_iam_policy_document.worker.json
}

# Both workloads read the RDS-managed master credentials secret.
data "aws_iam_policy_document" "db_secret" {
  statement {
    sid       = "ReadDatabaseSecret"
    effect    = "Allow"
    actions   = ["secretsmanager:GetSecretValue"]
    resources = [aws_db_instance.main.master_user_secret[0].secret_arn]
  }
}

resource "aws_iam_role_policy" "api_db_secret" {
  name   = "hit-telemetry-api-db-secret"
  role   = aws_iam_role.api.id
  policy = data.aws_iam_policy_document.db_secret.json
}

resource "aws_iam_role_policy" "worker_db_secret" {
  name   = "hit-telemetry-worker-db-secret"
  role   = aws_iam_role.worker.id
  policy = data.aws_iam_policy_document.db_secret.json
}
