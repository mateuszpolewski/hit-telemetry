package dev.polewski.hittelemetry.ingestion;

import java.net.URI;
import java.time.Instant;
import java.util.Map;

/**
 * Instructions for the browser's direct-to-S3 upload: send {@code method} to {@code uploadUrl} with
 * exactly {@code uploadHeaders} (they are part of the signature) before {@code expiresAt}.
 */
record CreateImportResponse(
        ImportJobResponse job,
        URI uploadUrl,
        String method,
        Map<String, String> uploadHeaders,
        Instant expiresAt) {}
