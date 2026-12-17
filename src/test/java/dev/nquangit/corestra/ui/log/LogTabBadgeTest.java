package dev.nquangit.corestra.ui.log;

import org.junit.jupiter.api.Test;

import javax.swing.SwingUtilities;

import static org.junit.jupiter.api.Assertions.assertEquals;

class LogTabBadgeTest {
    @Test
    void pillTextHidesZeroAndCapsAt99() {
        assertEquals("", LogTabBadge.text(0));
        assertEquals("", LogTabBadge.text(-3));
        assertEquals("7", LogTabBadge.text(7));
        assertEquals("99", LogTabBadge.text(99));
        assertEquals("99+", LogTabBadge.text(100));
    }

    @Test
    void setCountShowsAndHidesThePill() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            LogTabBadge badge = new LogTabBadge("Log");
            assertEquals("", badge.pillText());
            badge.setCount(3);
            assertEquals("3", badge.pillText());
            badge.setCount(0);
            assertEquals("", badge.pillText());
        });
    }
}
