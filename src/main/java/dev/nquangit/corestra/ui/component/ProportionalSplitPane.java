package dev.nquangit.corestra.ui.component;

import javax.swing.JSplitPane;
import javax.swing.SwingUtilities;
import javax.swing.plaf.basic.BasicSplitPaneUI;
import java.awt.Component;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;

/**
 * A split pane that keeps its divider at a ratio: the initial one until the user drags the divider, then theirs.
 * Resizes, theme changes ({@link #updateUI}) and content swaps put the divider back at that ratio.
 */
public final class ProportionalSplitPane extends JSplitPane {
    private double ratio;
    private boolean ready, dragging;
    private final MouseAdapter dividerMouse = new MouseAdapter() {
        @Override public void mousePressed(MouseEvent event) { dragging = true; }
        @Override public void mouseReleased(MouseEvent event) {
            dragging = false;
            int extent = extent();
            if (extent > 0) ratio = Math.max(0.05, Math.min(0.95, getDividerLocation() / (double) extent));
        }
    };

    public ProportionalSplitPane(int orientation, Component first, Component second, double ratio) {
        super(orientation, first, second);
        this.ratio = ratio;
        setResizeWeight(ratio);
        ready = true;
        hookDivider();
    }

    /** The ratio the divider is kept at (0..1 of the space next to the divider). */
    public double ratio() {
        return ratio;
    }

    @Override public void updateUI() {
        super.updateUI();
        if (!ready) return; // called by the JSplitPane constructor
        hookDivider();
        SwingUtilities.invokeLater(this::revalidate);
    }

    @Override public void doLayout() {
        int extent = extent();
        if (ready && !dragging && extent > 0) {
            int wanted = (int) Math.round(extent * ratio);
            if (Math.abs(getDividerLocation() - wanted) > 2) setDividerLocation(wanted);
        }
        super.doLayout();
    }

    private int extent() {
        return (getOrientation() == HORIZONTAL_SPLIT ? getWidth() : getHeight()) - getDividerSize();
    }

    private void hookDivider() {
        if (getUI() instanceof BasicSplitPaneUI ui && ui.getDivider() != null) {
            ui.getDivider().removeMouseListener(dividerMouse);
            ui.getDivider().addMouseListener(dividerMouse);
        }
    }
}
