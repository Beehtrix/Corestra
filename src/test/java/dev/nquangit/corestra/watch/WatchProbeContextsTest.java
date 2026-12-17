package dev.nquangit.corestra.watch;

import dev.nquangit.corestra.flow.StoredRequestTemplate;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class WatchProbeContextsTest {
    private Map<String, String> sentVariables;
    private List<String> sentHeaders;

    private final WatchEngine engine = new WatchEngine() {
        @Override public WatchSnapshot capture(WatchDefinition d, Map<String, String> variables, List<String> headers) {
            sentVariables = variables; sentHeaders = headers;
            return new WatchSnapshot(1L, 200, Map.of(), List.of());
        }
        @Override public WatchResult complete(WatchDefinition d, Map<String, String> v, List<String> h, WatchSnapshot b, List<String> n) {
            throw new UnsupportedOperationException();
        }
        @Override public WatchResult evaluate(WatchDefinition d, Map<String, String> v, WatchSnapshot b, WatchSnapshot a,
                                              boolean settled, long ms, List<String> notes) { throw new UnsupportedOperationException(); }
    };

    @Test void probeWithoutMatchingRequestSaysSo() {
        var test = new WatchProbeContexts().test(engine, definition("w1"));
        assertEquals(Map.of(), sentVariables);
        assertEquals(List.of(), sentHeaders);
        assertTrue(test.note().startsWith("No matching live request yet"), test.note());
    }

    @Test void probeUsesTheLastRequestOfTheSameWatchFilteredByTheInheritList() {
        var contexts = new WatchProbeContexts();
        contexts.remember("w1", Map.of("id", "1"), List.of("Cookie: old"), "Repeater");
        contexts.remember("w1", Map.of("id", "7"), List.of("Host: a", "cookie: s=1", "Authorization: Bearer x"), "Manual Testing");
        contexts.remember("w2", Map.of("id", "9"), List.of("Cookie: other"), "Repeater");

        var test = contexts.test(engine, definition("w1"));

        assertEquals(Map.of("id", "7"), sentVariables);
        assertEquals(List.of("cookie: s=1"), sentHeaders);
        assertTrue(test.note().contains("Manual Testing"), test.note());
        assertTrue(contexts.lookup("missing").isEmpty());
    }

    private static WatchDefinition definition(String id) {
        var probe = new WatchProbe(new StoredRequestTemplate("GET", "https", "bank.test", 443, "/me", List.of(), ""), List.of("Cookie"));
        return WatchDefinition.empty(id, "Balance").withProbe(probe);
    }
}
