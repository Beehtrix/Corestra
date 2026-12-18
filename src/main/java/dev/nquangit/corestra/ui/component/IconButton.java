package dev.nquangit.corestra.ui.component;

import dev.nquangit.corestra.actions.HotkeyAction;
import dev.nquangit.corestra.actions.Hotkeys;

import javax.swing.Icon;
import javax.swing.JButton;
import javax.swing.UIManager;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Insets;
import java.awt.RenderingHints;
import java.awt.geom.Path2D;

/**
 * A 24x24 toolbar-style button with a painted glyph (no font glyphs, which Burp's fonts may lack). The
 * tooltip ends with the current key of {@code hotkey}, read when shown, so it follows Project &gt; Hotkeys.
 */
public final class IconButton extends JButton {
    /** Painted glyphs. */
    public enum Glyph { CHEVRON_DOWN, CHEVRON_UP, CHEVRONS_LEFT, CHEVRONS_RIGHT, MAXIMIZE, RESTORE, POP_OUT, DOCK, PIN, PINNED }

    private static final int SIZE = 24, ICON = 12;
    private final HotkeyAction hotkey;
    private Glyph glyph;

    /** Creates a button running {@code action}; {@code hotkey} may be null. */
    public IconButton(Glyph glyph, String tooltip, HotkeyAction hotkey, Runnable action) {
        this.hotkey = hotkey;
        setIcon(new GlyphIcon());
        setGlyph(glyph, tooltip);
        Dimension size = new Dimension(SIZE, SIZE);
        setPreferredSize(size);
        setMinimumSize(size);
        setMaximumSize(size);
        setMargin(new Insets(0, 0, 0, 0));
        setFocusable(false); // keeps focus (and the hotkey scope) in the editor the user works in
        putClientProperty("JButton.buttonType", "toolBarButton");
        addActionListener(event -> action.run());
    }

    /** Changes the glyph and tooltip, e.g. collapse ↔ restore. */
    public void setGlyph(Glyph glyph, String tooltip) {
        this.glyph = glyph;
        setToolTipText(Tooltips.text(tooltip));
        getAccessibleContext().setAccessibleName(tooltip);
        repaint();
    }

    /** Returns the glyph shown now. */
    public Glyph glyph() {
        return glyph;
    }

    @Override public String getToolTipText() {
        String text = super.getToolTipText();
        return text == null || hotkey == null ? text : text + Hotkeys.hint(hotkey);
    }

    private final class GlyphIcon implements Icon {
        @Override public int getIconWidth() { return ICON; }

        @Override public int getIconHeight() { return ICON; }

        @Override public void paintIcon(Component c, Graphics graphics, int x, int y) {
            Graphics2D g = (Graphics2D) graphics.create();
            try {
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
                Color disabled = UIManager.getColor("Label.disabledForeground");
                g.setColor(c.isEnabled() ? c.getForeground() : disabled != null ? disabled : Color.GRAY);
                g.setStroke(new BasicStroke(1.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g.translate(x, y);
                switch (glyph) {
                    case CHEVRON_DOWN -> g.draw(line(2, 4, 6, 8, 10, 4));
                    case CHEVRON_UP -> g.draw(line(2, 8, 6, 4, 10, 8));
                    case CHEVRONS_LEFT -> { g.draw(line(6, 2, 2, 6, 6, 10)); g.draw(line(10, 2, 6, 6, 10, 10)); }
                    case CHEVRONS_RIGHT -> { g.draw(line(2, 2, 6, 6, 2, 10)); g.draw(line(6, 2, 10, 6, 6, 10)); }
                    case MAXIMIZE -> { g.draw(line(1, 5, 1, 1, 5, 1)); g.draw(line(7, 11, 11, 11, 11, 7));
                        g.draw(line(1, 1, 4.5, 4.5)); g.draw(line(11, 11, 7.5, 7.5)); }
                    case RESTORE -> { g.draw(line(1, 5, 5, 5, 5, 1)); g.draw(line(7, 11, 7, 7, 11, 7));
                        g.draw(line(5, 5, 1.5, 1.5)); g.draw(line(7, 7, 10.5, 10.5)); }
                    // a window with an arrow leaving it (pop out) / entering it (dock)
                    case POP_OUT -> { g.draw(line(5, 1, 1, 1, 1, 11, 11, 11, 11, 7)); g.draw(line(8, 1, 11, 1, 11, 4));
                        g.draw(line(11, 1, 6, 6)); }
                    case DOCK -> { g.draw(line(5, 1, 1, 1, 1, 11, 11, 11, 11, 7)); g.draw(line(6, 3, 6, 6, 9, 6));
                        g.draw(line(6, 6, 11, 1)); }
                    // a push pin: bar, head, needle (filled head = pinned)
                    case PIN, PINNED -> { g.draw(line(2, 2, 10, 2)); g.draw(line(4, 2, 4, 7, 8, 7, 8, 2));
                        g.draw(line(2, 7, 10, 7)); g.draw(line(6, 7, 6, 11));
                        if (glyph == Glyph.PINNED) g.fillRect(4, 2, 4, 5); }
                }
            } finally {
                g.dispose();
            }
        }

        private static Path2D line(double... points) {
            Path2D path = new Path2D.Double();
            path.moveTo(points[0], points[1]);
            for (int i = 2; i < points.length; i += 2) path.lineTo(points[i], points[i + 1]);
            return path;
        }
    }
}
