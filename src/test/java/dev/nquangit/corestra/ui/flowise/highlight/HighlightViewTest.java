package dev.nquangit.corestra.ui.flowise.highlight;

import dev.nquangit.corestra.flow.rule.ExtractRule;
import dev.nquangit.corestra.flow.rule.InjectRule;
import dev.nquangit.corestra.http.extract.HttpMessageSnapshot;
import dev.nquangit.corestra.ui.flowise.highlight.RuleHighlighter.Span;
import org.junit.jupiter.api.Test;

import javax.swing.JLabel;
import javax.swing.SwingUtilities;
import javax.swing.text.Highlighter;
import java.awt.Component;
import java.awt.Font;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static dev.nquangit.corestra.ui.flowise.highlight.RuleHighlighterTest.ex;
import static dev.nquangit.corestra.ui.flowise.highlight.RuleHighlighterTest.inj;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HighlightViewTest {
    private static final Font FONT = new Font(Font.MONOSPACED, Font.PLAIN, 12);

    @Test
    void longLinesWrapByCharacterWithContinuationMarksAndPhantomLines() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            String jwt = "eyJ" + "A".repeat(400);
            HttpMessageSnapshot request = new HttpMessageSnapshot("GET /cb HTTP/1.1",
                    List.of("Host: app", "Authorization: Bearer " + jwt), "");
            var result = RuleHighlighter.highlight(request, List.of(), List.of(
                    inj("token", InjectRule.Target.REQUEST_HEADER, "Authorization"),
                    inj("tenant", InjectRule.Target.REQUEST_HEADER, "X-Tenant")), Map.of("token", "Bearer x"));
            HighlightView view = new HighlightView("request", () -> FONT);
            view.show(HighlightView.model(result, Map.of()));
            view.textPane().setSize(240, 4000);

            String text = view.textPane().getText();
            assertEquals("GET /cb HTTP/1.1\nHost: app\nAuthorization: Bearer " + jwt + "\nX-Tenant: {{tenant}}\n\n", text);
            List<String> labels = view.gutterLabels();
            assertEquals("1", labels.get(0));
            assertEquals("2", labels.get(1));
            assertEquals("3", labels.get(2));
            assertTrue(labels.get(3).equals("↩"), "the JWT line wraps: " + labels);
            int phantom = labels.indexOf("+");
            assertTrue(phantom > 3, labels.toString());
            assertTrue(labels.subList(3, phantom).stream().allMatch("↩"::equals), labels.toString());
            assertEquals(List.of("4", "5"), labels.subList(phantom + 1, labels.size()));

            Highlighter.Highlight[] highlights = view.textPane().getHighlighter().getHighlights();
            assertEquals(2, highlights.length);
            assertEquals("Bearer " + jwt, text.substring(highlights[0].getStartOffset(), highlights[0].getEndOffset()));
            assertEquals("X-Tenant: {{tenant}}", text.substring(highlights[1].getStartOffset(), highlights[1].getEndOffset()));
        });
    }

    @Test
    void legendCountsVariablesAndFocusedRuleWithoutLocationShowsBanner() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            HttpMessageSnapshot response = new HttpMessageSnapshot("HTTP/1.1 200 OK",
                    List.of("Content-Type: application/json"), "{\"a\":{\"id\":\"1\"},\"b\":{\"id\":\"2\"}}");
            var result = RuleHighlighter.highlight(response, List.of(
                    ex("id", ExtractRule.ExtractorType.JSON_PATH, "$..id"),
                    ex("gone", ExtractRule.ExtractorType.HEADER, "X-Gone")), List.of(), Map.of());
            HighlightView view = new HighlightView("response", () -> FONT);
            List<Span> clicked = new ArrayList<>();
            view.setOnSpanClicked(clicked::add);
            view.show(HighlightView.model(result, Map.of("id", 0)));

            List<String> chips = Arrays.stream(view.legendPanel().getComponents())
                    .map(c -> ((JLabel) c).getText()).toList();
            assertEquals(List.of("■ id ×2", "⚠ gone: no match"), chips);
            assertTrue(view.textPane().getText().contains("\"id\": \"1\""), "JSON is pretty-printed");

            view.focusRules(Set.of("e-gone"));
            assertTrue(view.bannerLabel().isVisible());
            assertTrue(view.bannerLabel().getText().startsWith("⚠ gone: no match in this response"),
                    view.bannerLabel().getText());
            view.focusRules(Set.of("e-id"));
            assertFalse(view.bannerLabel().isVisible());

            Component chip = view.legendPanel().getComponent(0);
            for (var listener : chip.getMouseListeners()) {
                listener.mouseClicked(new java.awt.event.MouseEvent(chip, java.awt.event.MouseEvent.MOUSE_CLICKED,
                        0, 0, 1, 1, 1, false));
            }
            assertEquals("e-id", clicked.getFirst().ruleId());
        });
    }

    @Test
    void narrowLegendWrapsInsteadOfRunningUnderFind() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            HttpMessageSnapshot response = new HttpMessageSnapshot("HTTP/1.1 200 OK", List.of(), "{}");
            List<ExtractRule> rules = new ArrayList<>();
            for (int i = 0; i < 8; i++) rules.add(ex("variable_number_" + i, ExtractRule.ExtractorType.HEADER, "X-H" + i));
            HighlightView view = new HighlightView("response", () -> FONT);
            view.show(HighlightView.model(RuleHighlighter.highlight(response, rules, List.of(), Map.of()), Map.of()));
            view.setSize(420, 300);
            layoutTree(view); layoutTree(view); // twice: the wrapped legend's height depends on its width
            var legend = view.legendPanel();
            var search = view.searchField();
            assertTrue(legend.getHeight() > legend.getComponent(0).getHeight() * 2, "chips wrap onto more lines");
            int legendRight = SwingUtilities.convertPoint(legend, legend.getWidth(), 0, view).x;
            int searchLeft = SwingUtilities.convertPoint(search, 0, 0, view).x;
            assertTrue(searchLeft >= legendRight, legendRight + " > " + searchLeft);
        });
    }

    private static void layoutTree(Component c) {
        c.doLayout();
        if (c instanceof java.awt.Container k) for (Component child : k.getComponents()) layoutTree(child);
    }

    @Test
    void searchCountsMatchesAndLargeBodiesShowTheNotice() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            HttpMessageSnapshot response = new HttpMessageSnapshot("HTTP/1.1 200 OK", List.of("X-A: token"),
                    "token=1&TOKEN=2");
            HighlightView view = new HighlightView("response", () -> FONT);
            view.show(HighlightView.model(RuleHighlighter.highlight(response, List.of(), List.of(), Map.of()), Map.of()));
            view.searchField().setText("token");
            assertEquals("1 / 3", view.searchCountText());
            assertFalse(view.noticeLabel().isVisible());

            HttpMessageSnapshot big = new HttpMessageSnapshot("HTTP/1.1 200 OK", List.of(),
                    "x".repeat(RuleHighlighter.MAX_BODY + 1));
            view.show(HighlightView.model(RuleHighlighter.highlight(big, List.of(), List.of(), Map.of()), Map.of()));
            assertTrue(view.noticeLabel().isVisible());
            assertEquals("0 results", view.searchCountText());
        });
    }
}
