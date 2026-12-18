package dev.nquangit.corestra.ui.component;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JComponent;
import javax.swing.JEditorPane;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextPane;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import javax.swing.text.SimpleAttributeSet;
import javax.swing.text.StyleConstants;
import javax.swing.text.View;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;

/**
 * First-use screen of a workspace (no flow yet): bold title, muted guidance and a row of buttons, centred as one
 * block at any width. The guidance wraps at {@link #MAX_TEXT_WIDTH} at most, each line centred.
 */
public final class EmptyStateCard {
    /** Widest the guidance gets, so lines stay readable on wide windows. */
    public static final int MAX_TEXT_WIDTH = 620;

    private EmptyStateCard() {
    }

    /** Builds the card; {@code actions} are laid out in one centred row (the first is usually the primary button). */
    public static JPanel create(String title, String guidance, JComponent... actions) {
        JLabel heading = new JLabel(title, SwingConstants.CENTER);
        Font base = UIManager.getFont("Label.font");
        if (base != null) heading.setFont(base.deriveFont(Font.BOLD, base.getSize2D() + 2f));
        CenteredText hint = new CenteredText(guidance);
        hint.setName("emptyStateGuidance");
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.CENTER, 6, 0));
        buttons.setOpaque(false);
        for (JComponent action : actions) buttons.add(action);
        JPanel inner = new JPanel();
        inner.setLayout(new BoxLayout(inner, BoxLayout.Y_AXIS));
        inner.setOpaque(false);
        for (JComponent c : new JComponent[]{heading, hint, buttons}) c.setAlignmentX(0.5f);
        inner.add(heading);
        inner.add(Box.createVerticalStrut(6));
        inner.add(hint);
        inner.add(Box.createVerticalStrut(14));
        inner.add(buttons);
        JPanel panel = new JPanel(new GridBagLayout());
        panel.setBorder(BorderFactory.createEmptyBorder(24, 24, 24, 24));
        GridBagConstraints c = new GridBagConstraints();
        c.fill = GridBagConstraints.HORIZONTAL; // BoxLayout centres each child within the full width, up to its maximum
        c.weightx = 1;
        panel.add(inner, c);
        return panel;
    }

    /** Read-only wrapped text with every line centred (JTextArea can only left-align lines). */
    static final class CenteredText extends JTextPane {
        CenteredText(String text) {
            setEditable(false);
            setFocusable(false);
            setOpaque(false);
            setBorder(BorderFactory.createEmptyBorder());
            setMargin(new Insets(0, 0, 0, 0));
            putClientProperty(JEditorPane.HONOR_DISPLAY_PROPERTIES, Boolean.TRUE); // the component font styles the text
            setText(text);
            SimpleAttributeSet center = new SimpleAttributeSet();
            StyleConstants.setAlignment(center, StyleConstants.ALIGN_CENTER);
            getStyledDocument().setParagraphAttributes(0, getDocument().getLength(), center, false);
            restyle();
            ThemeChanges.onChange(this, this::restyle);
        }

        private void restyle() {
            Font font = UIManager.getFont("Label.font");
            if (font != null) setFont(font);
            setForeground(UiPalette.muted());
        }

        @Override public Dimension getPreferredSize() {
            if (getUI() == null) return super.getPreferredSize();
            int width = getWidth() > 0 ? Math.min(getWidth(), MAX_TEXT_WIDTH) : MAX_TEXT_WIDTH;
            Insets insets = getInsets();
            View view = getUI().getRootView(this);
            view.setSize(Math.max(1, width - insets.left - insets.right), Integer.MAX_VALUE);
            return new Dimension(width, (int) Math.ceil(view.getPreferredSpan(View.Y_AXIS)) + insets.top + insets.bottom);
        }

        /** The height follows the width it was given, so a new width asks for one more layout pass. */
        @Override public void setBounds(int x, int y, int width, int height) {
            boolean resized = width != getWidth();
            super.setBounds(x, y, width, height);
            if (resized) SwingUtilities.invokeLater(this::revalidate);
        }

        /** Any width, never shorter than its text: GridBagLayout lays out from minimum sizes on narrow cards. */
        @Override public Dimension getMinimumSize() { return new Dimension(0, getPreferredSize().height); }

        @Override public Dimension getMaximumSize() { return new Dimension(MAX_TEXT_WIDTH, getPreferredSize().height); }
    }
}
