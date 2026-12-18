package dev.nquangit.corestra.ui.component;

import org.junit.jupiter.api.Test;

import javax.swing.JPanel;
import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PopOutWindowTest {
    private static final Rectangle SCREEN = new Rectangle(0, 0, 1920, 1040);

    static final class FakeShell implements PopOutWindow.Shell {
        final List<String> calls = new ArrayList<>();
        final Runnable close;
        Rectangle bounds;
        String title;

        FakeShell(Runnable close) { this.close = close; }

        @Override public void setContent(javax.swing.JComponent content) { calls.add(content == null ? "empty" : "content"); }
        @Override public void setTitle(String title) { this.title = title; }
        @Override public void showAt(Rectangle bounds) { this.bounds = bounds; calls.add("show"); }
        @Override public void toFront() { calls.add("front"); }
        @Override public void hide() { calls.add("hide"); }
        @Override public void dispose() { calls.add("dispose"); }
        @Override public Rectangle bounds() { return bounds; }
    }

    private final List<FakeShell> shells = new ArrayList<>();
    private final Map<String, String> prefs = new HashMap<>();

    private PopOutWindow window() {
        return new PopOutWindow(close -> { FakeShell s = new FakeShell(close); shells.add(s); return s; },
                "k", prefs::get, prefs::put, () -> SCREEN, () -> List.of(SCREEN)); // Burp maximized on the only screen
    }

    @Test
    void secondOpenFocusesTheSameWindow() {
        PopOutWindow w = window();
        int[] docks = {0};
        assertTrue(w.open(new JPanel(), () -> docks[0]++));
        assertFalse(w.open(new JPanel(), () -> docks[0]++));
        assertEquals(1, shells.size());
        assertEquals(List.of("content", "show", "front", "front"), shells.getFirst().calls);
        assertEquals(0, docks[0]);
        w.dispose();
    }

    @Test
    void closeDocksOnceRemembersBoundsAndReusesTheWindow() {
        PopOutWindow w = window();
        int[] docks = {0};
        w.open(new JPanel(), () -> docks[0]++);
        assertEquals(new Rectangle(1320, 0, 600, 760), shells.getFirst().bounds); // next to Burp, clamped into the screen
        shells.getFirst().bounds = new Rectangle(10, 20, 600, 700);
        w.close();
        w.close();
        assertEquals(1, docks[0]);
        assertFalse(w.isOpen());
        assertEquals("10,20,600,700", prefs.get("k"));
        w.open(new JPanel(), () -> docks[0]++);
        assertEquals(1, shells.size());
        assertEquals(new Rectangle(10, 20, 600, 700), shells.getFirst().bounds);
        shells.getFirst().close.run(); // window X / Esc
        assertEquals(2, docks[0]);
        w.dispose();
        assertTrue(shells.getFirst().calls.contains("dispose"));
    }

    @Test
    void titleFollowsWhileOpen() {
        PopOutWindow w = window();
        w.setTitle("A");
        w.open(new JPanel(), () -> { });
        assertEquals("A", shells.getFirst().title);
        w.setTitle("B");
        assertEquals("B", shells.getFirst().title);
        w.dispose();
    }

    @Test
    void clampKeepsWindowsOnConnectedScreens() {
        Rectangle left = new Rectangle(0, 0, 1920, 1080), right = new Rectangle(1920, 0, 2560, 1440);
        // on the second monitor: unchanged
        assertEquals(new Rectangle(2500, 100, 520, 720), PopOutWindow.clamp(new Rectangle(2500, 100, 520, 720), List.of(left, right)));
        // second monitor unplugged: pulled onto the remaining one
        assertEquals(new Rectangle(1400, 100, 520, 720), PopOutWindow.clamp(new Rectangle(2500, 100, 520, 720), List.of(left)));
        // too big: shrunk to the screen
        assertEquals(new Rectangle(0, 0, 1920, 1080), PopOutWindow.clamp(new Rectangle(-50, -50, 4000, 3000), List.of(left)));
        // straddling: the screen with the larger part wins
        assertEquals(new Rectangle(1920, 0, 520, 720), PopOutWindow.clamp(new Rectangle(1800, 0, 520, 720), List.of(left, right)));
        // Burp maximized on the left monitor: the default lands on the right monitor
        Rectangle def = PopOutWindow.defaultNextTo(left);
        assertEquals(right.x, PopOutWindow.clamp(def, List.of(left, right)).x);
    }

    @Test
    void placeCentresOnBurpsScreenWhenTheSavedScreenIsGone() {
        Rectangle left = new Rectangle(0, 0, 1920, 1080), right = new Rectangle(1920, 0, 2560, 1440);
        Rectangle saved = new Rectangle(5000, 100, 600, 760); // a third monitor, now unplugged
        assertEquals(new Rectangle(2900, 340, 600, 760), PopOutWindow.place(saved, right, List.of(left, right)));
        assertEquals(new Rectangle(660, 160, 600, 760), PopOutWindow.place(saved, left, List.of(left, right)));
        // saved screen still there: kept as is
        assertEquals(new Rectangle(2500, 100, 600, 760), PopOutWindow.place(new Rectangle(2500, 100, 600, 760), left, List.of(left, right)));
        // nothing saved: next to Burp
        assertEquals(PopOutWindow.clamp(PopOutWindow.defaultNextTo(left), List.of(left, right)),
                PopOutWindow.place(null, left, List.of(left, right)));
    }

    @Test
    void disposeAllDocksAndDisposesEveryWindow() {
        PopOutWindow w = window();
        int[] docks = {0};
        w.open(new JPanel(), () -> docks[0]++);
        PopOutWindow.disposeAll(); // tests run off the EDT: queued
        try {
            javax.swing.SwingUtilities.invokeAndWait(() -> { });
        } catch (Exception e) {
            throw new AssertionError(e);
        }
        assertEquals(1, docks[0]);
        assertFalse(w.isOpen());
        assertTrue(shells.getFirst().calls.contains("dispose"));
    }

    @Test
    void parseBoundsRejectsGarbage() {
        assertEquals(new Rectangle(1, 2, 3, 4), PopOutWindow.parseBounds("1,2,3,4"));
        assertNull(PopOutWindow.parseBounds("1,2,3"));
        assertNull(PopOutWindow.parseBounds("a,b,c,d"));
        assertNull(PopOutWindow.parseBounds("1,2,0,4"));
        assertNull(PopOutWindow.parseBounds(null));
    }
}
