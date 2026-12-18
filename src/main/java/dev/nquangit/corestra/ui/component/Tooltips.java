package dev.nquangit.corestra.ui.component;

/**
 * The one limit for tooltip text that can hold user or runtime data (values, bodies, URLs, errors): at most
 * {@link #MAX_CHARS} characters and {@link #MAX_LINES} lines, lines wrapped at {@link #LINE_CHARS} characters
 * (long tokens such as JWTs are cut), the rest replaced by "… (N more chars)". Lines are {@code \n}-separated,
 * which Burp's tooltips and {@link MultiLineToolTip} show as separate lines.
 */
public final class Tooltips {
    public static final int MAX_CHARS = 400;
    public static final int MAX_LINES = 12;
    public static final int LINE_CHARS = 120;

    private Tooltips() {
    }

    /** {@code text} capped for display; null stays null, short single lines are returned unchanged. */
    public static String text(String text) {
        if (text == null || (text.length() <= LINE_CHARS && text.indexOf('\n') < 0 && text.indexOf('\r') < 0)) return text;
        String[] source = text.split("\\R", -1);
        StringBuilder out = new StringBuilder();
        int lines = 0, used = 0, total = 0;
        for (String line : source) total += line.length();
        outer:
        for (String line : source) {
            int start = 0;
            do {
                if (lines == MAX_LINES || used >= MAX_CHARS) break outer;
                int end = Math.min(line.length(), start + LINE_CHARS);
                if (end < line.length()) {
                    int space = line.lastIndexOf(' ', end);
                    if (space > start + LINE_CHARS / 2) end = space + 1; // break at a word when one is close
                }
                end = Math.min(end, start + MAX_CHARS - used);
                if (lines > 0) out.append('\n');
                out.append(line, start, end);
                used += end - start;
                lines++;
                start = end;
            } while (start < line.length());
        }
        int rest = total - used;
        if (rest > 0) out.append(lines >= MAX_LINES ? "\n" : "").append("… (").append(rest).append(" more chars)");
        return out.toString();
    }
}
