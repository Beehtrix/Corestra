package dev.nquangit.corestra.session;

import java.util.Objects;

/**
 * One stored session value with the bucket it lives in. Editors keep the bucket instead of parsing a prefixed key:
 * a linked actor's variable named {@code header.x} and its header {@code x} are different values.
 *
 * @param bucket where the value is stored
 * @param key key inside the bucket
 * @param value raw value
 */
public record StateEntry(Bucket bucket, String key, String value) {
    /** Where a value is stored: a standalone profile's values, or a linked actor's variables, headers or cookies. */
    public enum Bucket {
        VALUE("value", "session."),
        VARIABLE("variable", "auth."),
        HEADER("header", "auth.header."),
        COOKIE("cookie", "auth.cookie.");

        private final String label;
        private final String prefix;

        Bucket(String label, String prefix) {
            this.label = label;
            this.prefix = prefix;
        }

        /** Column/combo label. */
        public String label() {
            return label;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    public StateEntry {
        Objects.requireNonNull(bucket, "bucket");
        key = key == null ? "" : key;
        value = value == null ? "" : value;
    }

    /** The request-template placeholder that renders this value, e.g. {@code {{auth.header.X}}}. */
    public String placeholder() {
        return "{{" + bucket.prefix + key + "}}";
    }
}
