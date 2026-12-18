package dev.nquangit.corestra.ui.component;

import javax.swing.JToolTip;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Insets;
import java.util.ArrayList;
import java.util.List;

/**
 * A tooltip that shows {@code \n}-separated lines as separate lines (plain text, no HTML), capped and wrapped by
 * {@link Tooltips#text}. Return it from a component's {@code createToolTip()}.
 */
public final class MultiLineToolTip extends JToolTip {
    static final int MAX_CHARS = Tooltips.LINE_CHARS;
    private static final int PAD = 3;

    /** Display lines of {@code text} after {@link Tooltips#text}: one per {@code \n}. */
    static List<String> lines(String text) {
        String capped = Tooltips.text(text);
        return capped == null ? new ArrayList<>() : List.of(capped.split("\n", -1));
    }

    @Override public Dimension getPreferredSize() {
        FontMetrics metrics = getFontMetrics(getFont());
        List<String> lines = lines(getTipText());
        int width = 0;
        for (String line : lines) width = Math.max(width, metrics.stringWidth(line));
        Insets insets = getInsets();
        return new Dimension(width + 2 * PAD + insets.left + insets.right,
                Math.max(1, lines.size()) * metrics.getHeight() + 2 * PAD + insets.top + insets.bottom);
    }

    @Override protected void paintComponent(Graphics g) {
        g.setColor(getBackground());
        g.fillRect(0, 0, getWidth(), getHeight());
        g.setColor(getForeground());
        g.setFont(getFont());
        FontMetrics metrics = g.getFontMetrics();
        Insets insets = getInsets();
        int y = insets.top + PAD + metrics.getAscent();
        for (String line : lines(getTipText())) {
            g.drawString(line, insets.left + PAD, y);
            y += metrics.getHeight();
        }
    }
}
