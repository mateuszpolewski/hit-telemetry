package dev.polewski.hittelemetry.analytics.copies;

import jakarta.validation.constraints.Min;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * @param minRun how many identical sessions in a row (the original plus its copies) make a run worth
 *     suggesting. Repeating a set exactly is normal in HIT, so this is deliberately high.
 */
@Validated
@ConfigurationProperties("hit.analytics.copy-suggestions")
public record CopySuggestionProperties(@Min(2) int minRun) {}
