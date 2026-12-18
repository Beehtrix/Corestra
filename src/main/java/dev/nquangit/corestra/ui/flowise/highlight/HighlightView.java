package dev.nquangit.corestra.ui.flowise.highlight;

import dev.nquangit.corestra.ui.component.Tooltips;
import dev.nquangit.corestra.ui.component.StyledButton;
import dev.nquangit.corestra.ui.component.UiPalette;
import dev.nquangit.corestra.ui.flowise.highlight.HighlightText.Display;
import dev.nquangit.corestra.ui.flowise.highlight.HighlightText.Placed;
import dev.nquangit.corestra.ui.flowise.highlight.RuleHighlighter.Kind;
import dev.nquangit.corestra.ui.flowise.highlight.RuleHighlighter.Result;
import dev.nquangit.corestra.ui.flowise.highlight.RuleHighlighter.Span;

import javax.swing.AbstractAction;
import javax.swing.BorderFactory;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.JTextPane;
import javax.swing.KeyStroke;
import javax.swing.Timer;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.text.AbstractDocument;
import javax.swing.text.BadLocationException;
import javax.swing.text.BoxView;
import javax.swing.text.ComponentView;
import javax.swing.text.DefaultStyledDocument;
import javax.swing.text.Element;
import javax.swing.text.Highlighter;
import javax.swing.text.IconView;
import javax.swing.text.JTextComponent;
import javax.swing.text.LabelView;
import javax.swing.text.LayeredHighlighter;
import javax.swing.text.ParagraphView;
import javax.swing.text.Position;
import javax.swing.text.SimpleAttributeSet;
import javax.swing.text.StyleConstants;
import javax.swing.text.StyledEditorKit;
import javax.swing.text.Utilities;
import javax.swing.text.View;
import javax.swing.text.ViewFactory;
import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.event.ActionEvent;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.Rectangle2D;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Read-only message view of the Flowise "Highlight" mode: where a step's extract rules read and its inject rules write.
 *
 * <p>Extract = filled background in the variable's colour with a darker underline; inject = dashed outline; a rule that
 * adds something shows its phantom text (italic) in its real place; red = a variable without a value. Long lines wrap
 * by character; the gutter shows message line numbers, {@code ↩} on continuation rows, {@code +} on phantom lines and a
 * coloured marker per highlighted line (details in its tooltip). The legend lists every variable; clicking a chip
 * focuses it. Ctrl+F searches (Burp's own search is not available here). Raw values are shown unmasked.</p>
 */
public final class HighlightView extends JPanel {
    private static final String FIND_ACTION = "corestraHighlightFind";

    /** Everything one side shows; built off the EDT by {@link #model}. */
    public record Model(Display display, List<Span> spans, String notice, Map<String, Integer> palette) {
        public static Model message(String text) {
            return new Model(new Display(text, List.of(), new int[] {0}, false), List.of(), null, Map.of());
        }
    }

    private final String side;
    private final Supplier<Font> font;
    private final JPanel legend = new JPanel(new dev.nquangit.corestra.ui.component.WrapLayout(FlowLayout.LEFT, 8, 2)); // wraps, never under Find
    private final JLabel banner = toneLabel(UiPalette.Tone.WARN);
    private final JLabel notice = toneLabel(UiPalette.Tone.INFO);
    private final JTextField search = new JTextField(8);
    private final JLabel searchCount = new JLabel();
    private final JTextPane text = new JTextPane() {
        @Override public String getToolTipText(MouseEvent event) { return Tooltips.text(tooltipAt(event)); }
        @Override public boolean getScrollableTracksViewportWidth() { return true; } // wrap
    };
    private final Gutter gutter = new Gutter();
    private Model model = Model.message("");
    private final List<Object> ruleTags = new ArrayList<>();
    private final List<Object> searchTags = new ArrayList<>();
    private List<int[]> matches = List.of();
    private int currentMatch = -1;
    private Set<String> focusedRules = Set.of();
    private String focusedVariable;
    private String hoveredRule;
    private boolean flashOff;
    private Timer flashTimer;
    private Consumer<Span> onSpanClicked = span -> { };

    public HighlightView(String side, Supplier<Font> font) {
        super(new BorderLayout());
        this.side = side;
        this.font = font;
        text.setEditorKit(new WrapKit());
        text.setEditable(false);
        text.setToolTipText(""); // enables getToolTipText(MouseEvent)
        text.addMouseListener(new MouseAdapter() {
            @Override public void mouseClicked(MouseEvent event) {
                Placed hit = at(event.getPoint());
                if (hit != null && event.getClickCount() == 1 && text.getSelectionStart() == text.getSelectionEnd()) {
                    focusRules(Set.of(hit.span().ruleId()));
                    onSpanClicked.accept(hit.span());
                }
            }
        });
        text.addMouseMotionListener(new MouseAdapter() {
            @Override public void mouseMoved(MouseEvent event) {
                text.setCursor(Cursor.getPredefinedCursor(at(event.getPoint()) == null ? Cursor.TEXT_CURSOR : Cursor.HAND_CURSOR));
            }
        });
        text.addComponentListener(new ComponentAdapter() {
            @Override public void componentResized(ComponentEvent event) {
                gutter.revalidate();
                gutter.repaint();
            }
        });

        installSearch();
        JPanel searchBar = new JPanel(new FlowLayout(FlowLayout.RIGHT, 3, 1));
        searchBar.add(search);
        StyledButton previous = StyledButton.icon("↑", "Previous match (Shift+Enter)");
        StyledButton next = StyledButton.icon("↓", "Next match (Enter)");
        previous.addActionListener(event -> step(-1));
        next.addActionListener(event -> step(1));
        searchBar.add(previous);
        searchBar.add(next);
        searchBar.add(searchCount);
        JPanel top = new JPanel(new BorderLayout());
        top.add(legend, BorderLayout.CENTER);
        top.add(searchBar, BorderLayout.EAST);
        JPanel north = new JPanel(new BorderLayout());
        north.add(top, BorderLayout.NORTH);
        north.add(notice, BorderLayout.CENTER);
        north.add(banner, BorderLayout.SOUTH);
        add(north, BorderLayout.NORTH);
        JScrollPane scroll = new JScrollPane(text);
        scroll.setRowHeaderView(gutter);
        scroll.setBorder(BorderFactory.createEmptyBorder());
        add(scroll, BorderLayout.CENTER);

        getActionMap().put(FIND_ACTION, new AbstractAction() {
            @Override public void actionPerformed(ActionEvent event) { focusSearch(); }
        });
        // Ctrl+F is the standard find key of a text view (like Ctrl+C), not a Corestra command key.
        getInputMap(WHEN_ANCESTOR_OF_FOCUSED_COMPONENT).put(
                KeyStroke.getKeyStroke(KeyEvent.VK_F, java.awt.GraphicsEnvironment.isHeadless() ? InputEvent.CTRL_DOWN_MASK
                        : java.awt.Toolkit.getDefaultToolkit().getMenuShortcutKeyMaskEx()), FIND_ACTION);
    }

    /** Builds the model of one side (pure; call it off the EDT). */
    public static Model model(Result result, Map<String, Integer> palette) {
        return new Model(HighlightText.build(result, true), result.spans(), result.notice(), Map.copyOf(palette));
    }

    /** Receives the span (and so the rule) the user clicked in the text, the gutter or the legend. */
    public void setOnSpanClicked(Consumer<Span> handler) {
        onSpanClicked = handler == null ? span -> { } : handler;
    }

    /** Shows a model; keeps the focused rules, the focused variable when it is still present, and the search. */
    public void show(Model next) {
        model = Objects.requireNonNull(next, "model");
        Font editorFont = editorFont();
        DefaultStyledDocument document = new DefaultStyledDocument();
        SimpleAttributeSet base = new SimpleAttributeSet();
        StyleConstants.setFontFamily(base, editorFont.getFamily());
        StyleConstants.setFontSize(base, editorFont.getSize());
        try {
            document.insertString(0, next.display().text(), base);
        } catch (BadLocationException impossible) {
            throw new IllegalStateException(impossible);
        }
        SimpleAttributeSet phantom = new SimpleAttributeSet();
        StyleConstants.setItalic(phantom, true);
        for (Placed placed : next.display().placed()) {
            if (placed.phantom()) document.setCharacterAttributes(placed.start(), placed.end() - placed.start(), phantom, false);
        }
        text.setDocument(document);
        if (focusedVariable != null && next.spans().stream().noneMatch(s -> focusedVariable.equals(s.variable()))) {
            focusedVariable = null;
        }
        notice.setText(Objects.requireNonNullElse(next.notice(), ""));
        notice.setVisible(next.notice() != null);
        rebuildLegend();
        addRuleTags();
        runSearch(false);
        updateBanner();
        gutter.revalidate();
        gutter.repaint();
        text.setCaretPosition(0);
    }

    /** Outlines the given rules' spans, scrolls to the first and flashes it; a banner names rules found nowhere here. */
    public void focusRules(Set<String> ruleIds) {
        focusedRules = ruleIds == null ? Set.of() : Set.copyOf(ruleIds);
        updateBanner();
        Placed first = model.display().placed().stream()
                .filter(p -> focusedRules.contains(p.span().ruleId())).findFirst().orElse(null);
        if (first != null) {
            scrollTo(first.start());
            flash();
        }
        text.repaint();
        gutter.repaint();
    }

    /** Tints the spans of the rule under the mouse in the rule tables (null = none). */
    public void hoverRule(String ruleId) {
        if (Objects.equals(hoveredRule, ruleId)) return;
        hoveredRule = ruleId;
        text.repaint();
    }

    /** Moves the keyboard focus to the search field (Ctrl+F). */
    public void focusSearch() {
        search.requestFocusInWindow();
        search.selectAll();
    }

    // ---------------------------------------------------------------- legend, banner

    private void rebuildLegend() {
        legend.removeAll();
        Map<String, List<Span>> byVariable = new LinkedHashMap<>();
        for (Span span : model.spans()) { // located variables in text order, then those found nowhere
            if (span.located()) byVariable.computeIfAbsent(span.variable(), k -> new ArrayList<>()).add(span);
        }
        for (Span span : model.spans()) {
            if (!span.located()) byVariable.computeIfAbsent(span.variable(), k -> new ArrayList<>()).add(span);
        }
        if (byVariable.isEmpty()) {
            JLabel none = new JLabel(model.display().text().isEmpty() ? "" : "No rules apply to this " + side + ".") {
                @Override public Color getForeground() { return UiPalette.muted(); }
            };
            legend.add(none);
        }
        for (var entry : byVariable.entrySet()) {
            String variable = entry.getKey();
            List<Span> spans = entry.getValue();
            long located = spans.stream().filter(Span::located).count();
            boolean noMatch = located == 0;
            boolean missing = spans.stream().anyMatch(s -> s.kind() == Kind.INJECT_MISSING);
            boolean extract = spans.stream().anyMatch(s -> s.kind() == Kind.EXTRACT);
            String mark = noMatch ? "⚠ " : extract ? "■ " : "▢ ";
            String suffix = noMatch ? ": no match" : (located > 1 ? " ×" + located : "") + (missing ? " (missing)" : "");
            int index = HighlightPalette.index(model.palette(), variable);
            JLabel chip = new JLabel(mark + variable + suffix) {
                @Override public Color getForeground() {
                    return noMatch ? UiPalette.Tone.WARN.foreground()
                            : missing ? UiPalette.Tone.BAD.foreground() : HighlightPalette.strong(index);
                }
            };
            chip.setBorder(BorderFactory.createEmptyBorder(1, 3, 1, 3));
            chip.setOpaque(false);
            chip.setToolTipText(Tooltips.text(describe(spans.getFirst()) + (variable.equals(focusedVariable) ? "  (click to show all)" : "")));
            chip.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            chip.addMouseListener(new MouseAdapter() {
                @Override public void mouseClicked(MouseEvent event) {
                    focusedVariable = variable.equals(focusedVariable) ? null : variable;
                    rebuildLegend();
                    text.repaint();
                    gutter.repaint();
                    if (focusedVariable != null) {
                        Span first = spans.getFirst();
                        focusRules(Set.of(first.ruleId()));
                        onSpanClicked.accept(first);
                    }
                }
            });
            if (variable.equals(focusedVariable)) {
                chip.setBorder(BorderFactory.createCompoundBorder(
                        BorderFactory.createMatteBorder(0, 0, 2, 0, UiPalette.accent()), BorderFactory.createEmptyBorder(1, 3, 0, 3)));
            }
            legend.add(chip);
        }
        legend.revalidate();
        legend.repaint();
    }

    private void updateBanner() {
        List<String> notHere = new ArrayList<>();
        for (Span span : model.spans()) {
            String line = "⚠ " + span.variable() + ": no match in this " + side + " (" + span.detail() + ")";
            if (focusedRules.contains(span.ruleId()) && !span.located() && !notHere.contains(line)) notHere.add(line);
        }
        banner.setVisible(!notHere.isEmpty());
        banner.setText(String.join("  ·  ", notHere));
        revalidate();
    }

    // ---------------------------------------------------------------- highlights

    private void addRuleTags() {
        Highlighter highlighter = text.getHighlighter();
        ruleTags.forEach(highlighter::removeHighlight);
        ruleTags.clear();
        for (Placed placed : model.display().placed()) {
            try {
                ruleTags.add(highlighter.addHighlight(placed.start(), placed.end(), new RulePainter(placed)));
            } catch (BadLocationException stale) {
                // the document was replaced meanwhile
            }
        }
    }

    private void flash() {
        if (flashTimer != null) flashTimer.stop();
        int[] ticks = {0};
        flashTimer = new Timer(170, event -> {
            flashOff = ticks[0] % 2 == 0;
            ticks[0]++;
            text.repaint();
            if (ticks[0] >= 4) {
                flashOff = false;
                ((Timer) event.getSource()).stop();
                text.repaint();
            }
        });
        flashTimer.start();
    }

    private void scrollTo(int offset) {
        try {
            Rectangle2D view = text.modelToView2D(offset);
            if (view != null) {
                Rectangle target = view.getBounds();
                target.grow(0, 48);
                text.scrollRectToVisible(target);
            }
        } catch (BadLocationException stale) {
            // offset from a replaced document: nothing to scroll to
        }
    }

    /** Extract: filled + underline; inject: dashed outline; missing: red; focused: accent outline; dims others. */
    private final class RulePainter extends LayeredHighlighter.LayerPainter {
        private final Placed placed;

        RulePainter(Placed placed) {
            this.placed = placed;
        }

        @Override public void paint(Graphics g, int p0, int p1, Shape bounds, JTextComponent c) { }

        @Override
        public Shape paintLayer(Graphics graphics, int p0, int p1, Shape bounds, JTextComponent c, View view) {
            Rectangle r;
            if (p0 == view.getStartOffset() && p1 == view.getEndOffset()) {
                r = bounds instanceof Rectangle rect ? rect : bounds.getBounds();
            } else {
                try {
                    Shape shape = view.modelToView(p0, Position.Bias.Forward, p1, Position.Bias.Backward, bounds);
                    r = shape instanceof Rectangle rect ? rect : shape.getBounds();
                } catch (BadLocationException stale) {
                    return null;
                }
            }
            if (r.width <= 0) return r;
            Graphics2D g = (Graphics2D) graphics.create();
            try {
                paintBox(g, r);
            } finally {
                g.dispose();
            }
            return r;
        }

        private void paintBox(Graphics2D g, Rectangle r) {
            Span span = placed.span();
            boolean dim = focusedVariable != null && !focusedVariable.equals(span.variable());
            int index = HighlightPalette.index(model.palette(), span.variable());
            boolean missing = span.kind() == Kind.INJECT_MISSING;
            Color strong = missing ? UiPalette.Tone.BAD.foreground() : HighlightPalette.strong(index);
            if (dim) strong = new Color(strong.getRed(), strong.getGreen(), strong.getBlue(), 70);
            int x = r.x;
            int y = r.y;
            int w = r.width;
            int h = r.height;
            if (span.kind() == Kind.EXTRACT) {
                g.setColor(HighlightPalette.fill(index, dim ? HighlightPalette.FILL_ALPHA / 3 : HighlightPalette.FILL_ALPHA));
                g.fillRect(x, y, w, h);
                g.setColor(strong);
                g.fillRect(x, y + h - 2, w, 2);
            } else {
                Color fill = missing ? UiPalette.Tone.BAD.background() : HighlightPalette.fill(index, 0x2A);
                g.setColor(dim ? new Color(fill.getRed(), fill.getGreen(), fill.getBlue(), 0x14) : fill);
                g.fillRect(x, y, w, h);
                g.setColor(strong);
                g.setStroke(new BasicStroke(1.2f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, 10f, new float[] {3f, 2f}, 0f));
                g.drawRect(x, y, w - 1, h - 1);
            }
            if (span.ruleId().equals(hoveredRule)) {
                Color accent = UiPalette.accent();
                g.setColor(new Color(accent.getRed(), accent.getGreen(), accent.getBlue(), 0x30));
                g.fillRect(x, y, w, h);
            }
            if (!flashOff && focusedRules.contains(span.ruleId())) {
                g.setColor(UiPalette.accent());
                g.setStroke(new BasicStroke(2f));
                g.drawRect(x, y, w - 1, h - 1);
            }
        }
    }

    private final class SearchPainter extends LayeredHighlighter.LayerPainter {
        private final boolean current;

        SearchPainter(boolean current) {
            this.current = current;
        }

        @Override public void paint(Graphics g, int p0, int p1, Shape bounds, JTextComponent c) { }

        @Override
        public Shape paintLayer(Graphics g, int p0, int p1, Shape bounds, JTextComponent c, View view) {
            Rectangle r;
            try {
                Shape shape = p0 == view.getStartOffset() && p1 == view.getEndOffset() ? bounds
                        : view.modelToView(p0, Position.Bias.Forward, p1, Position.Bias.Backward, bounds);
                r = shape.getBounds();
            } catch (BadLocationException stale) {
                return null;
            }
            Color warn = UiPalette.Tone.WARN.foreground();
            g.setColor(new Color(warn.getRed(), warn.getGreen(), warn.getBlue(), current ? 0x90 : 0x40));
            g.fillRect(r.x, r.y, r.width, r.height);
            return r;
        }
    }

    // ---------------------------------------------------------------- search

    private void installSearch() {
        search.putClientProperty("JTextField.placeholderText", "Find…");
        search.setToolTipText(Tooltips.text("Find in this " + side + " (Ctrl+F, Enter = next, Shift+Enter = previous, Esc = clear)"));
        search.getDocument().addDocumentListener(new DocumentListener() {
            @Override public void insertUpdate(DocumentEvent e) { runSearch(true); }
            @Override public void removeUpdate(DocumentEvent e) { runSearch(true); }
            @Override public void changedUpdate(DocumentEvent e) { runSearch(true); }
        });
        search.getInputMap(JComponent.WHEN_FOCUSED).put(KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, 0), "next");
        search.getInputMap(JComponent.WHEN_FOCUSED).put(KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, InputEvent.SHIFT_DOWN_MASK), "previous");
        search.getInputMap(JComponent.WHEN_FOCUSED).put(KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), "clear");
        search.getActionMap().put("next", new AbstractAction() {
            @Override public void actionPerformed(ActionEvent e) { step(1); }
        });
        search.getActionMap().put("previous", new AbstractAction() {
            @Override public void actionPerformed(ActionEvent e) { step(-1); }
        });
        search.getActionMap().put("clear", new AbstractAction() {
            @Override public void actionPerformed(ActionEvent e) {
                search.setText("");
                text.requestFocusInWindow();
            }
        });
    }

    private void runSearch(boolean jump) {
        Highlighter highlighter = text.getHighlighter();
        searchTags.forEach(highlighter::removeHighlight);
        searchTags.clear();
        matches = HighlightText.find(model.display().text(), search.getText());
        currentMatch = matches.isEmpty() ? -1 : Math.min(Math.max(currentMatch, 0), matches.size() - 1);
        if (jump && !matches.isEmpty()) currentMatch = 0;
        for (int i = 0; i < matches.size(); i++) {
            try {
                searchTags.add(highlighter.addHighlight(matches.get(i)[0], matches.get(i)[1], new SearchPainter(i == currentMatch)));
            } catch (BadLocationException stale) {
                // document replaced meanwhile
            }
        }
        searchCount.setText(search.getText().isEmpty() ? "" : matches.isEmpty() ? "0 results"
                : (currentMatch + 1) + " / " + matches.size());
        if (jump && currentMatch >= 0) scrollTo(matches.get(currentMatch)[0]);
        text.repaint();
    }

    private void step(int direction) {
        if (matches.isEmpty()) return;
        currentMatch = Math.floorMod(currentMatch + direction, matches.size());
        runSearch(false);
        scrollTo(matches.get(currentMatch)[0]);
    }

    // ---------------------------------------------------------------- hit testing, tooltips

    private Placed at(Point point) {
        int offset = text.viewToModel2D(point);
        try {
            Rectangle2D box = text.modelToView2D(offset);
            if (box == null || Math.abs(box.getCenterY() - point.y) > box.getHeight()) return null; // below the text
        } catch (BadLocationException stale) {
            return null;
        }
        Placed best = null;
        for (Placed placed : model.display().placed()) {
            if (offset >= placed.start() && offset < placed.end()
                    && (best == null || placed.end() - placed.start() < best.end() - best.start())) {
                best = placed;
            }
        }
        return best;
    }

    private String tooltipAt(MouseEvent event) {
        Placed hit = at(event.getPoint());
        return hit == null ? null : describe(hit.span());
    }

    static String describe(Span span) {
        String verb = switch (span.kind()) {
            case EXTRACT -> "extracts {{" + span.variable() + "}} from ";
            case INJECT, INJECT_MISSING -> "writes {{" + span.variable() + "}} · ";
            case NO_MATCH -> "{{" + span.variable() + "}} · ";
        };
        String value = span.value() == null ? (span.kind() == Kind.INJECT_MISSING ? "no value yet (missing)" : "none")
                : span.value().length() > 200 ? span.value().substring(0, 200) + "…" : span.value();
        return span.ruleName() + ": " + verb + span.detail() + " · value: " + value.replace('\n', ' ');
    }

    private Font editorFont() {
        Font supplied = font == null ? null : font.get();
        return supplied != null ? supplied : new Font(Font.MONOSPACED, Font.PLAIN, 12);
    }

    private static JLabel toneLabel(UiPalette.Tone tone) {
        JLabel label = new JLabel() {
            @Override public Color getForeground() { return tone.foreground(); }
            @Override public Color getBackground() { return tone.background(); }
        };
        label.setOpaque(true);
        label.setBorder(BorderFactory.createEmptyBorder(2, 6, 2, 6));
        label.setVisible(false);
        return label;
    }

    // ---------------------------------------------------------------- gutter

    /** Line numbers like Burp's editor, ↩ on wrapped rows, + on phantom lines, one marker per highlighted line. */
    private final class Gutter extends JComponent {
        private static final int MARK = 6;

        Gutter() {
            setToolTipText(""); // enables getToolTipText(MouseEvent)
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            addMouseListener(new MouseAdapter() {
                @Override public void mouseClicked(MouseEvent event) {
                    List<Placed> spans = spansOfRowAt(event.getY());
                    if (!spans.isEmpty()) {
                        focusRules(Set.of(spans.getFirst().span().ruleId()));
                        onSpanClicked.accept(spans.getFirst().span());
                    }
                }
            });
        }

        @Override public Dimension getPreferredSize() {
            FontMetrics metrics = getFontMetrics(editorFont());
            int digits = Math.max(2, String.valueOf(model.display().lineNumbers().length).length());
            return new Dimension(metrics.charWidth('0') * digits + 3 * (MARK + 2) + 10, text.getPreferredSize().height);
        }

        @Override public String getToolTipText(MouseEvent event) {
            List<Placed> spans = spansOfRowAt(event.getY());
            if (spans.isEmpty()) return null;
            List<String> parts = new ArrayList<>();
            for (Placed placed : spans) {
                String part = describe(placed.span());
                if (!parts.contains(part)) parts.add(part);
            }
            return Tooltips.text(String.join("   |   ", parts));
        }

        /** Spans that start on the logical line of the row at {@code y} (none for a continuation row). */
        private List<Placed> spansOfRowAt(int y) {
            int offset = text.viewToModel2D(new Point(0, y));
            Element root = text.getDocument().getDefaultRootElement();
            int line = root.getElementIndex(offset);
            List<Placed> out = new ArrayList<>();
            for (Placed placed : model.display().placed()) {
                if (root.getElementIndex(placed.start()) == line) out.add(placed);
            }
            return out;
        }

        @Override protected void paintComponent(Graphics graphics) {
            Graphics2D g = (Graphics2D) graphics.create();
            try {
                g.setColor(UiPalette.panel());
                Rectangle clip = g.getClipBounds();
                g.fillRect(clip.x, clip.y, clip.width, clip.height);
                g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
                g.setFont(editorFont());
                paintRows(g, clip);
            } finally {
                g.dispose();
            }
        }

        private void paintRows(Graphics2D g, Rectangle clip) {
            FontMetrics metrics = g.getFontMetrics();
            Element root = text.getDocument().getDefaultRootElement();
            int length = text.getDocument().getLength();
            int[] numbers = model.display().lineNumbers();
            Map<Integer, List<Placed>> marks = new LinkedHashMap<>();
            for (Placed placed : model.display().placed()) {
                marks.computeIfAbsent(root.getElementIndex(placed.start()), k -> new ArrayList<>()).add(placed);
            }
            int numberRight = getWidth() - 3 * (MARK + 2) - 6;
            try {
                int offset = Utilities.getRowStart(text, text.viewToModel2D(new Point(0, clip.y)));
                while (offset >= 0 && offset <= length) {
                    Rectangle2D row = text.modelToView2D(offset);
                    if (row == null || row.getY() > clip.y + clip.height) break;
                    int line = root.getElementIndex(offset);
                    boolean first = offset == root.getElement(line).getStartOffset();
                    String label = !first ? "↩" : line < numbers.length && numbers[line] == 0 ? "+" : line < numbers.length
                            ? String.valueOf(numbers[line]) : "";
                    g.setColor(UiPalette.muted());
                    int baseline = (int) row.getY() + metrics.getAscent() + (int) Math.max(0, (row.getHeight() - metrics.getHeight()) / 2);
                    if (label.equals("↩") && !g.getFont().canDisplay('↩')) label = "»"; // Burp's mono font may lack U+21A9
                    g.drawString(label, numberRight - metrics.stringWidth(label), baseline);
                    if (first) paintMarks(g, marks.getOrDefault(line, List.of()), numberRight + 4, (int) row.getY(), (int) row.getHeight());
                    int end = Utilities.getRowEnd(text, offset);
                    if (end < offset) break;
                    offset = end + 1;
                }
            } catch (BadLocationException stale) {
                // document replaced while painting; the next repaint draws the new one
            }
        }

        private void paintMarks(Graphics2D g, List<Placed> spans, int x, int y, int height) {
            List<String> seen = new ArrayList<>();
            for (Placed placed : spans) {
                Span span = placed.span();
                if (seen.contains(span.variable()) || seen.size() == 3) continue;
                seen.add(span.variable());
                boolean dim = focusedVariable != null && !focusedVariable.equals(span.variable());
                Color color = span.kind() == Kind.INJECT_MISSING ? UiPalette.Tone.BAD.foreground()
                        : HighlightPalette.strong(HighlightPalette.index(model.palette(), span.variable()));
                if (dim) color = new Color(color.getRed(), color.getGreen(), color.getBlue(), 70);
                int top = y + (height - MARK) / 2;
                g.setColor(color);
                if (span.kind() == Kind.EXTRACT) {
                    g.fillRect(x, top, MARK, MARK);
                } else {
                    g.drawRect(x, top, MARK - 1, MARK - 1);
                }
                if (focusedRules.contains(span.ruleId())) {
                    g.setColor(UiPalette.accent());
                    g.drawRect(x - 1, top - 1, MARK + 1, MARK + 1);
                }
                x += MARK + 2;
            }
        }
    }

    // ---------------------------------------------------------------- character wrap (like Burp's editor)

    /** Styled kit whose text views break anywhere, so a long token (JWT, URL) wraps instead of overflowing. */
    static final class WrapKit extends StyledEditorKit {
        private final ViewFactory factory = element -> {
            String kind = element.getName();
            if (AbstractDocument.ContentElementName.equals(kind)) return new WrapLabelView(element);
            if (AbstractDocument.ParagraphElementName.equals(kind)) return new ParagraphView(element);
            if (AbstractDocument.SectionElementName.equals(kind)) return new BoxView(element, View.Y_AXIS);
            if (StyleConstants.ComponentElementName.equals(kind)) return new ComponentView(element);
            if (StyleConstants.IconElementName.equals(kind)) return new IconView(element);
            return new LabelView(element);
        };

        @Override public ViewFactory getViewFactory() { return factory; }
    }

    private static final class WrapLabelView extends LabelView {
        WrapLabelView(Element element) {
            super(element);
        }

        @Override public float getMinimumSpan(int axis) {
            return axis == View.X_AXIS ? 0 : super.getMinimumSpan(axis);
        }

        @Override public int getBreakWeight(int axis, float pos, float len) {
            if (axis != View.X_AXIS) return super.getBreakWeight(axis, pos, len);
            checkPainter();
            int p0 = getStartOffset();
            int p1 = getGlyphPainter().getBoundedPosition(this, p0, pos, len);
            return p1 == p0 ? View.BadBreakWeight : View.GoodBreakWeight;
        }

        @Override public View breakView(int axis, int p0, float pos, float len) {
            if (axis != View.X_AXIS) return super.breakView(axis, p0, pos, len);
            checkPainter();
            int p1 = getGlyphPainter().getBoundedPosition(this, p0, pos, len);
            if (p0 == getStartOffset() && p1 == getEndOffset()) return this;
            return createFragment(p0, Math.max(p1, p0 + 1));
        }
    }

    // ---------------------------------------------------------------- test access

    JTextPane textPane() { return text; }

    JLabel bannerLabel() { return banner; }

    JLabel noticeLabel() { return notice; }

    JPanel legendPanel() { return legend; }

    JTextField searchField() { return search; }

    String searchCountText() { return searchCount.getText(); }

    /** Gutter label of every visual row, top to bottom (for tests). */
    List<String> gutterLabels() {
        List<String> labels = new ArrayList<>();
        Element root = text.getDocument().getDefaultRootElement();
        int[] numbers = model.display().lineNumbers();
        try {
            int offset = 0;
            int length = text.getDocument().getLength();
            while (offset <= length) {
                int line = root.getElementIndex(offset);
                boolean first = offset == root.getElement(line).getStartOffset();
                labels.add(!first ? "↩" : numbers[line] == 0 ? "+" : String.valueOf(numbers[line]));
                int end = Utilities.getRowEnd(text, offset);
                if (end < offset) break;
                offset = end + 1;
            }
        } catch (BadLocationException stale) {
            return labels;
        }
        return labels;
    }
}
