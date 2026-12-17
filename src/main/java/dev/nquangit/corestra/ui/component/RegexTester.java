package dev.nquangit.corestra.ui.component;

import javax.swing.BorderFactory;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.text.BadLocationException;
import javax.swing.text.DefaultHighlighter;
import javax.swing.text.Document;
import javax.swing.text.PlainDocument;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Insets;
import java.awt.RenderingHints;
import java.awt.geom.Rectangle2D;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * Tries a Java regex against editable sample lines: each line gets ✓/✗ in the gutter and its matched span
 * highlighted, refreshed as you type. Used by {@link RegexField}'s ⚗ popover; usable alone.
 *
 * <pre>{@code
 * RegexTester tester = new RegexTester(null, recentPaths);   // own pattern field
 * tester.setMode(RegexEval.Mode.MATCHES);
 * }</pre>
 */
public final class RegexTester extends JPanel {
    private final JTextField pattern;
    private final JTextArea samples = new JTextArea(6, 40);
    private final JLabel status = new JLabel(" ");
    private final Gutter gutter = new Gutter();
    private RegexEval.Mode mode = RegexEval.Mode.FIND;
    private List<RegexEval.Result> results = List.of();
    private boolean refreshQueued;

    /**
     * @param patternDocument document to share with an existing pattern field ({@code null} = a fresh one)
     * @param initialSamples  starting sample lines
     */
    public RegexTester(Document patternDocument, List<String> initialSamples) {
        super(new BorderLayout(0, 4));
        setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));
        pattern = new JTextField(patternDocument != null ? patternDocument : new PlainDocument(), null, 40);
        Font mono = monospace();
        pattern.setFont(mono);
        pattern.getAccessibleContext().setAccessibleName("Pattern");
        samples.setFont(mono);
        samples.getAccessibleContext().setAccessibleName("Sample lines");
        samples.setToolTipText("One sample per line (paths, header values, …)");
        setSamples(initialSamples);

        JPanel top = new JPanel(new BorderLayout(6, 2));
        top.setOpaque(false);
        JLabel label = new JLabel("Pattern");
        label.setLabelFor(pattern);
        top.add(label, BorderLayout.WEST);
        top.add(pattern, BorderLayout.CENTER);
        top.add(status, BorderLayout.SOUTH);
        add(top, BorderLayout.NORTH);

        JScrollPane scroll = new JScrollPane(samples);
        scroll.setRowHeaderView(gutter);
        add(scroll, BorderLayout.CENTER);

        DocumentListener refresh = new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent e) {
                queueRefresh();
            }

            @Override
            public void removeUpdate(DocumentEvent e) {
                queueRefresh();
            }

            @Override
            public void changedUpdate(DocumentEvent e) {
            }
        };
        pattern.getDocument().addDocumentListener(refresh);
        samples.getDocument().addDocumentListener(refresh);
        refresh();
    }

    /** {@link RegexEval.Mode#FIND} (default) or {@link RegexEval.Mode#MATCHES}. */
    public void setMode(RegexEval.Mode mode) {
        this.mode = Objects.requireNonNull(mode, "mode");
        refresh();
    }

    /** Replaces the sample lines. */
    public void setSamples(List<String> lines) {
        samples.setText(String.join("\n", lines == null ? List.of() : lines));
        samples.setCaretPosition(0);
    }

    /** The sample lines as edited. */
    public List<String> getSamples() {
        return Arrays.asList(samples.getText().split("\n", -1));
    }

    /** The pattern field (shares its document when one was given). */
    public JTextField patternField() {
        return pattern;
    }

    /** The sample editor, e.g. to give it focus. */
    public JTextArea samplesArea() {
        return samples;
    }

    private void queueRefresh() {
        if (refreshQueued) return;
        refreshQueued = true;
        SwingUtilities.invokeLater(() -> {
            refreshQueued = false;
            refresh();
        });
    }

    private void refresh() {
        String regex = pattern.getText();
        RegexEval.Compiled compiled = RegexEval.compile(regex);
        Pattern p = compiled.pattern();
        List<String> lines = getSamples();
        List<RegexEval.Result> out = new ArrayList<>(lines.size());
        int hits = 0;
        int timeouts = 0;
        DefaultHighlighter.DefaultHighlightPainter paint = new DefaultHighlighter.DefaultHighlightPainter(KitColors.okBackground());
        samples.getHighlighter().removeAllHighlights();
        for (int i = 0; i < lines.size(); i++) {
            RegexEval.Result r = lines.get(i).isEmpty() ? RegexEval.Result.NONE : RegexEval.test(p, lines.get(i), mode);
            out.add(r);
            if (r.matched()) hits++;
            if (r.timedOut()) timeouts++;
            if (r.matched() && r.end() > r.start()) {
                try {
                    int lineStart = samples.getLineStartOffset(i);
                    samples.getHighlighter().addHighlight(lineStart + r.start(), lineStart + r.end(), paint);
                } catch (BadLocationException ignored) {
                    // the line changed under us; the next refresh redraws it
                }
            }
        }
        results = out;
        if (!compiled.ok()) {
            status.setForeground(regex.isEmpty() ? KitColors.muted() : KitColors.bad());
            status.setText(regex.isEmpty() ? "Type a pattern" : compiled.error());
        } else {
            status.setForeground(timeouts > 0 ? KitColors.bad() : KitColors.muted());
            String scope = mode == RegexEval.Mode.MATCHES ? "whole line" : "anywhere in the line";
            status.setText(hits + " of " + lines.stream().filter(l -> !l.isEmpty()).count() + " lines match (" + scope + ")"
                    + (timeouts > 0 ? " · " + timeouts + " too slow to test" : ""));
        }
        gutter.revalidate();
        gutter.repaint();
    }

    private static Font monospace() {
        Font base = UIManager.getFont("TextField.font");
        int size = base != null ? base.getSize() : 12;
        return new Font(Font.MONOSPACED, Font.PLAIN, size);
    }

    /** ✓/✗ per sample line, aligned with the text area's rows. */
    private final class Gutter extends JComponent {
        Gutter() {
            setToolTipText("✓ matches · ✗ no match");
        }

        @Override
        public Dimension getPreferredSize() {
            return new Dimension(22, samples.getPreferredSize().height);
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g2.setColor(KitColors.bar());
            g2.fillRect(0, 0, getWidth(), getHeight());
            Font font = UIManager.getFont("Label.font");
            if (font == null) font = getFont();
            g2.setFont(font.deriveFont(Font.BOLD));
            FontMetrics fm = g2.getFontMetrics();
            String yes = font.canDisplay('✓') ? "✓" : "+";
            String no = font.canDisplay('✗') ? "✗" : "-";
            List<String> lines = getSamples();
            Insets in = samples.getInsets();
            for (int i = 0; i < results.size() && i < lines.size(); i++) {
                if (lines.get(i).isEmpty()) continue;
                RegexEval.Result r = results.get(i);
                Rectangle2D row;
                try {
                    row = samples.modelToView2D(samples.getLineStartOffset(i));
                } catch (BadLocationException e) {
                    continue;
                }
                if (row == null) continue;
                String mark = r.timedOut() ? "!" : r.matched() ? yes : no;
                g2.setColor(r.timedOut() ? KitColors.bad() : r.matched() ? KitColors.ok() : KitColors.muted());
                int y = (int) row.getY() + ((int) row.getHeight() - fm.getHeight()) / 2 + fm.getAscent();
                g2.drawString(mark, (getWidth() - fm.stringWidth(mark)) / 2, Math.max(y, in.top + fm.getAscent()));
            }
            g2.dispose();
        }
    }
}
