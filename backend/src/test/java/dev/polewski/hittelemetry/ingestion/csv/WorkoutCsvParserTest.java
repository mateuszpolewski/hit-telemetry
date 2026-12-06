package dev.polewski.hittelemetry.ingestion.csv;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.polewski.hittelemetry.analytics.NewWorkoutSet;
import java.io.StringReader;
import java.math.BigDecimal;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class WorkoutCsvParserTest {

    private final WorkoutCsvParser parser = new WorkoutCsvParser();

    private ParsedWorkoutLog parse(String csv) {
        return parser.parse(new StringReader(csv));
    }

    @Test
    void parsesCanonicalFormat() {
        var log = parse("""
                date,exercise,weight_kg,reps,tut_seconds,reached_failure,notes
                2026-03-14,Leg Press (Machine),140,8,95,true,"Slow eccentric, 4s"
                2026-03-14,Pullover,60.5,10,,false,
                """);

        assertThat(log.format()).isEqualTo(SourceFormat.HIT_TELEMETRY);
        assertThat(log.totalRows()).isEqualTo(2);
        assertThat(log.sets()).hasSize(2);
        var legPress = log.sets().getFirst();
        assertThat(legPress.sessionDate()).isEqualTo(LocalDate.of(2026, 3, 14));
        assertThat(legPress.exerciseDisplayName()).isEqualTo("Leg Press (Machine)");
        assertThat(legPress.exerciseNormalizedName()).isEqualTo("leg-press-machine");
        assertThat(legPress.weightKg()).isEqualByComparingTo("140");
        assertThat(legPress.reps()).isEqualTo(8);
        assertThat(legPress.tutSeconds()).isEqualTo(95);
        assertThat(legPress.reachedFailure()).isTrue();
        assertThat(legPress.setOrder()).isEqualTo(1);
        assertThat(legPress.notes()).isEqualTo("Slow eccentric, 4s");
        assertThat(legPress.rowHash()).matches("[0-9a-f]{64}");

        var pullover = log.sets().get(1);
        assertThat(pullover.tutSeconds()).isNull();
        assertThat(pullover.reachedFailure()).isFalse();
        assertThat(pullover.notes()).isNull();
    }

    @Test
    void parsesStrongStyleExport() {
        var log = parse("""
                Date,Workout Name,Duration,Exercise Name,Set Order,Weight,Reps,Distance,Seconds,Notes,Workout Notes,RPE
                2026-03-14 18:30:00,HIT A,40m,Leg Press (Machine),1,140,8,0,0,,,
                2026-03-14 18:30:00,HIT A,40m,Treadmill,1,0,,1.5,600,,,
                """);

        assertThat(log.totalRows()).isEqualTo(2);
        assertThat(log.sets()).singleElement().satisfies(set -> {
            assertThat(set.exerciseNormalizedName()).isEqualTo("leg-press-machine");
            assertThat(set.tutSeconds()).as("zero seconds means not recorded").isNull();
        });
    }

    @Test
    void parsesHevyStyleExport() {
        var log = parse("""
                "title","start_time","end_time","description","exercise_title","superset_id","exercise_notes","set_index","set_type","weight_kg","reps","distance_km","duration_seconds","rpe"
                "HIT B","14 Mar 2026, 18:30","14 Mar 2026, 19:05","","Chest Press (Machine)","","to failure","0","normal","82.5","7","","",""
                """);

        assertThat(log.sets()).singleElement().satisfies(set -> {
            assertThat(set.sessionDate()).isEqualTo(LocalDate.of(2026, 3, 14));
            assertThat(set.weightKg()).isEqualByComparingTo("82.5");
            assertThat(set.notes()).isEqualTo("to failure");
        });
    }

    @Test
    void convertsPoundsToKilograms() {
        var log = parse("""
                date,exercise,weight_lbs,reps
                2026-03-14,Leg Press,300,8
                """);

        assertThat(log.sets().getFirst().weightKg()).isEqualByComparingTo(new BigDecimal("136.08"));
    }

    @Test
    void parsesFitNotesExportHonouringPerRowWeightUnit() {
        var log = parse("""
                Date,Exercise,Category,Weight,Weight Unit,Reps,Distance,Distance Unit,Time
                2026-03-14,Leg Press,Legs,140.0,kgs,8,,,
                2026-03-14,Rack Pull,Back,300.0,lbs,6,,,
                2026-03-14,Crunch,Abs,0.0,kgs,12,,,
                """);

        assertThat(log.totalRows()).isEqualTo(3);
        assertThat(log.sets()).extracting(NewWorkoutSet::weightKg)
                .usingElementComparator(BigDecimal::compareTo)
                .containsExactly(new BigDecimal("140"), new BigDecimal("136.08"), BigDecimal.ZERO);
        assertThat(log.sets()).extracting(NewWorkoutSet::tutSeconds).containsOnlyNulls();
    }

    @Test
    void rejectsUnknownWeightUnit() {
        assertThatThrownBy(() -> parse("""
                Date,Exercise,Weight,Weight Unit,Reps
                2026-03-14,Leg Press,140,stone,8
                """))
                .isInstanceOf(CsvImportException.class)
                .hasMessage("Line 2: weight unit must be kg or lbs, got 'stone'");
    }

    @Test
    void numbersSetsPerExerciseAndDayInFileOrder() {
        var log = parse("""
                date,exercise,weight_kg,reps
                2026-03-14,Leg Press,140,8
                2026-03-14,Pullover,60,10
                2026-03-14,leg press,120,6
                2026-03-15,Leg Press,140,9
                """);

        assertThat(log.sets()).extracting(NewWorkoutSet::setOrder).containsExactly(1, 1, 2, 1);
    }

    @Test
    void identicalRowsOnSameDayGetDistinctHashes() {
        var log = parse("""
                date,exercise,weight_kg,reps
                2026-03-14,Leg Press,140,8
                2026-03-14,Leg Press,140,8
                """);

        assertThat(log.sets()).extracting(NewWorkoutSet::rowHash).doesNotHaveDuplicates();
    }

    @Test
    void reparsingTheSameFileYieldsTheSameHashes() {
        var csv = """
                date,exercise,weight_kg,reps
                2026-03-14,Leg Press,140,8
                2026-03-14,Leg Press,140,8
                """;

        assertThat(parse(csv).sets()).extracting(NewWorkoutSet::rowHash)
                .containsExactlyElementsOf(parse(csv).sets().stream().map(NewWorkoutSet::rowHash).toList());
    }

    @Test
    void stripsByteOrderMarkAndSkipsBlankLines() {
        var log = parse("﻿Date,Exercise,Weight,Reps\n\n2026-03-14,Leg Press,140,8\n,,,\n");

        assertThat(log.totalRows()).isEqualTo(1);
        assertThat(log.sets()).hasSize(1);
    }

    @Test
    void acceptsCommaDecimalSeparator() {
        var log = parse("date,exercise,weight_kg,reps\n2026-03-14,Leg Press,\"62,5\",8\n");

        assertThat(log.sets().getFirst().weightKg()).isEqualByComparingTo("62.5");
    }

    @Test
    void rejectsMissingRequiredColumns() {
        assertThatThrownBy(() -> parse("date,exercise,reps\n2026-03-14,Leg Press,8\n"))
                .isInstanceOf(CsvImportException.class)
                .hasMessageContaining("Missing required column(s): weight_kg");
    }

    @Test
    void rejectsEmptyFile() {
        assertThatThrownBy(() -> parse("")).isInstanceOf(CsvImportException.class).hasMessage("File is empty");
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "14/03/2026,Leg Press,140,8|unrecognised date",
        "2026-03-14,Leg Press,heavy,8|is not a number",
        "2026-03-14,Leg Press,140,8.5|must be a whole number",
        "2026-03-14,Leg Press,-5,8|weight must be between",
        "2026-03-14,Leg Press,2500,8|weight must be between",
        "2026-03-14,***,140,8|has no letters or digits",
        "2026-03-14,,140,8|exercise is required"
    })
    void rejectsInvalidRowsWithLineNumber(String rowAndMessage) {
        var parts = rowAndMessage.split("\\|");
        assertThatThrownBy(() -> parse("date,exercise,weight_kg,reps\n2026-03-13,Pullover,60,10\n" + parts[0] + "\n"))
                .isInstanceOf(CsvImportException.class)
                .hasMessageStartingWith("Line 3:")
                .hasMessageContaining(parts[1]);
    }

    @Test
    void recognizesTheExportingAppFromTheHeaderAlone() {
        assertThat(parse("""
                Date,Workout Name,Duration,Exercise Name,Set Order,Weight,Reps,Distance,Seconds,Notes,Workout Notes,RPE
                2026-03-14 18:30:00,HIT A,40m,Leg Press,1,140,8,0,0,,,
                """).format()).isEqualTo(SourceFormat.STRONG);
        assertThat(parse("""
                "title","start_time","exercise_title","set_index","set_type","weight_kg","reps"
                "HIT B","14 Mar 2026, 18:30","Chest Press","0","normal","82.5","7"
                """).format()).isEqualTo(SourceFormat.HEVY);
        assertThat(parse("""
                Date,Exercise,Category,Weight,Weight Unit,Reps,Distance,Distance Unit,Time
                2026-03-14,Leg Press,Legs,140.0,kgs,8,,,
                """).format()).isEqualTo(SourceFormat.FITNOTES);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "Date,Exercise,Weight,Reps",
            "date,exercise,weight_kg,reps,rpe",
            "Date,Exercise,Category,Weight,Reps",
    })
    void callsAFileGenericWhenNoAppIsClearlyRecognized(String header) {
        assertThat(parse(header + "\n").format()).isEqualTo(SourceFormat.GENERIC);
    }

    @Test
    void summarizesTheSpanOfWorkoutsInTheFile() {
        var log = parse("""
                date,exercise,weight_kg,reps
                2026-03-17,Leg Press,142.5,8
                2025-11-02,Leg Press,120,8
                2026-01-09,Pullover,60,10
                """);

        assertThat(log.contents()).isEqualTo(new FileContents(SourceFormat.HIT_TELEMETRY,
                LocalDate.of(2025, 11, 2), LocalDate.of(2026, 3, 17)));
    }

    @Test
    void hasNoSpanWhenNothingWasImportable() {
        var log = parse("""
                Date,Exercise,Category,Weight,Weight Unit,Reps,Distance,Distance Unit,Time
                2026-03-14,Treadmill,Cardio,,,,1.5,km,00:10:00
                """);

        assertThat(log.contents()).isEqualTo(new FileContents(SourceFormat.FITNOTES, null, null));
    }
}
