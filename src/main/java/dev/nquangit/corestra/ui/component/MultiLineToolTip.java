package dev.nquangit.corestra.ui.component;

import javax.swing.JToolTip;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Insets;
import java.util.ArrayList;
import java.util.List;

/**
 * A tooltip that shows {@code \n}-separated lines as separate lines (plain text, no HTML); lines longer than
 * {@link #MAX_CHARS} characters wrap. Return it from a component's {@code createToolTip()}.
 */
public final class MultiLineToolTip extends JToolTip {
    static final int MAX_CHARS = 110;
    private static final int PAD = 3;

    /** Splits {@code text} into display lines: one per {@code \n}, long lines cut every {@link #MAX_CHARS} characters. */
    static List<String> lines(String text) {
        List<String> lines = new ArrayList<>();
        if (text == null) return lines;
        for (String line : text.split("\\R", -1)) {
            if (line.isEmpty()) { lines.add(""); continue; }
            for (int start = 0; start < line.length(); start += MAX_CHARS) lines.add(line.substring(start, Math.min(line.length(), start + MAX_CHARS)));
        }
        return lines;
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
