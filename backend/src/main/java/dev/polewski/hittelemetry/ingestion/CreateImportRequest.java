package dev.polewski.hittelemetry.ingestion;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

record CreateImportRequest(
        @NotBlank
        @Size(max = 255)
        @Pattern(regexp = "(?i)^[^/\\\\]+\\.csv$", message = "must be a .csv file name without path separators")
        String filename) {}
