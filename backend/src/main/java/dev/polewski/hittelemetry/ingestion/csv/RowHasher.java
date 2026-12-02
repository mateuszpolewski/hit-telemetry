package dev.polewski.hittelemetry.ingestion.csv;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDate;
import java.util.HexFormat;
import org.jspecify.annotations.Nullable;

/**
 * Deterministic SHA-256 identity of an imported set. Only performance-defining fields participate,
 * so cosmetic differences (exercise casing, notes, failure flag, trailing zeros) never create
 * duplicates when the same history is re-imported.
 */
public final class RowHasher {

    private static final String VERSION = "v1";

    private RowHasher() {}

    public static String hash(LocalDate sessionDate, String normalizedExercise, int setOrder, BigDecimal weightKg,
            int reps, @Nullable Integer tutSeconds) {
        var canonical = String.join("|",
                VERSION,
                sessionDate.toString(),
                normalizedExercise,
                Integer.toString(setOrder),
                weightKg.signum() == 0 ? "0" : weightKg.stripTrailingZeros().toPlainString(),
                Integer.toString(reps),
                tutSeconds == null ? "" : tutSeconds.toString());
        return HexFormat.of().formatHex(sha256().digest(canonical.getBytes(StandardCharsets.UTF_8)));
    }

    private static MessageDigest sha256() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is required by every Java platform", e);
        }
    }
}
