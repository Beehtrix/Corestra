package dev.nquangit.corestra.ui.component;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TooltipsTest {
    @Test void shortTextIsUnchanged() {
        assertNull(Tooltips.text(null));
        String plain = "Remove this step";
        assertSame(plain, Tooltips.text(plain));
        assertEquals("a\nb", Tooltips.text("a\r\nb"));
    }

    @Test void longTokenIsWrappedAndCapped() {
        String jwt = "x".repeat(1000);
        String tip = Tooltips.text(jwt);
        String[] lines = tip.split("\n");
        assertEquals("x".repeat(Tooltips.LINE_CHARS), lines[0]);
        assertTrue(tip.endsWith("… (600 more chars)"), tip);
        for (String line : lines) assertTrue(line.length() <= Tooltips.LINE_CHARS + 20, line);
        assertEquals(Tooltips.MAX_CHARS, tip.replace("\n", "").replace("… (600 more chars)", "").length());
    }

    @Test void linesAreCappedAndWordsKept() {
        String many = "line\n".repeat(30);
        String tip = Tooltips.text(many);
        assertEquals(Tooltips.MAX_LINES + 1, tip.split("\n").length);
        assertTrue(tip.endsWith("more chars)"), tip);
        String words = ("word ".repeat(40)).strip();
        String wrapped = Tooltips.text(words);
        for (String line : wrapped.split("\n")) assertTrue(line.isEmpty() || line.startsWith("word"), line);
    }
}
