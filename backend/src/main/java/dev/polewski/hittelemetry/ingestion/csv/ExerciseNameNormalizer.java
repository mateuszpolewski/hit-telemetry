package dev.polewski.hittelemetry.ingestion.csv;

import java.text.Normalizer;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Canonical exercise keys so that {@code "Leg Press (Machine)"}, {@code "leg  press – machine"} and
 * {@code "LEG-PRESS MACHINE"} map to the same exercise: {@code leg-press-machine}.
 */
public final class ExerciseNameNormalizer {

    private static final Pattern DIACRITICS = Pattern.compile("\\p{M}+");
    private static final Pattern NON_ALPHANUMERIC = Pattern.compile("[^a-z0-9]+");
    private static final Pattern WHITESPACE = Pattern.compile("\\s+");

    /** Letters with no Unicode decomposition, so stripping combining marks cannot reach ASCII. */
    private static final Map<Character, String> TRANSLITERATIONS = Map.of(
            'ł', "l", 'ø', "o", 'đ', "d", 'ß', "ss", 'æ', "ae", 'œ', "oe", 'þ', "th", 'ı', "i");

    private ExerciseNameNormalizer() {}

    /** Machine key: ASCII lowercase words joined by single hyphens. */
    public static String normalize(String name) {
        var decomposed = Normalizer.normalize(name.toLowerCase(Locale.ROOT), Normalizer.Form.NFKD);
        var withoutMarks = DIACRITICS.matcher(decomposed).replaceAll("");
        var hyphenated = NON_ALPHANUMERIC.matcher(transliterate(withoutMarks)).replaceAll("-");
        return trimHyphens(hyphenated);
    }

    private static String transliterate(String value) {
        var result = new StringBuilder(value.length());
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            result.append(TRANSLITERATIONS.getOrDefault(c, String.valueOf(c)));
        }
        return result.toString();
    }

    /** Human label: trimmed, internal whitespace collapsed, original casing preserved. */
    public static String displayName(String name) {
        return WHITESPACE.matcher(name.strip()).replaceAll(" ");
    }

    private static String trimHyphens(String value) {
        int start = 0;
        int end = value.length();
        while (start < end && value.charAt(start) == '-') {
            start++;
        }
        while (end > start && value.charAt(end - 1) == '-') {
            end--;
        }
        return value.substring(start, end);
    }
}
