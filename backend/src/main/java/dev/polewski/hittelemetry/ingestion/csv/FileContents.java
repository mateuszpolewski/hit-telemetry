package dev.polewski.hittelemetry.ingestion.csv;

import java.time.LocalDate;
import org.jspecify.annotations.Nullable;

/**
 * What an imported file held, so an import can be recognized by its contents.
 *
 * @param firstSession earliest workout among the importable sets; null when the file had none
 * @param lastSession latest workout among the importable sets; null when the file had none
 */
public record FileContents(SourceFormat format, @Nullable LocalDate firstSession, @Nullable LocalDate lastSession) {}
