package dev.polewski.hittelemetry.ingestion.csv;

import com.opencsv.CSVReader;
import com.opencsv.exceptions.CsvException;
import dev.polewski.hittelemetry.analytics.NewWorkoutSet;
import java.io.IOException;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;

/**
 * Parses workout-history CSV exports into {@link NewWorkoutSet}s. Columns are matched by
 * case/punctuation-insensitive header aliases, so exports from common tracking apps (Strong, Hevy,
 * FitNotes) and the canonical HIT Telemetry format are all accepted. A per-row weight unit column
 * (FitNotes' {@code Weight Unit}) overrides the unit of the generic weight column. The source app is recognized
 * from the header too ({@link SourceFormat}). Any malformed row fails the whole file: imports are all-or-nothing.
 */
public final class WorkoutCsvParser {

    enum Column {
        DATE("date", "starttime", "workoutdate", "sessiondate"),
        EXERCISE("exercise", "exercisename", "exercisetitle"),
        WEIGHT_KG("weight", "weightkg"),
        WEIGHT_LBS("weightlbs", "weightlb"),
        WEIGHT_UNIT("weightunit", "unit"),
        REPS("reps", "repetitions"),
        TUT_SECONDS("tut", "tutseconds", "timeundertension", "seconds", "durationseconds"),
        REACHED_FAILURE("failure", "reachedfailure", "tofailure"),
        NOTES("notes", "setnotes", "exercisenotes");

        private final Set<String> aliases;

        Column(String... aliases) {
            this.aliases = Set.of(aliases);
        }
    }

    static final BigDecimal MAX_WEIGHT_KG = BigDecimal.valueOf(2000);
    static final int MAX_REPS = 1000;
    static final int MAX_TUT_SECONDS = 3600;
    static final int MAX_EXERCISE_NAME_LENGTH = 120;
    private static final BigDecimal KG_PER_LB = new BigDecimal("0.45359237");

    private static final List<Function<String, LocalDate>> DATE_PARSERS = List.of(
            value -> LocalDate.parse(value, DateTimeFormatter.ISO_LOCAL_DATE),
            value -> LocalDateTime.parse(value, DateTimeFormatter.ISO_LOCAL_DATE_TIME).toLocalDate(),
            value -> LocalDateTime.parse(value, DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm[:ss]")).toLocalDate(),
            value -> OffsetDateTime.parse(value, DateTimeFormatter.ISO_OFFSET_DATE_TIME).toLocalDate(),
            value -> LocalDateTime.parse(value, DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm", Locale.ENGLISH))
                    .toLocalDate(),
            value -> LocalDate.parse(value, DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)),
            value -> LocalDate.parse(value, DateTimeFormatter.ofPattern("dd.MM.yyyy")));

    public ParsedWorkoutLog parse(Reader source) {
        try (var reader = new CSVReader(source)) {
            var header = reader.readNext();
            if (header == null) {
                throw new CsvImportException("File is empty");
            }
            var columns = resolveColumns(header);
            var format = SourceFormat.detect(Arrays.stream(header)
                    .map(WorkoutCsvParser::normalizeHeader)
                    .collect(Collectors.toSet()));
            var setCounters = new HashMap<String, Integer>();
            var sets = new ArrayList<NewWorkoutSet>();
            int totalRows = 0;

            String[] row;
            while ((row = reader.readNext()) != null) {
                if (isBlank(row)) {
                    continue;
                }
                totalRows++;
                var line = reader.getLinesRead();
                var set = parseRow(new Row(row, columns, line), setCounters);
                if (set != null) {
                    sets.add(set);
                }
            }
            return new ParsedWorkoutLog(format, totalRows, sets);
        } catch (CsvException e) {
            throw new CsvImportException("Malformed CSV at line %d".formatted(e.getLineNumber()), e);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static Map<Column, Integer> resolveColumns(String[] header) {
        var columns = new EnumMap<Column, Integer>(Column.class);
        for (int i = 0; i < header.length; i++) {
            var key = normalizeHeader(header[i]);
            for (var column : Column.values()) {
                if (column.aliases.contains(key)) {
                    columns.putIfAbsent(column, i);
                }
            }
        }
        var missing = new ArrayList<String>();
        for (var required : List.of(Column.DATE, Column.EXERCISE, Column.REPS)) {
            if (!columns.containsKey(required)) {
                missing.add(required.name().toLowerCase(Locale.ROOT));
            }
        }
        if (!columns.containsKey(Column.WEIGHT_KG) && !columns.containsKey(Column.WEIGHT_LBS)) {
            missing.add("weight_kg");
        }
        if (!missing.isEmpty()) {
            throw new CsvImportException("Missing required column(s): " + String.join(", ", missing)
                    + ". Found: " + Arrays.stream(header).map(String::strip).collect(Collectors.joining(", ")));
        }
        return columns;
    }

    private static @Nullable NewWorkoutSet parseRow(Row row, Map<String, Integer> setCounters) {
        var repsValue = row.get(Column.REPS);
        if (repsValue == null) {
            return null;
        }
        var rawExercise = row.require(Column.EXERCISE);
        var displayName = ExerciseNameNormalizer.displayName(rawExercise);
        var normalizedName = ExerciseNameNormalizer.normalize(rawExercise);
        if (normalizedName.isEmpty()) {
            throw row.error("exercise name '%s' has no letters or digits".formatted(rawExercise));
        }
        if (displayName.length() > MAX_EXERCISE_NAME_LENGTH) {
            throw row.error("exercise name exceeds %d characters".formatted(MAX_EXERCISE_NAME_LENGTH));
        }

        var sessionDate = parseDate(row);
        var reps = row.wholeNumber(Column.REPS, repsValue, 0, MAX_REPS);
        var weightKg = parseWeightKg(row);
        var tutValue = row.get(Column.TUT_SECONDS);
        var tutSeconds = tutValue == null ? null : row.wholeNumber(Column.TUT_SECONDS, tutValue, 0, MAX_TUT_SECONDS);
        if (tutSeconds != null && tutSeconds == 0) {
            tutSeconds = null;
        }
        var reachedFailure = parseFailure(row);
        var setOrder = setCounters.merge(sessionDate + "|" + normalizedName, 1, Integer::sum);

        return new NewWorkoutSet(sessionDate, displayName, normalizedName, weightKg, reps, tutSeconds,
                reachedFailure, setOrder, row.get(Column.NOTES),
                RowHasher.hash(sessionDate, normalizedName, setOrder, weightKg, reps, tutSeconds));
    }

    private static LocalDate parseDate(Row row) {
        var value = row.require(Column.DATE);
        for (var parser : DATE_PARSERS) {
            try {
                return parser.apply(value);
            } catch (DateTimeParseException ignored) {
                // try the next supported format
            }
        }
        throw row.error("unrecognised date '%s'".formatted(value));
    }

    private static BigDecimal parseWeightKg(Row row) {
        var kg = row.get(Column.WEIGHT_KG);
        var lbs = row.get(Column.WEIGHT_LBS);
        BigDecimal weight;
        if (kg != null) {
            weight = row.decimal(Column.WEIGHT_KG, kg);
            if (isPounds(row)) {
                weight = weight.multiply(KG_PER_LB);
            }
        } else if (lbs != null) {
            weight = row.decimal(Column.WEIGHT_LBS, lbs).multiply(KG_PER_LB);
        } else {
            weight = BigDecimal.ZERO;
        }
        weight = weight.setScale(2, RoundingMode.HALF_UP);
        if (weight.signum() < 0 || weight.compareTo(MAX_WEIGHT_KG) > 0) {
            throw row.error("weight must be between 0 and %s kg".formatted(MAX_WEIGHT_KG));
        }
        return weight;
    }

    private static boolean isPounds(Row row) {
        var unit = row.get(Column.WEIGHT_UNIT);
        if (unit == null) {
            return false;
        }
        return switch (unit.toLowerCase(Locale.ROOT)) {
            case "kg", "kgs", "kilogram", "kilograms" -> false;
            case "lb", "lbs", "pound", "pounds" -> true;
            default -> throw row.error("weight unit must be kg or lbs, got '%s'".formatted(unit));
        };
    }

    private static boolean parseFailure(Row row) {
        var value = row.get(Column.REACHED_FAILURE);
        if (value == null) {
            return true;
        }
        return switch (value.toLowerCase(Locale.ROOT)) {
            case "true", "yes", "y", "1" -> true;
            case "false", "no", "n", "0" -> false;
            default -> throw row.error("failure flag must be true/false, got '%s'".formatted(value));
        };
    }

    private static String normalizeHeader(String header) {
        return header.replace("﻿", "").toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
    }

    private static boolean isBlank(String[] row) {
        return Arrays.stream(row).allMatch(String::isBlank);
    }

    private record Row(String[] values, Map<Column, Integer> columns, long line) {

        @Nullable String get(Column column) {
            var index = columns.get(column);
            if (index == null || index >= values.length) {
                return null;
            }
            var value = values[index].strip();
            return value.isEmpty() ? null : value;
        }

        String require(Column column) {
            var value = get(column);
            if (value == null) {
                throw error(column.name().toLowerCase(Locale.ROOT) + " is required");
            }
            return value;
        }

        BigDecimal decimal(Column column, String value) {
            try {
                return new BigDecimal(value.indexOf('.') < 0 ? value.replace(',', '.') : value);
            } catch (NumberFormatException e) {
                throw error("%s '%s' is not a number".formatted(column.name().toLowerCase(Locale.ROOT), value));
            }
        }

        int wholeNumber(Column column, String value, int min, int max) {
            var name = column.name().toLowerCase(Locale.ROOT);
            int number;
            try {
                number = decimal(column, value).intValueExact();
            } catch (ArithmeticException e) {
                throw error("%s '%s' must be a whole number".formatted(name, value));
            }
            if (number < min || number > max) {
                throw error("%s must be between %d and %d".formatted(name, min, max));
            }
            return number;
        }

        CsvImportException error(String message) {
            return CsvImportException.atLine(line, message);
        }
    }
}
