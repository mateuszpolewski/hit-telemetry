#!/bin/bash
set -euo pipefail

REGION="${AWS_DEFAULT_REGION:-eu-central-1}"
BUCKET="hit-telemetry-imports"
QUEUE="hit-telemetry-import-queue"
DLQ="hit-telemetry-import-dlq"

echo "[hit-telemetry] Creating S3 bucket ${BUCKET}"
awslocal s3api create-bucket \
  --bucket "${BUCKET}" \
  --region "${REGION}" \
  --create-bucket-configuration LocationConstraint="${REGION}"

awslocal s3api put-public-access-block \
  --bucket "${BUCKET}" \
  --public-access-block-configuration \
  BlockPublicAcls=true,IgnorePublicAcls=true,BlockPublicPolicy=true,RestrictPublicBuckets=true

awslocal s3api put-bucket-cors --bucket "${BUCKET}" --cors-configuration '{
  "CORSRules": [{
    "AllowedOrigins": ["http://localhost:4200"],
    "AllowedMethods": ["PUT", "GET", "HEAD"],
    "AllowedHeaders": ["*"],
    "ExposeHeaders": ["ETag"],
    "MaxAgeSeconds": 3000
  }]
}'

awslocal s3api put-bucket-lifecycle-configuration --bucket "${BUCKET}" --lifecycle-configuration '{
  "Rules": [{
    "ID": "expire-raw-csv-imports",
    "Status": "Enabled",
    "Filter": {"Prefix": ""},
    "Expiration": {"Days": 30}
  }]
}'

echo "[hit-telemetry] Creating SQS DLQ ${DLQ}"
DLQ_URL=$(awslocal sqs create-queue --queue-name "${DLQ}" \
  --attributes MessageRetentionPeriod=1209600 \
  --query QueueUrl --output text)
DLQ_ARN=$(awslocal sqs get-queue-attributes --queue-url "${DLQ_URL}" \
  --attribute-names QueueArn --query Attributes.QueueArn --output text)

echo "[hit-telemetry] Creating SQS queue ${QUEUE} (redrive -> ${DLQ}, maxReceiveCount=3)"
QUEUE_URL=$(awslocal sqs create-queue --queue-name "${QUEUE}" \
  --attributes "{
    \"VisibilityTimeout\": \"120\",
    \"RedrivePolicy\": \"{\\\"deadLetterTargetArn\\\":\\\"${DLQ_ARN}\\\",\\\"maxReceiveCount\\\":\\\"3\\\"}\"
  }" \
  --query QueueUrl --output text)
QUEUE_ARN=$(awslocal sqs get-queue-attributes --queue-url "${QUEUE_URL}" \
  --attribute-names QueueArn --query Attributes.QueueArn --output text)

awslocal sqs set-queue-attributes --queue-url "${QUEUE_URL}" --attributes "{
  \"Policy\": \"{\\\"Version\\\":\\\"2012-10-17\\\",\\\"Statement\\\":[{\\\"Effect\\\":\\\"Allow\\\",\\\"Principal\\\":{\\\"Service\\\":\\\"s3.amazonaws.com\\\"},\\\"Action\\\":\\\"sqs:SendMessage\\\",\\\"Resource\\\":\\\"${QUEUE_ARN}\\\",\\\"Condition\\\":{\\\"ArnEquals\\\":{\\\"aws:SourceArn\\\":\\\"arn:aws:s3:::${BUCKET}\\\"}}}]}\"
}"

echo "[hit-telemetry] Wiring s3:ObjectCreated:* on ${BUCKET} -> ${QUEUE}"
awslocal s3api put-bucket-notification-configuration --bucket "${BUCKET}" \
  --notification-configuration "{
    \"QueueConfigurations\": [{
      \"Id\": \"csv-import-created\",
      \"QueueArn\": \"${QUEUE_ARN}\",
      \"Events\": [\"s3:ObjectCreated:*\"],
      \"Filter\": {\"Key\": {\"FilterRules\": [{\"Name\": \"prefix\", \"Value\": \"imports/\"}]}}
    }]
  }"

echo "[hit-telemetry] LocalStack resources ready"
