package dev.nquangit.corestra.ui.component;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class EmptyHintLinesTest {
    @Test void wrapsAtSpacesToTheWidth() {
        String hint = "No variables. Double-click the actor chip to pick a profile, or right-click to add.";
        assertEquals(List.of(hint), EmptyHint.lines(hint, String::length, 200));
        List<String> lines = EmptyHint.lines(hint, String::length, 30);
        assertEquals(hint, String.join(" ", lines));
        lines.forEach(line -> org.junit.jupiter.api.Assertions.assertTrue(line.length() <= 30, line));
        assertEquals(List.of("averyveryverylongword", "x"), EmptyHint.lines("averyveryverylongword x", String::length, 5));
    }
}
