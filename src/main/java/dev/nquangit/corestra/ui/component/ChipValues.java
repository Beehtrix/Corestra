package dev.nquangit.corestra.ui.component;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/** Parsing and normalising rules of {@link ChipField} values (Swing-free). */
public final class ChipValues {
    private static final Pattern COMMA = Pattern.compile("[,;\\r\\n]+");
    private static final Pattern COMMA_OR_SPACE = Pattern.compile("[,;\\s]+");

    private ChipValues() {
    }

    /** How chip text is cased. */
    public enum Case {
        /** Keep as typed; duplicates are exact matches. */
        KEEP,
        /** Upper-case (HTTP methods, tool names). */
        UPPER,
        /** Lower-case (header names). */
        LOWER
    }

    /**
     * Splits typed or pasted text into chip values: commas, semicolons and line breaks always separate,
     * whitespace too when {@code splitOnWhitespace}. Blank pieces are dropped; pieces are trimmed.
     */
    public static List<String> split(String text, boolean splitOnWhitespace) {
        List<String> out = new ArrayList<>();
        if (text == null) return out;
        for (String piece : (splitOnWhitespace ? COMMA_OR_SPACE : COMMA).split(text)) {
            String value = piece.strip();
            if (!value.isEmpty()) out.add(value);
        }
        return out;
    }

    /** Trims, applies the case policy, drops blanks and duplicates (first occurrence wins, order kept). */
    public static List<String> normalize(Collection<String> values, Case casing) {
        Set<String> out = new LinkedHashSet<>();
        if (values != null) {
            for (String v : values) {
                String n = normalize(v, casing);
                if (!n.isEmpty()) out.add(n);
            }
        }
        return List.copyOf(out);
    }

    /** One value: trimmed and cased ({@code ""} for {@code null}). */
    public static String normalize(String value, Case casing) {
        String v = value == null ? "" : value.strip();
        return switch (casing) {
            case UPPER -> v.toUpperCase(Locale.ROOT);
            case LOWER -> v.toLowerCase(Locale.ROOT);
            case KEEP -> v;
        };
    }

    /** {@code existing} plus the chips parsed from {@code text}, normalised. */
    public static List<String> add(List<String> existing, String text, Case casing, boolean splitOnWhitespace) {
        List<String> all = new ArrayList<>(existing);
        all.addAll(split(text, splitOnWhitespace));
        return normalize(all, casing);
    }

    /**
     * Toggle mode: the selected values in option order, followed by selected values that are not options
     * (kept so stored data is never dropped).
     */
    public static List<String> ordered(List<String> options, Collection<String> selected, Case casing) {
        List<String> chosen = normalize(selected, casing);
        List<String> out = new ArrayList<>();
        for (String option : normalize(options, casing)) if (chosen.contains(option)) out.add(option);
        for (String value : chosen) if (!out.contains(value)) out.add(value);
        return List.copyOf(out);
    }
}
