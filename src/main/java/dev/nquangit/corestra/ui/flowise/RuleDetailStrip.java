package dev.nquangit.corestra.ui.flowise;

import dev.nquangit.corestra.ui.component.UiPalette;
import dev.nquangit.corestra.ui.component.WrappedText;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.ScrollPaneConstants;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.util.List;
import java.util.stream.Collectors;

/** Collapsible label/value strip under a rule list showing every field of the selected rule, wrapped. */
final class RuleDetailStrip extends JPanel {
    private static final int MAX_HEIGHT = 150;
    /** Shared by every strip (remembered for the session); {@link #afterToggle} syncs the sibling strip. */
    private static boolean collapsed = true; // starts closed: the rule rows need the room at the default pane height

    Runnable afterToggle = () -> { };

    private final JButton toggle = new JButton();
    private final JPanel grid = new JPanel(new GridBagLayout());
    private final JScrollPane scroll = new JScrollPane(grid, ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED,
            ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER) {
        @Override public Dimension getPreferredSize() {
            Dimension size = super.getPreferredSize();
            return new Dimension(size.width, Math.min(MAX_HEIGHT, size.height));
        }
    };
    private String text = "";

    RuleDetailStrip() {
        super(new BorderLayout());
        setName("ruleDetailStrip");
        setBorder(BorderFactory.createMatteBorder(1, 0, 0, 0, UiPalette.hairline()));
        toggle.setBorderPainted(false);
        toggle.setContentAreaFilled(false);
        toggle.setFocusable(false);
        toggle.setHorizontalAlignment(JButton.LEFT);
        toggle.setMargin(new Insets(1, 2, 1, 2));
        toggle.setForeground(UiPalette.muted());
        toggle.addActionListener(event -> {
            collapsed = !collapsed;
            applyCollapsed();
            afterToggle.run();
        });
        grid.setBorder(BorderFactory.createEmptyBorder(2, 6, 4, 6));
        scroll.setBorder(BorderFactory.createEmptyBorder());
        scroll.getVerticalScrollBar().setUnitIncrement(12);
        add(toggle, BorderLayout.NORTH);
        add(scroll, BorderLayout.CENTER);
        showHint("Select a rule to see all of its fields.");
    }

    /** Shows {@code hint} in place of the fields. */
    void showHint(String hint) {
        show(List.of(new RuleRowText.Field("", hint)));
    }

    /** Shows the label/value pairs; values wrap. */
    void show(List<RuleRowText.Field> fields) {
        grid.removeAll();
        GridBagConstraints at = new GridBagConstraints();
        at.anchor = GridBagConstraints.NORTHWEST;
        at.insets = new Insets(1, 0, 1, 8);
        for (int row = 0; row < fields.size(); row++) {
            RuleRowText.Field field = fields.get(row);
            at.gridy = row;
            at.gridx = 0;
            at.weightx = 0;
            at.fill = GridBagConstraints.NONE;
            JLabel label = new JLabel(field.label());
            label.setForeground(UiPalette.muted());
            grid.add(label, at);
            at.gridx = 1;
            at.weightx = 1;
            at.fill = GridBagConstraints.HORIZONTAL;
            WrappedText value = new WrappedText(field.value(), 200);
            if (field.label().isEmpty()) value.setForeground(UiPalette.muted());
            grid.add(value, at);
        }
        text = fields.stream().map(field -> field.label().isEmpty() ? field.value() : field.label() + ": " + field.value())
                .collect(Collectors.joining("\n"));
        applyCollapsed();
    }

    /** The shown fields as "Label: value" lines; for tests. */
    String text() {
        return text;
    }

    void applyCollapsed() {
        toggle.setText(collapsed ? "▸ Details" : "▾ Details");
        scroll.setVisible(!collapsed);
        revalidate();
        repaint();
    }
}
