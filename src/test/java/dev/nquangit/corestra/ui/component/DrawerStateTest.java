package dev.nquangit.corestra.ui.component;

import org.junit.jupiter.api.Test;

import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DrawerStateTest {
    @Test
    void widthFollowsTheRatioWithinClampsAndTheArea() {
        Rectangle area = new Rectangle(10, 30, 1000, 600);
        assertEquals(new Rectangle(360, 30, 650, 600), DrawerState.bounds(area, 0.65, 420, 1200, 1));
        assertEquals(420, DrawerState.bounds(new Rectangle(0, 0, 500, 100), 0.65, 420, 1200, 1).width, "min");
        assertEquals(1200, DrawerState.bounds(new Rectangle(0, 0, 3000, 100), 0.65, 420, 1200, 1).width, "max");
        Rectangle narrow = DrawerState.bounds(new Rectangle(0, 0, 300, 100), 0.65, 420, 1200, 1);
        assertEquals(300, narrow.width, "never wider than the tab");
        assertEquals(0, narrow.x);
    }

    @Test
    void progressSlidesInFromTheRightEdge() {
        Rectangle area = new Rectangle(0, 0, 1000, 600);
        assertEquals(1000, DrawerState.bounds(area, 0.5, 100, 2000, 0).x, "fully outside at start");
        assertEquals(750, DrawerState.bounds(area, 0.5, 100, 2000, 0.5).x);
        assertEquals(500, DrawerState.bounds(area, 0.5, 100, 2000, 2).x, "clamped");
        assertEquals(0, DrawerState.easeOut(0));
        assertEquals(1, DrawerState.easeOut(1));
        assertTrue(DrawerState.easeOut(0.5) > 0.5, "ease-out moves fast first");
    }

    @Test
    void closeVetoKeepsTheDrawerAndReplacementWaitsForIt() {
        DrawerState<String> state = new DrawerState<>();
        List<String> closed = new ArrayList<>();
        assertTrue(state.open("a", d -> true, closed::add));
        assertFalse(state.requestClose(d -> false, closed::add), "veto");
        assertEquals("a", state.current());
        assertFalse(state.open("b", d -> false, closed::add), "replacement refused while a refuses");
        assertEquals("a", state.current());
        assertTrue(state.open("b", d -> true, closed::add));
        assertEquals("b", state.current());
        assertEquals(List.of("a"), closed);
        state.forceClose(closed::add);
        assertNull(state.current());
        assertTrue(state.requestClose(d -> false, closed::add), "nothing open = closed");
        assertEquals(List.of("a", "b"), closed);
    }

    @Test
    void aDrawerIsShownOnlyWithItsTab() {
        Object a = new Object();
        Object b = new Object();
        assertTrue(DrawerState.shownFor(a, a));
        assertFalse(DrawerState.shownFor(a, b));
        assertTrue(DrawerState.shownFor(null, b), "host without tabs");
    }
}
