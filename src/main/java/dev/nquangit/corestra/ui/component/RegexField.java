package dev.nquangit.corestra.ui.component;

import javax.swing.JButton;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import javax.swing.border.AbstractBorder;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Insets;
import java.util.List;
import java.util.Objects;
import java.util.function.Supplier;

/**
 * A text field for a Java regex (inline flags such as {@code (?i)} work) with live syntax validation and a ⚗ button
 * that opens a {@link RegexTester} popover over caller-supplied sample lines. An empty pattern counts as valid
 * (callers decide what "none" means). Invalid patterns get the bad-tone outline and the error as tooltip.
 *
 * <pre>{@code
 * RegexField paths = new RegexField(30);
 * paths.setSamples(() -> recentPaths());
 * paths.textField().getDocument().addDocumentListener(...);   // save on change
 * }</pre>
 */
public final class RegexField extends JPanel {
    private final JTextField field;
    private final JButton test;
    private Supplier<List<String>> samples = List::of;
    private RegexEval.Mode mode = RegexEval.Mode.FIND;
    private String error;
    private String baseTooltip;

    public RegexField(int columns) {
        super(new BorderLayout(4, 0));
        setOpaque(false);
        field = new JTextField(columns);
        Font base = UIManager.getFont("TextField.font");
        field.setFont(new Font(Font.MONOSPACED, Font.PLAIN, base != null ? base.getSize() : 12));
        String glyph = field.getFont().canDisplay('⚗') || new JButton().getFont().canDisplay('⚗') ? "⚗ Test" : "Test";
        test = StyledButton.neutral(glyph);
        test.setToolTipText("Test this pattern against sample lines");
        test.getAccessibleContext().setAccessibleName("Test pattern");
        test.addActionListener(e -> openTester());
        setBorder(new Outline());
        add(field, BorderLayout.CENTER);
        add(test, BorderLayout.EAST);
        field.getDocument().addDocumentListener(new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent e) {
                validatePattern();
            }

            @Override
            public void removeUpdate(DocumentEvent e) {
                validatePattern();
            }

            @Override
            public void changedUpdate(DocumentEvent e) {
            }
        });
    }

    /** The pattern text field (listen to its document to save on change). */
    public JTextField textField() {
        return field;
    }

    public String getText() {
        return field.getText();
    }

    public void setText(String text) {
        field.setText(text);
        field.setCaretPosition(0);
    }

    /** Lines the tester starts with (e.g. recent paths), read each time it opens. */
    public void setSamples(Supplier<List<String>> samples) {
        this.samples = Objects.requireNonNull(samples, "samples");
    }

    /** {@link RegexEval.Mode#FIND} (default) or {@link RegexEval.Mode#MATCHES}, as the caller evaluates it. */
    public void setMode(RegexEval.Mode mode) {
        this.mode = Objects.requireNonNull(mode, "mode");
    }

    /** {@code true} when the pattern is empty or compiles. */
    public boolean isPatternValid() {
        return error == null;
    }

    /** The syntax error, or {@code null}. */
    public String error() {
        return error;
    }

    @Override
    public void setToolTipText(String text) {
        baseTooltip = text;
        field.setToolTipText(Tooltips.text(error != null ? "Invalid regex: " + error : text));
    }

    @Override
    public Dimension getMaximumSize() {
        return new Dimension(Integer.MAX_VALUE, getPreferredSize().height);
    }

    @Override
    public void setEnabled(boolean enabled) {
        super.setEnabled(enabled);
        field.setEnabled(enabled);
        test.setEnabled(enabled);
    }

    private void validatePattern() {
        String text = field.getText();
        error = text.isEmpty() ? null : RegexEval.compile(text).error();
        field.setToolTipText(Tooltips.text(error != null ? "Invalid regex: " + error : baseTooltip));
        field.getAccessibleContext().setAccessibleDescription(error);
        repaint();
    }

    private void openTester() {
        RegexTester tester = new RegexTester(field.getDocument(), samples.get());
        tester.setMode(mode);
        JPopupMenu popup = new JPopupMenu();
        popup.setLayout(new BorderLayout());
        popup.add(tester, BorderLayout.CENTER);
        UiPolish.apply(tester);
        Dimension size = tester.getPreferredSize();
        popup.setPopupSize(Math.max(getWidth(), Math.max(460, size.width)), Math.max(220, size.height));
        popup.show(this, 0, getHeight());
        SwingUtilities.invokeLater(() -> tester.samplesArea().requestFocusInWindow());
    }

    /** Bad-tone outline while the pattern does not compile; same insets either way so nothing shifts. */
    private final class Outline extends AbstractBorder {
        @Override
        public Insets getBorderInsets(Component c, Insets insets) {
            insets.set(1, 1, 1, 1);
            return insets;
        }

        @Override
        public void paintBorder(Component c, Graphics g, int x, int y, int w, int h) {
            if (error == null) return;
            g.setColor(KitColors.bad());
            g.drawRect(x, y, w - 1, h - 1);
        }
    }
}
