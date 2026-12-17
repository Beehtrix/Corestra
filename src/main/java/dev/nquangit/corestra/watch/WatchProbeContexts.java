package dev.nquangit.corestra.watch;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Request variables and header lines of the most recent live request each Watch matched (Repeater or a
 * manual send), keyed by watch id. Runtime only, never persisted. "Test probe" sends with them so a probe
 * with {@code {{var}}} placeholders or inherited Cookie/Authorization headers behaves like a live one.
 */
public final class WatchProbeContexts {
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm:ss");

    /**
     * One remembered request.
     *
     * @param variables   request variables extracted from it
     * @param headerLines all its header lines ("Name: value"); filtered by the probe's inherit list when used
     * @param source      where it came from, e.g. "Repeater"
     * @param atMillis    when it was seen
     */
    public record Context(Map<String, String> variables, List<String> headerLines, String source, long atMillis) {
        public Context {
            variables = Map.copyOf(variables);
            headerLines = List.copyOf(headerLines);
            source = Objects.requireNonNullElse(source, "");
        }
    }

    /**
     * Outcome of a probe test.
     *
     * @param snapshot captured snapshot
     * @param note     what the probe was sent with (shown next to the result)
     */
    public record ProbeTest(WatchSnapshot snapshot, String note) { }

    private final Map<String, Context> byWatch = new ConcurrentHashMap<>();

    /** Remembers the request a watch just matched, replacing the previous one. Any thread. */
    public void remember(String watchId, Map<String, String> variables, List<String> headerLines, String source) {
        if (watchId == null) return;
        byWatch.put(watchId, new Context(variables, headerLines, source, System.currentTimeMillis()));
    }

    /** Returns the most recent request the watch matched. */
    public Optional<Context> lookup(String watchId) {
        return watchId == null ? Optional.empty() : Optional.ofNullable(byWatch.get(watchId));
    }

    /** Keeps the header lines whose name is in the probe's inherit list (case-insensitive). */
    public static List<String> inherited(WatchDefinition definition, List<String> lines) {
        Set<String> names = new LinkedHashSet<>();
        for (String name : definition.probe().inheritHeaders()) names.add(name.toLowerCase(Locale.ROOT));
        return lines.stream().filter(line -> {
            int colon = line.indexOf(':');
            return colon > 0 && names.contains(line.substring(0, colon).strip().toLowerCase(Locale.ROOT));
        }).toList();
    }

    /** Captures one probe for {@code definition} with the remembered request of the same watch id (blocking). */
    public ProbeTest test(WatchEngine engine, WatchDefinition definition) {
        Optional<Context> context = lookup(definition.id());
        if (context.isEmpty()) {
            return new ProbeTest(engine.capture(definition, Map.of(), List.of()),
                    "No matching live request yet: probe sent without request variables/inherited headers.");
        }
        Context c = context.get();
        String time = TIME.format(Instant.ofEpochMilli(c.atMillis()).atZone(ZoneId.systemDefault()));
        return new ProbeTest(engine.capture(definition, c.variables(), inherited(definition, c.headerLines())),
                "Sent with the request variables and inherited headers of the last matching request ("
                        + c.source() + ", " + time + ").");
    }
}
