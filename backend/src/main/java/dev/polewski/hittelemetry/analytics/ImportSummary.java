package dev.polewski.hittelemetry.analytics;

/** Outcome of importing a batch of sets: newly stored rows vs. rows already present (same row hash). */
public record ImportSummary(int inserted, int duplicates) {}
