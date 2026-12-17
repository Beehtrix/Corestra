package dev.nquangit.corestra.ui.flowise;

import dev.nquangit.corestra.flow.rule.ExtractRule;
import dev.nquangit.corestra.flow.rule.InjectRule;
import dev.nquangit.corestra.ui.component.UiPalette;

import javax.swing.BorderFactory;
import javax.swing.JCheckBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTable;
import javax.swing.table.TableCellRenderer;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Font;
import java.awt.GridLayout;

/** Draws an extract/inject rule as a two-line row: check box (enabled), what it does, then name · details. */
final class RuleRowRenderer implements TableCellRenderer {
    /** Clicks left of this x hit the check box. */
    static final int CHECK_WIDTH = 26;

    private final JPanel row = new JPanel(new BorderLayout(4, 0));
    private final JCheckBox box = new JCheckBox();
    private final JLabel title = new JLabel();
    private final JLabel subtitle = new JLabel();

    RuleRowRenderer() {
        JPanel lines = new JPanel(new GridLayout(2, 1, 0, 0));
        lines.setOpaque(false);
        lines.add(title);
        lines.add(subtitle);
        JPanel boxColumn = new JPanel(new BorderLayout());
        boxColumn.setOpaque(false);
        box.setOpaque(false);
        boxColumn.add(box, BorderLayout.CENTER);
        row.setBorder(BorderFactory.createEmptyBorder(2, 2, 2, 6));
        row.add(boxColumn, BorderLayout.WEST);
        row.add(lines, BorderLayout.CENTER);
    }

    /** Two text lines plus padding at the table's font. */
    int rowHeight(JTable table) {
        Font font = table.getFont();
        int line = font == null ? 16 : table.getFontMetrics(font).getHeight();
        return line * 2 + 8;
    }

    @Override
    public Component getTableCellRendererComponent(JTable table, Object value, boolean selected, boolean focus, int r, int c) {
        boolean enabled;
        if (value instanceof ExtractRule rule) {
            enabled = rule.enabled();
            title.setText(RuleRowText.title(rule));
            subtitle.setText(RuleRowText.subtitle(rule));
        } else if (value instanceof InjectRule rule) {
            enabled = rule.enabled();
            title.setText(RuleRowText.title(rule));
            subtitle.setText(RuleRowText.subtitle(rule));
        } else {
            enabled = true;
            title.setText(value == null ? "" : value.toString());
            subtitle.setText("");
        }
        Font font = table.getFont();
        title.setFont(font.deriveFont(enabled ? Font.BOLD : Font.PLAIN)); // disabled rows read as off at a glance
        subtitle.setFont(font.deriveFont(Math.max(9f, font.getSize2D() - 1f)));
        box.setSelected(enabled);
        Color text = selected ? table.getSelectionForeground() : table.getForeground();
        Color muted = selected ? text : UiPalette.muted();
        title.setForeground(enabled ? text : muted);
        subtitle.setForeground(muted);
        if (!enabled) subtitle.setText("Off · " + subtitle.getText());
        row.setBackground(selected ? table.getSelectionBackground() : table.getBackground());
        return row;
    }
}
