package dev.nquangit.corestra.ui.component;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class MultiLineToolTipTest {
    @Test void splitsOnNewlinesAndWrapsLongLines() {
        assertEquals(List.of(), MultiLineToolTip.lines(null));
        assertEquals(List.of("Rule: a", "", "Saves to: {{b}}"), MultiLineToolTip.lines("Rule: a\n\nSaves to: {{b}}"));
        String longLine = "x".repeat(MultiLineToolTip.MAX_CHARS + 5);
        assertEquals(List.of("x".repeat(MultiLineToolTip.MAX_CHARS), "xxxxx"), MultiLineToolTip.lines(longLine));
    }
}
