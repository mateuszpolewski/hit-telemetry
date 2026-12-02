package dev.polewski.hittelemetry.ingestion.csv;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class ExerciseNameNormalizerTest {

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        "Leg Press (Machine)       | leg-press-machine",
        "  leg  press – machine    | leg-press-machine",
        "LEG-PRESS MACHINE         | leg-press-machine",
        "Pullover (Nautilus®)      | pullover-nautilus",
        "Wyciskanie żołnierskie    | wyciskanie-zolnierskie",
        "WYCISKANIE ŻOŁNIERSKIE    | wyciskanie-zolnierskie",
        "Øvelse Straße             | ovelse-strasse",
        "Curl 21s                  | curl-21s",
        "Café Crunch               | cafe-crunch"
    })
    void normalizesToHyphenatedAsciiKey(String raw, String expected) {
        assertThat(ExerciseNameNormalizer.normalize(raw)).isEqualTo(expected);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {"'***'", "'  '"})
    void yieldsEmptyKeyWithoutAlphanumerics(String raw) {
        assertThat(ExerciseNameNormalizer.normalize(raw)).isEmpty();
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {"'  Leg   Press  (Machine) ' | Leg Press (Machine)"})
    void displayNameCollapsesWhitespaceAndKeepsCasing(String raw, String expected) {
        assertThat(ExerciseNameNormalizer.displayName(raw)).isEqualTo(expected);
    }
}
