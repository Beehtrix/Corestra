package dev.nquangit.corestra.ui.component;

import org.junit.jupiter.api.Test;

import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTabbedPane;
import javax.swing.KeyStroke;
import java.awt.Component;
import java.awt.event.KeyEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OverlayHostTest {
    private final JTabbedPane tabs = new JTabbedPane();
    private final JPanel first = new JPanel();
    private final JPanel second = new JPanel();
    private final JLabel anchor = new JLabel("row");
    private final OverlayHost host = new OverlayHost(tabs);
    private final List<Component> themed = new ArrayList<>();

    OverlayHostTest() {
        first.add(anchor);
        tabs.addTab("First", first);
        tabs.addTab("Second", second);
        host.setTabs(tabs);
        host.setAnimated(false);
        host.setThemeApplier(themed::add);
        host.setSize(1000, 600);
        host.doLayout();
    }

    private Drawer.Live live(Drawer.Handle handle) {
        return (Drawer.Live) handle;
    }

    @Test
    void opensOverTheOwnerTabThemedAndSizedByRatio() {
        Drawer.Handle h = Drawer.open(anchor, new Drawer.Spec("Corp SSO").body(new JLabel("body")).width(0.5, 100, 2000));
        assertTrue(h.isOpen());
        assertTrue(host.isDrawerOpen());
        Drawer.Panel panel = live(h).panel;
        assertSame(host, panel.getParent());
        assertEquals(List.of(panel), themed);
        host.doLayout();
        assertEquals(first.getWidth() / 2, panel.getWidth(), 1);
        java.awt.Rectangle tab = javax.swing.SwingUtilities.convertRectangle(tabs, first.getBounds(), host);
        assertEquals(tab.x + tab.width, panel.getX() + panel.getWidth(), "right-aligned over the tab content");
        assertEquals(tab.y, panel.getY(), "tab strip stays uncovered");
    }

    @Test
    void clicksInsideTheDrawerNeverReachTheScrim() {
        Drawer.Handle h = Drawer.open(anchor, new Drawer.Spec("x").body(new JLabel("label only")));
        // Swing gives a click to the deepest component with a mouse listener; the panel must have one so empty
        // space and plain labels inside the drawer do not fall through to the closing scrim.
        assertTrue(live(h).panel.getMouseListeners().length > 0);
        assertTrue(h.isOpen());
    }

    @Test
    void drawerHidesWhileAnotherTabIsShownAndStaysOpen() {
        Drawer.Handle h = Drawer.open(anchor, new Drawer.Spec("x").body(new JLabel()));
        tabs.setSelectedComponent(second);
        assertTrue(h.isOpen());
        assertFalse(live(h).panel.isVisible());
        assertFalse(escapeEnabled(), "Esc falls through while hidden");
        tabs.setSelectedComponent(first);
        assertTrue(live(h).panel.isVisible());
        assertTrue(escapeEnabled());
    }

    @Test
    void vetoKeepsItOpenAndBlocksReplacement() {
        AtomicBoolean valid = new AtomicBoolean(false);
        AtomicInteger closed = new AtomicInteger();
        Drawer.Handle a = Drawer.open(anchor, new Drawer.Spec("a").body(new JLabel())
                .onCloseRequest(valid::get).onClosed(closed::incrementAndGet));
        assertFalse(a.close());
        assertFalse(host.closeDrawer());
        Drawer.Handle b = Drawer.open(anchor, new Drawer.Spec("b").body(new JLabel()));
        assertFalse(b.isOpen(), "a refused to close");
        assertTrue(a.isOpen());
        valid.set(true);
        Drawer.Handle c = Drawer.open(anchor, new Drawer.Spec("c").body(new JLabel()));
        assertTrue(c.isOpen());
        assertFalse(a.isOpen());
        assertEquals(1, closed.get());
        assertFalse(live(a).panel.getParent() == host, "replaced panel removed");
        c.dispose();
        assertFalse(host.isDrawerOpen());
        assertEquals(1, host.getComponentCount(), "only the content is left");
    }

    @Test
    void sectionsSwitchTheBodyAndReadBadges() {
        JLabel general = new JLabel("general");
        JLabel injection = new JLabel("injection");
        Drawer.Handle h = Drawer.open(anchor, new Drawer.Spec("p").sections(List.of(
                new Drawer.Section("Setup", "General", null, general),
                new Drawer.Section("Setup", "Injection", () -> "3", injection))));
        host.doLayout();
        assertTrue(general.isVisible());
        assertFalse(injection.isVisible());
        h.select("Injection");
        assertTrue(injection.isVisible());
        assertFalse(general.isVisible());
    }

    @Test
    void withoutAHostTheFallbackNeverThrows() {
        Drawer.Handle h = Drawer.open(new JLabel(), new Drawer.Spec("x").body(new JLabel()));
        assertTrue(h.close());
        h.dispose();
    }

    private boolean escapeEnabled() {
        Object key = host.getInputMap(JComponent.WHEN_ANCESTOR_OF_FOCUSED_COMPONENT)
                .get(KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0));
        return host.getActionMap().get(key).isEnabled();
    }
}
