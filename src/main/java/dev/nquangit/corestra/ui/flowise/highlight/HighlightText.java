package dev.nquangit.corestra.ui.flowise.highlight;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.nquangit.corestra.ui.flowise.highlight.RuleHighlighter.Result;
import dev.nquangit.corestra.ui.flowise.highlight.RuleHighlighter.Span;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * The text the Highlight view shows for a {@link Result}: a JSON body pretty-printed (offsets mapped exactly: only
 * whitespace outside strings changes), phantom text inserted where inject rules add something, and the number of
 * every display line (0 = a phantom line). No Swing.
 */
public final class HighlightText {
    private static final ObjectMapper STRICT = new ObjectMapper().enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS);

    private HighlightText() { }

    /** A span placed in {@link Display#text()}; {@code phantom} = text that is not in the message. */
    public record Placed(Span span, int start, int end, boolean phantom) { }

    /**
     * @param text        what the view shows (LF line ends)
     * @param placed      every located span, in display offsets
     * @param lineNumbers message line number of each display line, 0 for a phantom line
     * @param pretty      whether the body was pretty-printed
     */
    public record Display(String text, List<Placed> placed, int[] lineNumbers, boolean pretty) { }

    /** Builds the display of {@code result}; {@code prettyJson} pretty-prints a body that is valid JSON. */
    public static Display build(Result result, boolean prettyJson) {
        String base = result.text();
        int bodyStart = Math.min(result.bodyStart(), base.length());
        String body = base.substring(bodyStart);
        int[] map = null;
        String text = base;
        if (prettyJson && result.notice() == null && isJson(body)) {
            int[] bodyMap = new int[body.length() + 1];
            String pretty = pretty(body, bodyMap);
            text = base.substring(0, bodyStart) + pretty;
            map = bodyMap;
        }
        final int[] bodyMap = map;
        final int prettyLength = text.length() - bodyStart;

        // 1. spans and insertion points in (pretty) text coordinates
        record Insert(int at, String text, Span span, int phantomStart, int order) { }
        List<Insert> inserts = new ArrayList<>();
        List<int[]> realSpans = new ArrayList<>();
        List<Span> real = new ArrayList<>();
        for (Span span : result.spans()) {
            if (!span.located()) continue;
            if (span.insertion()) {
                int offset = mapInsertion(span.start(), bodyStart, bodyMap, prettyLength);
                if (span.ownLine()) {
                    int lineEnd = text.indexOf('\n', offset);
                    if (lineEnd < 0) lineEnd = text.length();
                    int lineStart = text.lastIndexOf('\n', Math.max(0, lineEnd - 1)) + 1;
                    if (lineEnd == 0) lineStart = 0;
                    String indent = leadingWhitespace(text, lineStart, lineEnd);
                    String lines = span.phantom().replace("\n", "\n" + indent);
                    inserts.add(new Insert(lineEnd, "\n" + indent + lines, span, 1 + indent.length(), inserts.size()));
                } else {
                    inserts.add(new Insert(offset, span.phantom(), span, 0, inserts.size()));
                }
            } else {
                realSpans.add(new int[] {mapStart(span.start(), bodyStart, bodyMap),
                        mapEnd(span.end(), span.start(), bodyStart, bodyMap, prettyLength)});
                real.add(span);
            }
        }
        inserts.sort(Comparator.comparingInt(Insert::at).thenComparingInt(Insert::order));

        // 2. insert phantoms; shift real spans (an insertion at a span's start goes before it, at its end after it)
        StringBuilder out = new StringBuilder(text.length() + 64);
        List<Placed> placed = new ArrayList<>();
        List<int[]> phantomLines = new ArrayList<>(); // [start, end) of inserted own-line regions
        int cursor = 0;
        int[] insertAt = new int[inserts.size()];
        int[] insertLength = new int[inserts.size()];
        for (int i = 0; i < inserts.size(); i++) {
            Insert insert = inserts.get(i);
            out.append(text, cursor, insert.at());
            cursor = insert.at();
            int start = out.length();
            out.append(insert.text());
            placed.add(new Placed(insert.span(), start + insert.phantomStart(), out.length(), true));
            if (insert.span().ownLine()) phantomLines.add(new int[] {start, out.length()});
            insertAt[i] = insert.at();
            insertLength[i] = insert.text().length();
        }
        out.append(text, cursor, text.length());
        for (int i = 0; i < real.size(); i++) {
            int start = realSpans.get(i)[0];
            int end = realSpans.get(i)[1];
            int startShift = 0;
            int endShift = 0;
            for (int j = 0; j < insertAt.length; j++) {
                if (insertAt[j] <= start) startShift += insertLength[j];
                if (insertAt[j] < end || insertAt[j] <= start) endShift += insertLength[j]; // empty span moves with its start
            }
            placed.add(new Placed(real.get(i), start + startShift, Math.max(start + startShift, end + endShift), false));
        }
        placed.sort(Comparator.comparingInt(Placed::start));
        String display = out.toString();
        return new Display(display, List.copyOf(placed), lineNumbers(display, phantomLines), bodyMap != null);
    }

    /** Every case-insensitive occurrence of {@code query} in {@code text} as {@code [start, end)}; none for "". */
    public static List<int[]> find(String text, String query) {
        List<int[]> out = new ArrayList<>();
        if (query == null || query.isEmpty()) return out;
        int length = query.length();
        for (int at = 0; at + length <= text.length(); at++) {
            if (text.regionMatches(true, at, query, 0, length)) {
                out.add(new int[] {at, at + length});
                at += length - 1;
            }
        }
        return out;
    }

    private static int[] lineNumbers(String text, List<int[]> phantomRegions) {
        int lines = 1;
        for (int i = 0; i < text.length(); i++) if (text.charAt(i) == '\n') lines++;
        int[] numbers = new int[lines];
        int line = 0;
        int number = 0;
        int lineStart = 0;
        for (int i = 0; i <= text.length(); i++) {
            if (i == text.length() || text.charAt(i) == '\n') {
                boolean phantom = false;
                for (int[] region : phantomRegions) {
                    if (lineStart > region[0] && lineStart <= region[1]) { phantom = true; break; }
                }
                numbers[line++] = phantom ? 0 : ++number;
                lineStart = i + 1;
            }
        }
        return numbers;
    }

    private static int mapStart(int offset, int bodyStart, int[] bodyMap) {
        return bodyMap == null || offset < bodyStart ? offset : bodyStart + bodyMap[offset - bodyStart];
    }

    private static int mapEnd(int end, int start, int bodyStart, int[] bodyMap, int prettyLength) {
        if (bodyMap == null || end <= bodyStart) return end;
        if (end == start) return mapStart(start, bodyStart, bodyMap);
        return bodyStart + Math.min(bodyMap[end - 1 - bodyStart] + 1, prettyLength); // after the span's last char
    }

    /** An insertion point sits right after the char before it (pretty-printing may add whitespace after that char). */
    private static int mapInsertion(int offset, int bodyStart, int[] bodyMap, int prettyLength) {
        if (bodyMap == null || offset <= bodyStart) return offset;
        return bodyStart + Math.min(bodyMap[offset - 1 - bodyStart] + 1, prettyLength);
    }

    private static String leadingWhitespace(String text, int from, int to) {
        int end = from;
        while (end < to && (text.charAt(end) == ' ' || text.charAt(end) == '\t')) end++;
        return text.substring(from, end);
    }

    static boolean isJson(String body) {
        String trimmed = body.strip();
        if (trimmed.isEmpty() || (trimmed.charAt(0) != '{' && trimmed.charAt(0) != '[')) return false;
        try {
            STRICT.readTree(body);
            return true;
        } catch (Exception invalid) {
            return false;
        }
    }

    /**
     * Pretty-prints valid JSON with two-space indentation. {@code map[i]} receives the output offset of input char
     * {@code i} (whitespace outside strings: the output length when it was dropped); {@code map[length]} = output length.
     */
    static String pretty(String json, int[] map) {
        StringBuilder out = new StringBuilder(json.length() + json.length() / 4);
        int indent = 0;
        boolean inString = false;
        boolean escape = false;
        int n = json.length();
        for (int i = 0; i < n; i++) {
            char c = json.charAt(i);
            if (inString) {
                map[i] = out.length();
                out.append(c);
                if (escape) escape = false;
                else if (c == '\\') escape = true;
                else if (c == '"') inString = false;
                continue;
            }
            if (Character.isWhitespace(c)) {
                map[i] = out.length();
                continue;
            }
            switch (c) {
                case '"' -> {
                    map[i] = out.length();
                    out.append(c);
                    inString = true;
                }
                case '{', '[' -> {
                    map[i] = out.length();
                    out.append(c);
                    int next = i + 1;
                    while (next < n && Character.isWhitespace(json.charAt(next))) next++;
                    if (next < n && json.charAt(next) == (c == '{' ? '}' : ']')) { // empty container stays "{}"
                        for (int k = i + 1; k < next; k++) map[k] = out.length();
                        map[next] = out.length();
                        out.append(json.charAt(next));
                        i = next;
                    } else {
                        indent++;
                        newline(out, indent);
                    }
                }
                case '}', ']' -> {
                    indent = Math.max(0, indent - 1);
                    newline(out, indent);
                    map[i] = out.length();
                    out.append(c);
                }
                case ',' -> {
                    map[i] = out.length();
                    out.append(c);
                    newline(out, indent);
                }
                case ':' -> {
                    map[i] = out.length();
                    out.append(": ");
                }
                default -> {
                    map[i] = out.length();
                    out.append(c);
                }
            }
        }
        map[n] = out.length();
        return out.toString();
    }

    private static void newline(StringBuilder out, int indent) {
        out.append('\n');
        out.append("  ".repeat(indent));
    }
}
