package dev.nquangit.corestra.ui.component;

import javax.swing.AbstractAction;
import javax.swing.JComponent;
import javax.swing.JLayeredPane;
import javax.swing.JTabbedPane;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import javax.swing.UIManager;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GraphicsEnvironment;
import java.awt.KeyboardFocusManager;
import java.awt.Rectangle;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.beans.PropertyChangeListener;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * Hosts {@link Drawer}s over a content component (Corestra's root tabs) in a {@link JLayeredPane}: the content
 * fills the pane at {@link #DEFAULT_LAYER}; an open drawer and its dimming scrim sit at {@link #PALETTE_LAYER}.
 * Combo popups, menus and tooltips still appear above (they use {@link #POPUP_LAYER} or their own windows).
 *
 * <p>Rules: one drawer per host (opening another replaces it once the open one agrees to close). With
 * {@link #setTabs(JTabbedPane)} a drawer belongs to the root tab that opened it: it covers only that tab's
 * content area (the tab strip stays clickable), stays open while another tab is shown, and is visible only while
 * its tab is selected. Esc anywhere in the host or a click on the scrim asks the drawer to close.</p>
 *
 * <pre>{@code
 * OverlayHost host = new OverlayHost(tabs);
 * host.setTabs(tabs);
 * host.setThemeApplier(c -> { ThemeCoordinator.applyTheme(c, api); UiPolish.apply(c); });
 * }</pre>
 */
public final class OverlayHost extends JLayeredPane {
    private static final int ANIMATION_MS = 120;
    private static final int SHADOW = 12;

    private final JComponent content;
    private final Scrim scrim = new Scrim();
    private final DrawerState<Drawer.Live> state = new DrawerState<>();
    private final PropertyChangeListener lafListener = event -> {
        if ("lookAndFeel".equals(event.getPropertyName())) SwingUtilities.invokeLater(this::applyThemeToDrawer);
    };
    private JTabbedPane tabs;
    private Component ownerTab;
    private Consumer<Component> themeApplier = UiPolish::apply;
    private boolean animated = true;
    private double progress = 1;
    private Timer animation;
    private Component previousFocus;

    /** Wraps {@code content}, which fills the host. */
    public OverlayHost(JComponent content) {
        this.content = Objects.requireNonNull(content, "content");
        setLayout(null);
        add(content, DEFAULT_LAYER);
        getInputMap(WHEN_ANCESTOR_OF_FOCUSED_COMPONENT)
                .put(KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), "corestra.overlay.close");
        // Also when focus left the host (e.g. a clicked link was rebuilt away): only while the drawer is on screen.
        getInputMap(WHEN_IN_FOCUSED_WINDOW)
                .put(KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), "corestra.overlay.closeShown");
        getActionMap().put("corestra.overlay.close", new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent e) {
                closeDrawer();
            }

            /** Disabled when nothing is shown, so Esc keeps working for whatever else wants it. */
            @Override
            public boolean isEnabled() {
                return drawerShown();
            }
        });
        getActionMap().put("corestra.overlay.closeShown", new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent e) {
                closeDrawer();
            }

            /** Window-wide: only while the drawer is really on screen (never steals Esc from other Burp tabs). */
            @Override
            public boolean isEnabled() {
                return drawerShown() && isShowing();
            }
        });
    }

    /** Ties drawers to the root tab that opened them (see class doc). */
    public void setTabs(JTabbedPane tabs) {
        this.tabs = tabs;
        if (tabs != null) tabs.addChangeListener(e -> {
            updateVisibility();
            revalidate();
            repaint();
        });
    }

    /**
     * How drawer content is themed when it opens and when the look and feel changes. Corestra's root installs
     * the same path as tab content ({@code ThemeCoordinator.applyTheme} then {@code UiPolish.apply}); the
     * default is {@code UiPolish.apply} only.
     */
    public void setThemeApplier(Consumer<Component> themeApplier) {
        this.themeApplier = Objects.requireNonNull(themeApplier, "themeApplier");
    }

    /** Turns the ~120 ms slide-in on or off (always off when headless). */
    public void setAnimated(boolean animated) {
        this.animated = animated;
    }

    /** {@code true} while a drawer is open (also while hidden behind another root tab). */
    public boolean isDrawerOpen() {
        return state.current() != null;
    }

    /** Asks the open drawer to close. @return {@code true} when none is open afterwards */
    public boolean closeDrawer() {
        Drawer.Live live = state.current();
        return live == null || requestClose(live);
    }

    // ── Drawer lifecycle (called by Drawer) ─────────────────────────────────

    boolean show(Drawer.Live live, Component anchor) {
        Component focus = KeyboardFocusManager.getCurrentKeyboardFocusManager().getFocusOwner();
        Component owner = ownerOf(anchor);
        if (!state.open(live, Drawer.Live::mayClose, this::detach)) return false;
        if (!Drawer.insideDrawer(focus) || previousFocus == null) previousFocus = focus;
        ownerTab = owner;
        add(scrim, PALETTE_LAYER, -1);
        add(live.panel, PALETTE_LAYER, 0);
        themeApplier.accept(live.panel);
        live.open = true;
        updateVisibility();
        startAnimation();
        revalidate();
        repaint();
        if (live.panel.isVisible()) live.panel.focusFirst();
        return true;
    }

    boolean requestClose(Drawer.Live live) {
        if (state.current() != live) return !live.open;
        if (!state.requestClose(Drawer.Live::mayClose, this::detach)) return false;
        restoreFocus();
        return true;
    }

    void forceClose(Drawer.Live live) {
        if (state.current() != live) return;
        state.forceClose(this::detach);
        restoreFocus();
    }

    private void detach(Drawer.Live live) {
        if (animation != null) animation.stop();
        remove(live.panel);
        remove(scrim);
        ownerTab = null;
        revalidate();
        repaint();
        live.closed();
    }

    private void restoreFocus() {
        Component target = previousFocus;
        previousFocus = null;
        if (target != null && target.isShowing() && target.isFocusable()) target.requestFocusInWindow();
        else content.requestFocusInWindow();
    }

    /** The root tab that contains {@code anchor}; the current owner for anchors inside the drawer. */
    private Component ownerOf(Component anchor) {
        if (tabs == null) return null;
        if (Drawer.insideDrawer(anchor) && ownerTab != null) return ownerTab;
        for (Component c = anchor; c != null; c = c.getParent()) {
            if (c.getParent() == tabs && tabs.indexOfComponent(c) >= 0) return c;
        }
        return tabs.getSelectedComponent();
    }

    private boolean drawerShown() {
        Drawer.Live live = state.current();
        return live != null && live.panel.isVisible();
    }

    private void updateVisibility() {
        Drawer.Live live = state.current();
        if (live == null) return;
        boolean shown = DrawerState.shownFor(ownerTab, tabs == null ? null : tabs.getSelectedComponent());
        live.panel.setVisible(shown);
        scrim.setVisible(shown);
    }

    private void applyThemeToDrawer() {
        Drawer.Live live = state.current();
        if (live != null) themeApplier.accept(live.panel);
    }

    private void startAnimation() {
        if (animation != null) animation.stop();
        if (!animated || GraphicsEnvironment.isHeadless()) {
            progress = 1;
            return;
        }
        progress = 0;
        long start = System.nanoTime();
        animation = new Timer(15, e -> {
            double t = (System.nanoTime() - start) / 1_000_000.0 / ANIMATION_MS;
            progress = DrawerState.easeOut(t);
            if (t >= 1) {
                progress = 1;
                ((Timer) e.getSource()).stop();
            }
            layoutOverlay();
            repaint();
        });
        animation.start();
    }

    // ── Layout ──────────────────────────────────────────────────────────────

    @Override
    public void doLayout() {
        content.setBounds(0, 0, getWidth(), getHeight());
        content.doLayout(); // the owner tab's bounds must be current before the drawer is placed over it
        layoutOverlay();
    }

    private void layoutOverlay() {
        Drawer.Live live = state.current();
        if (live == null) return;
        Rectangle area = area();
        scrim.setBounds(area);
        Drawer.Spec spec = live.spec;
        live.panel.setBounds(DrawerState.bounds(area, spec.widthRatio(), spec.minWidth(), spec.maxWidth(), progress));
        live.panel.validate();
    }

    private Rectangle area() {
        if (ownerTab != null && ownerTab.getParent() != null && SwingUtilities.isDescendingFrom(ownerTab, this)) {
            return SwingUtilities.convertRectangle(ownerTab.getParent(), ownerTab.getBounds(), this);
        }
        return new Rectangle(0, 0, getWidth(), getHeight());
    }

    @Override
    public Dimension getPreferredSize() {
        return isPreferredSizeSet() ? super.getPreferredSize() : content.getPreferredSize();
    }

    @Override
    public Dimension getMinimumSize() {
        return isMinimumSizeSet() ? super.getMinimumSize() : content.getMinimumSize();
    }

    @Override
    public boolean isOptimizedDrawingEnabled() {
        return state.current() == null; // children overlap while a drawer is open
    }

    @Override
    public void addNotify() {
        super.addNotify();
        UIManager.addPropertyChangeListener(lafListener);
    }

    @Override
    public void removeNotify() {
        UIManager.removePropertyChangeListener(lafListener);
        super.removeNotify();
    }

    /** Dims the tab under the drawer, eats its mouse events and closes the drawer on click. */
    private final class Scrim extends JComponent {
        Scrim() {
            setOpaque(false);
            setCursor(Cursor.getDefaultCursor());
            MouseAdapter eat = new MouseAdapter() {
                @Override
                public void mouseClicked(MouseEvent e) {
                    if (SwingUtilities.isLeftMouseButton(e)) closeDrawer();
                }
            };
            addMouseListener(eat);
            addMouseMotionListener(eat);
            addMouseWheelListener(eat);
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setColor(KitColors.scrim());
            g2.fillRect(0, 0, getWidth(), getHeight());
            Drawer.Live live = state.current();
            if (live != null) {
                int edge = live.panel.getX() - getX();
                g2.setPaint(new GradientPaint(edge - SHADOW, 0, new Color(0, 0, 0, 0), edge, 0, new Color(0, 0, 0, 60)));
                g2.fillRect(edge - SHADOW, 0, SHADOW, getHeight());
            }
            g2.dispose();
        }
    }
}
