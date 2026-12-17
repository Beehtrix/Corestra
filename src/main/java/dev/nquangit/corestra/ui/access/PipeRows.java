package dev.nquangit.corestra.ui.access;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;

/**
 * Pipe-separated rule text ({@code TYPE|selector|expected|name} per line, or {@code TYPE|expr|expected|negate; …})
 * as table rows and back. The text stays the storage/exchange format: {@link #print} writes exactly what the old
 * text areas held, so the existing parsers read it unchanged. Pure; no Swing.
 */
final class PipeRows {
    private PipeRows() {
    }

    enum Kind { TEXT, BOOL, ENUM }

    /** One field of a rule line. {@code enumType} is set for {@link Kind#ENUM} only. */
    record Column(String title, Kind kind, Class<? extends Enum<?>> enumType, String tooltip) {
        Column {
            Objects.requireNonNull(title, "title");
            Objects.requireNonNull(kind, "kind");
            tooltip = tooltip == null ? "" : tooltip;
        }

        static Column text(String title, String tooltip) {
            return new Column(title, Kind.TEXT, null, tooltip);
        }

        static Column bool(String title, String tooltip) {
            return new Column(title, Kind.BOOL, null, tooltip);
        }

        static Column choice(String title, Class<? extends Enum<?>> type, String tooltip) {
            return new Column(title, Kind.ENUM, Objects.requireNonNull(type, "type"), tooltip);
        }

        Enum<?>[] constants() {
            return enumType == null ? new Enum<?>[0] : enumType.getEnumConstants();
        }

        Enum<?> constant(String name) {
            for (Enum<?> constant : constants()) {
                if (constant.name().equals(name)) return constant;
            }
            return null;
        }
    }

    /**
     * How rows are separated: {@code split} is the regex between rows when reading, {@code joiner} the text written
     * between rows; {@code separator} is the character that may not appear in a value besides '|'.
     */
    record Format(String split, String joiner, String separator, List<Column> columns) {
        Format {
            columns = List.copyOf(columns);
        }

        /** One rule per line. */
        static Format lines(Column... columns) {
            return new Format("\\R", "\n", "\n", Arrays.asList(columns));
        }

        /** Rules separated by ';' (written as "; "). */
        static Format semicolons(Column... columns) {
            return new Format(";", "; ", ";", Arrays.asList(columns));
        }

        String unit() {
            return ";".equals(separator) ? "Item" : "Line";
        }
    }

    /** Rows as strings (enum names, "true"/"false"), plus readable problems ({@code "Line 2: …"}). */
    record Parsed(List<List<String>> rows, List<String> errors) {
        Parsed {
            rows = rows.stream().map(List::copyOf).toList();
            errors = List.copyOf(errors);
        }

        boolean ok() {
            return errors.isEmpty();
        }
    }

    /** Reads rule text. Blank rows are skipped, values are stripped, missing fields are blank, extra fields ignored. */
    static Parsed parse(Format format, String text) {
        List<List<String>> rows = new ArrayList<>();
        List<String> errors = new ArrayList<>();
        if (text == null || text.isBlank()) return new Parsed(rows, errors);
        String[] pieces = text.split(format.split());
        for (int index = 0; index < pieces.length; index++) {
            String line = pieces[index].strip();
            if (line.isEmpty()) continue;
            String[] parts = line.split("\\|", -1);
            List<String> row = new ArrayList<>();
            for (int column = 0; column < format.columns().size(); column++) {
                String value = column < parts.length ? parts[column].strip() : "";
                Column spec = format.columns().get(column);
                if (spec.kind() == Kind.BOOL) value = String.valueOf(Boolean.parseBoolean(value));
                if (spec.kind() == Kind.ENUM && spec.constant(value) == null) {
                    errors.add(format.unit() + " " + (index + 1) + ": unknown " + spec.title().toLowerCase(java.util.Locale.ROOT)
                            + " '" + value + "'");
                }
                row.add(value);
            }
            rows.add(row);
        }
        return new Parsed(rows, errors);
    }

    /** Writes rows in the stored format; rows whose values are all blank are skipped. */
    static String print(Format format, List<List<String>> rows) {
        List<String> lines = new ArrayList<>();
        for (List<String> row : rows) {
            if (row.stream().allMatch(value -> value == null || value.isBlank())) continue;
            List<String> cells = new ArrayList<>();
            for (int column = 0; column < format.columns().size(); column++) {
                String value = column < row.size() && row.get(column) != null ? row.get(column).strip() : "";
                cells.add(value);
            }
            lines.add(String.join("|", cells));
        }
        return String.join(format.joiner(), lines);
    }

    /** Problem with one cell value, or {@code null}. */
    static String cellError(Format format, int column, String value) {
        String text = value == null ? "" : value;
        Column spec = format.columns().get(column);
        if (spec.kind() == Kind.ENUM && spec.constant(text.strip()) == null) return "choose a " + spec.title().toLowerCase(java.util.Locale.ROOT);
        if (text.contains("|")) return "'|' cannot be used in a value";
        if (text.contains(format.separator()) || text.contains("\n") || text.contains("\r")) {
            return ";".equals(format.separator()) ? "';' cannot be used in a value" : "a value must stay on one line";
        }
        return null;
    }

    /** Every cell problem as {@code "Row 2 · Selector: …"}. */
    static List<String> errors(Format format, List<List<String>> rows) {
        List<String> errors = new ArrayList<>();
        for (int row = 0; row < rows.size(); row++) {
            List<String> cells = rows.get(row);
            if (cells.stream().allMatch(value -> value == null || value.isBlank())) continue;
            for (int column = 0; column < format.columns().size(); column++) {
                String problem = cellError(format, column, column < cells.size() ? cells.get(column) : "");
                if (problem != null) {
                    errors.add("Row " + (row + 1) + " · " + format.columns().get(column).title() + ": " + problem);
                }
            }
        }
        return errors;
    }
}
