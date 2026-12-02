package dev.polewski.hittelemetry.ingestion.csv;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class RowHasherTest {

    private static final LocalDate DATE = LocalDate.of(2026, 3, 14);

    @Test
    void producesLowercaseSha256Hex() {
        assertThat(RowHasher.hash(DATE, "leg-press", 1, new BigDecimal("140"), 8, 90)).matches("[0-9a-f]{64}");
    }

    @Test
    void isDeterministic() {
        assertThat(RowHasher.hash(DATE, "leg-press", 1, new BigDecimal("140"), 8, 90))
                .isEqualTo(RowHasher.hash(DATE, "leg-press", 1, new BigDecimal("140"), 8, 90));
    }

    @Test
    void ignoresWeightScale() {
        assertThat(RowHasher.hash(DATE, "leg-press", 1, new BigDecimal("140.00"), 8, null))
                .isEqualTo(RowHasher.hash(DATE, "leg-press", 1, new BigDecimal("140"), 8, null));
        assertThat(RowHasher.hash(DATE, "dip", 1, new BigDecimal("0.00"), 12, null))
                .isEqualTo(RowHasher.hash(DATE, "dip", 1, BigDecimal.ZERO, 12, null));
    }

    @Test
    void differsWhenAnyIdentityFieldChanges() {
        var base = RowHasher.hash(DATE, "leg-press", 1, new BigDecimal("140"), 8, 90);

        assertThat(base)
                .isNotEqualTo(RowHasher.hash(DATE.plusDays(1), "leg-press", 1, new BigDecimal("140"), 8, 90))
                .isNotEqualTo(RowHasher.hash(DATE, "chest-press", 1, new BigDecimal("140"), 8, 90))
                .isNotEqualTo(RowHasher.hash(DATE, "leg-press", 2, new BigDecimal("140"), 8, 90))
                .isNotEqualTo(RowHasher.hash(DATE, "leg-press", 1, new BigDecimal("142.5"), 8, 90))
                .isNotEqualTo(RowHasher.hash(DATE, "leg-press", 1, new BigDecimal("140"), 9, 90))
                .isNotEqualTo(RowHasher.hash(DATE, "leg-press", 1, new BigDecimal("140"), 8, null));
    }
}
