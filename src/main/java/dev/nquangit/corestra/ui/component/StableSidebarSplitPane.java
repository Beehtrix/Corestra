package dev.nquangit.corestra.ui.component;

import javax.swing.BorderFactory;
import javax.swing.JPanel;
import javax.swing.JSplitPane;
import javax.swing.LookAndFeel;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;

/** Keeps a user-sized sidebar independent of changing editor contents and temporary zero-sized tab layouts. */
public final class StableSidebarSplitPane extends JSplitPane {
    private static final int MIN_SIDEBAR_WIDTH = 160;
    static final int COLLAPSED_WIDTH = 28;
    private int sidebarWidth, expandedWidth;
    private Component collapsedSidebar; // the real sidebar while a narrow strip replaces it
    private LookAndFeel collapsedLaf;
    private double maxSidebarRatio = 1;
    private boolean initialized, layingOut;

    /** Creates a draggable sidebar whose width stays fixed while extra window space goes to the editor. */
    public StableSidebarSplitPane(Component sidebar, Component editor, int initialWidth) {
        super(JSplitPane.HORIZONTAL_SPLIT, sidebar, editor);
        sidebarWidth = Math.max(MIN_SIDEBAR_WIDTH, initialWidth); initialized = true;
        sidebar.setMinimumSize(new Dimension(MIN_SIDEBAR_WIDTH, 0));
        sidebar.setPreferredSize(new Dimension(sidebarWidth, 300)); editor.setMinimumSize(new Dimension(0, 0));
        setResizeWeight(0); setContinuousLayout(true); setDividerSize(5); setBorder(BorderFactory.createEmptyBorder());
        super.setDividerLocation(sidebarWidth);
    }

    /** Caps the sidebar at this fraction of the available width, on resize and on drag (default 1 = no cap). */
    public void setMaxSidebarRatio(double ratio) {
        maxSidebarRatio = Math.max(0, Math.min(1, ratio)); revalidate();
    }

    /** A 24x24 « button that collapses the sidebar to a narrow strip; place it in the sidebar's header. */
    public IconButton collapseButton() {
        return new IconButton(IconButton.Glyph.CHEVRONS_LEFT, "Hide the list", null, () -> setSidebarCollapsed(true));
    }

    /** Returns whether a narrow strip with a » button replaces the sidebar. */
    public boolean isSidebarCollapsed() {
        return collapsedSidebar != null;
    }

    /** Collapses the sidebar to a narrow strip, or restores it at its previous width. */
    public void setSidebarCollapsed(boolean collapse) {
        if (collapse == isSidebarCollapsed()) return;
        if (collapse) {
            collapsedSidebar = getLeftComponent();
            collapsedLaf = UIManager.getLookAndFeel();
            expandedWidth = sidebarWidth;
            sidebarWidth = COLLAPSED_WIDTH;
            super.setLeftComponent(strip());
        } else {
            Component sidebar = collapsedSidebar;
            collapsedSidebar = null;
            sidebarWidth = expandedWidth;
            // Burp re-themes only what is showing: catch up on a theme switch made while the sidebar was out.
            if (UIManager.getLookAndFeel() != collapsedLaf) SwingUtilities.updateComponentTreeUI(sidebar);
            super.setLeftComponent(sidebar);
        }
        super.setDividerLocation(getInsets().left + sidebarWidth);
        revalidate();
        repaint();
    }

    private JPanel strip() {
        JPanel top = new JPanel(new FlowLayout(FlowLayout.CENTER, 0, 2));
        top.add(new IconButton(IconButton.Glyph.CHEVRONS_RIGHT, "Show the list", null, () -> setSidebarCollapsed(false)));
        JPanel strip = new JPanel(new BorderLayout());
        strip.add(top, BorderLayout.NORTH);
        strip.setMinimumSize(new Dimension(COLLAPSED_WIDTH, 0));
        strip.setPreferredSize(new Dimension(COLLAPSED_WIDTH, 300));
        return strip;
    }

    /** Remembers explicit divider changes, without recording layout-driven clamping. */
    @Override public void setDividerLocation(int location) {
        if (initialized && !layingOut && location >= 0 && isSidebarCollapsed()) {
            // Dragging the strip's divider out restores the sidebar at the dragged width.
            if (location <= COLLAPSED_WIDTH + 8) { super.setDividerLocation(getInsets().left + COLLAPSED_WIDTH); return; }
            setSidebarCollapsed(false);
        }
        if (initialized && !layingOut && location >= 0) {
            sidebarWidth = location == 0 ? 0 : Math.max(MIN_SIDEBAR_WIDTH, location);
            if (maxSidebarRatio < 1 && getWidth() > 0) sidebarWidth = Math.min(sidebarWidth, maxWidth());
            location = sidebarWidth;
        }
        super.setDividerLocation(location);
    }

    /** Restores the requested width after reparenting or constrained window sizes, without polling/timers. */
    @Override public void doLayout() {
        boolean previous = layingOut; layingOut = true;
        try {
            if (initialized && getWidth() > 0) {
                int target = getInsets().left + Math.min(sidebarWidth, maxWidth());
                if (getDividerLocation() != target) super.setDividerLocation(target);
            }
            super.doLayout();
        } finally { layingOut = previous; }
    }

    private int maxWidth() {
        var insets = getInsets(); int available = Math.max(0, getWidth() - insets.left - insets.right - getDividerSize());
        return (int) (available * maxSidebarRatio);
    }
}
