package dev.nquangit.corestra.ui.component;

import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

/**
 * Compiles and tests a user-typed Java regex for {@link RegexField}/{@link RegexTester} without ever throwing,
 * and with a step budget so a catastrophic pattern cannot freeze the EDT.
 */
public final class RegexEval {
    /** Character reads allowed per sample before the test gives up. */
    static final int BUDGET = 2_000_000;

    private RegexEval() {
    }

    /** {@code find} (anywhere in the line, the default) or {@code matches} (whole line). */
    public enum Mode { FIND, MATCHES }

    /** A compiled pattern, or the syntax error. */
    public record Compiled(Pattern pattern, String error) {
        public boolean ok() {
            return pattern != null;
        }
    }

    /** Outcome for one sample: matched span ({@code -1} when none) or {@code timedOut}. */
    public record Result(boolean matched, int start, int end, boolean timedOut) {
        static final Result NONE = new Result(false, -1, -1, false);
        static final Result TIMEOUT = new Result(false, -1, -1, true);
    }

    /** Compiles {@code regex} (inline flags such as {@code (?i)} work); a blank pattern is an error. */
    public static Compiled compile(String regex) {
        if (regex == null || regex.isEmpty()) return new Compiled(null, "Empty pattern");
        try {
            return new Compiled(Pattern.compile(regex), null);
        } catch (PatternSyntaxException e) {
            String where = e.getIndex() >= 0 ? " (at position " + e.getIndex() + ")" : "";
            return new Compiled(null, e.getDescription() + where);
        } catch (RuntimeException | StackOverflowError e) {
            return new Compiled(null, "Invalid pattern");
        }
    }

    /** Tests one sample. */
    public static Result test(Pattern pattern, String sample, Mode mode) {
        if (pattern == null || sample == null) return Result.NONE;
        try {
            Matcher m = pattern.matcher(new Budgeted(sample, BUDGET));
            boolean hit = mode == Mode.MATCHES ? m.matches() : m.find();
            return hit ? new Result(true, m.start(), m.end(), false) : Result.NONE;
        } catch (Budgeted.Exhausted | StackOverflowError e) {
            return Result.TIMEOUT;
        }
    }

    /** A char sequence that throws after {@code budget} reads (regex engines read through {@code charAt}). */
    private static final class Budgeted implements CharSequence {
        private final String text;
        private final int[] left;

        Budgeted(String text, int budget) {
            this(text, new int[]{budget});
        }

        private Budgeted(String text, int[] left) {
            this.text = text;
            this.left = left;
        }

        @Override
        public char charAt(int index) {
            if (--left[0] < 0) throw new Exhausted();
            return text.charAt(index);
        }

        @Override
        public int length() {
            return text.length();
        }

        @Override
        public CharSequence subSequence(int start, int end) {
            return new Budgeted(text.substring(start, end), left);
        }

        @Override
        public String toString() {
            return text;
        }

        static final class Exhausted extends RuntimeException {
            Exhausted() {
                super(null, null, false, false);
            }
        }
    }
}
