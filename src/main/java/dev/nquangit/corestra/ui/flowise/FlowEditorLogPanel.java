package dev.nquangit.corestra.ui.flowise;

import dev.nquangit.corestra.ui.component.SegmentedControl;

import javax.swing.*;
import java.awt.*;

/** Switches the entire workspace between editing and history without duplicating native editors. */
public final class FlowEditorLogPanel extends JPanel {
    private final CardLayout layout = new CardLayout();
    private final JPanel cards = new JPanel(layout);
    private final SegmentedControl<Boolean> view = new SegmentedControl<Boolean>()
            .addSegment(false, "Editor", "Edit the selected request, its response and rules")
            .addSegment(true, "Flow Log", "Use the full workspace to browse actual sent requests and received responses");

    /** Reuses the supplied editor and log at full available height. */
    public FlowEditorLogPanel(JComponent editorPanel, FlowLogPanel logPanel) {
        this(editorPanel, logPanel, null);
    }

    /** Same, with an extra control (e.g. Send via) on the right of the compact view strip. */
    public FlowEditorLogPanel(JComponent editorPanel, FlowLogPanel logPanel, JComponent trailing) {
        this(editorPanel, logPanel, trailing, true);
    }

    /**
     * @param showStrip false when the caller hosts {@link #viewSwitch()} (and its own trailing controls) elsewhere,
     *                  e.g. in the Flowise flow toolbar
     */
    public FlowEditorLogPanel(JComponent editorPanel, FlowLogPanel logPanel, JComponent trailing, boolean showStrip) {
        super(new BorderLayout());
        view.setName("editorLogSwitch");
        cards.add(editorPanel, "editor"); cards.add(logPanel, "log");
        view.addChangeListener(log -> layout.show(cards, log ? "log" : "editor"));
        if (showStrip) {
            JPanel strip = new JPanel(new BorderLayout(8, 0));
            strip.setBorder(BorderFactory.createEmptyBorder(2, 2, 2, 4));
            strip.add(view, BorderLayout.WEST);
            if (trailing != null) strip.add(trailing, BorderLayout.EAST);
            add(strip, BorderLayout.NORTH);
        }
        add(cards, BorderLayout.CENTER); showLog(false);
    }

    /** The Editor / Flow Log switch, for callers that place it in their own toolbar. */
    public SegmentedControl<Boolean> viewSwitch() { return view; }

    /** Returns whether the full-height history view is active. */
    public boolean isLogVisible() { return Boolean.TRUE.equals(view.getSelected()); }

    /** Changes views without modifying the selected request or any unsaved editor content. */
    public void showLog(boolean visible) {
        view.setSelected(visible); layout.show(cards, visible ? "log" : "editor");
    }
}
