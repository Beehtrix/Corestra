package dev.nquangit.corestra.ui.flowise;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AddStepActionsTest {
    private static final String RAW = "POST /login HTTP/1.1\nHost: app.test:8443\nContent-Type: application/json\n\n{\"a\":1}";

    @Test void targetComesFromTheUrlOrTheHostHeader() {
        assertEquals(new AddStepActions.Target("app.test", 8443, true), AddStepActions.parseTarget("", RAW));
        assertEquals(new AddStepActions.Target("other.test", 80, false), AddStepActions.parseTarget("http://other.test", RAW));
        assertEquals(new AddStepActions.Target("other.test", 443, true), AddStepActions.parseTarget("other.test", RAW));
        assertThrows(IllegalArgumentException.class, () -> AddStepActions.parseTarget("", "GET / HTTP/1.1\n\n"));
        assertThrows(IllegalArgumentException.class, () -> AddStepActions.parseTarget("ftp://x.test", RAW));
        assertThrows(IllegalArgumentException.class, () -> AddStepActions.parseTarget("https://x.test", ""));
    }

    @Test void normalizeUsesCrlfInTheHeadAndKeepsTheBody() {
        String normalized = AddStepActions.normalize(RAW);
        assertTrue(normalized.startsWith("POST /login HTTP/1.1\r\nHost: app.test:8443\r\n"));
        assertTrue(normalized.endsWith("\r\n\r\n{\"a\":1}"));
        assertEquals("GET / HTTP/1.1\r\n\r\n", AddStepActions.normalize("GET / HTTP/1.1"));
        assertEquals("GET / HTTP/1.1\r\nA: b\r\n\r\nx", AddStepActions.normalize("GET / HTTP/1.1\r\nA: b\r\n\r\nx"));
    }

    @Test void historyRowsFilterByEveryWordNewestFirstAndAddInCaptureOrder() {
        var rows = List.of(new AddStepActions.Row(1, "GET", "https://a.test/login", 200, null),
                new AddStepActions.Row(2, "POST", "https://a.test/login", 302, null),
                new AddStepActions.Row(3, "GET", "https://b.test/api/me", 401, null));
        assertEquals(List.of(3, 2, 1), AddStepActions.newestFirst(rows, 10).stream().map(AddStepActions.Row::id).toList());
        assertEquals(List.of(3, 2), AddStepActions.newestFirst(rows, 2).stream().map(AddStepActions.Row::id).toList());
        assertEquals(List.of(2), AddStepActions.filter(rows, "post LOGIN").stream().map(AddStepActions.Row::id).toList());
        assertEquals(List.of(3), AddStepActions.filter(rows, "401").stream().map(AddStepActions.Row::id).toList());
        assertEquals(3, AddStepActions.filter(rows, "  ").size());
        assertEquals(List.of(1, 3), AddStepActions.inCaptureOrder(List.of(rows.get(2), rows.get(0))).stream()
                .map(AddStepActions.Row::id).toList());
    }
}
