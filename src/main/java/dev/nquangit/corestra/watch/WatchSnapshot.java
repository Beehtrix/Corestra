package dev.nquangit.corestra.watch;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * One capture of all observation values (runtime only, never persisted).
 *
 * @param capturedAtMillis capture time (injected clock)
 * @param probeStatusCode  probe HTTP status, or 0 when no response
 * @param values           observation key to value, in observation/document order
 * @param errors           per-observation or probe errors; non-empty means partial or failed
 * @param probeBody        probe response body for the Watch console diff, at most {@link #MAX_BODY_CHARS}
 *                         characters ("" when none); memory only, never the probe's request or headers
 */
public record WatchSnapshot(long capturedAtMillis, int probeStatusCode, Map<String, Value> values, List<String> errors,
                            String probeBody) {
    /** Longest probe body kept per snapshot (256 KB of text); the rest is cut off. */
    public static final int MAX_BODY_CHARS = 256 * 1024;

    /**
     * Copies collections defensively, keeping insertion order, and caps the body.
     *
     * @param capturedAtMillis capture time
     * @param probeStatusCode  status code
     * @param values           values
     * @param errors           errors
     * @param probeBody        probe response body or null
     */
    public WatchSnapshot {
        values = Collections.unmodifiableMap(new LinkedHashMap<>(values == null ? Map.of() : values));
        errors = errors == null ? List.of() : List.copyOf(errors);
        probeBody = probeBody == null ? "" : probeBody.length() > MAX_BODY_CHARS ? probeBody.substring(0, MAX_BODY_CHARS) : probeBody;
    }

    /** A snapshot without a probe body. */
    public WatchSnapshot(long capturedAtMillis, int probeStatusCode, Map<String, Value> values, List<String> errors) {
        this(capturedAtMillis, probeStatusCode, values, errors, "");
    }

    /** This snapshot with the probe body dropped (history memory budget). */
    public WatchSnapshot withoutBody() {
        return probeBody.isEmpty() ? this : new WatchSnapshot(capturedAtMillis, probeStatusCode, values, errors, "");
    }

    /**
     * Returns a failed snapshot with no values.
     *
     * @param capturedAtMillis time
     * @param probeStatusCode  status code or 0
     * @param error            reason
     * @return failed snapshot
     */
    public static WatchSnapshot failed(long capturedAtMillis, int probeStatusCode, String error) {
        return new WatchSnapshot(capturedAtMillis, probeStatusCode, Map.of(), List.of(error));
    }

    /**
     * Returns whether the probe produced no values at all.
     *
     * @return true when failed
     */
    public boolean failed() {
        return values.isEmpty() && !errors.isEmpty();
    }

    /**
     * One observed value.
     *
     * @param raw    text as found in the response
     * @param number parsed exact decimal for NUMBER observations, or null (TEXT, or unparseable)
     */
    public record Value(String raw, BigDecimal number) {
    }
}
