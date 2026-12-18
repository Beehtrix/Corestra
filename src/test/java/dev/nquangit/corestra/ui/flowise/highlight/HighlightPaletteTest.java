package dev.nquangit.corestra.ui.flowise.highlight;

import dev.nquangit.corestra.flow.FlowDefinition;
import dev.nquangit.corestra.flow.FlowStep;
import dev.nquangit.corestra.flow.StoredRequestTemplate;
import dev.nquangit.corestra.flow.rule.ExtractRule;
import dev.nquangit.corestra.flow.rule.InjectRule;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static dev.nquangit.corestra.ui.flowise.highlight.RuleHighlighterTest.ex;
import static dev.nquangit.corestra.ui.flowise.highlight.RuleHighlighterTest.inj;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HighlightPaletteTest {
    private static final StoredRequestTemplate REQUEST =
            new StoredRequestTemplate("GET", "https", "app", 443, "/", List.of(), "");

    private static FlowStep step(String id, List<ExtractRule> extracts, List<InjectRule> injects) {
        return new FlowStep(id, id, true, "", REQUEST, extracts, injects, List.of(), FlowStep.StepErrorStrategy.FAIL_FLOW);
    }

    @Test
    void coloursFollowFirstAppearanceInTheFlowAndStayStableAcrossSteps() {
        FlowDefinition flow = new FlowDefinition("f", "flow", "", true, List.of(
                step("s1", List.of(ex("csrf", ExtractRule.ExtractorType.HEADER, "X-Csrf")), List.of()),
                step("s2", List.of(ex("code", ExtractRule.ExtractorType.HEADER, "Location")),
                        List.of(inj("csrf", InjectRule.Target.REQUEST_HEADER, "X-Csrf"))),
                step("s3", List.of(ex("token", ExtractRule.ExtractorType.HEADER, "X-Token")),
                        List.of(inj("code", InjectRule.Target.REQUEST_QUERY_PARAMETER, "code")))), null, null, null);
        Map<String, Integer> order = HighlightPalette.order(flow);
        assertEquals(Map.of("csrf", 0, "code", 1, "token", 2), order);
        // Adding a step later in the flow never recolours the earlier variables.
        FlowDefinition longer = new FlowDefinition("f", "flow", "", true, List.of(flow.steps().get(0), flow.steps().get(1),
                flow.steps().get(2), step("s4", List.of(), List.of(inj("tenant", InjectRule.Target.REQUEST_HEADER, "X-T")))),
                null, null, null);
        assertEquals(1, HighlightPalette.index(HighlightPalette.order(longer), "code"));
        int unknown = HighlightPalette.index(order, "elsewhere");
        assertTrue(unknown >= 0 && unknown < HighlightPalette.LIGHT.length);
        assertEquals(unknown, HighlightPalette.index(order, "elsewhere"));
    }

    @Test
    void paletteIsReadableInLightAndDarkThemes() {
        int[] lightBackgrounds = {0xFFFFFF, 0xF6F7F8};
        int[] darkBackgrounds = {0x1E1F22, 0x2B2B2B, 0x2B2D30};
        int lightText = 0x1F2328;
        int darkText = 0xDFE1E5;
        for (int i = 0; i < HighlightPalette.LIGHT.length; i++) {
            for (int background : lightBackgrounds) {
                int light = HighlightPalette.LIGHT[i];
                assertTrue(HighlightPalette.contrast(light, background) >= 3.0, "light outline " + i);
                int fill = HighlightPalette.over(light, HighlightPalette.FILL_ALPHA, background);
                assertTrue(HighlightPalette.contrast(lightText, fill) >= 4.5, "light text on fill " + i);
            }
            for (int background : darkBackgrounds) {
                int dark = HighlightPalette.DARK[i];
                assertTrue(HighlightPalette.contrast(dark, background) >= 3.0, "dark outline " + i);
                int fill = HighlightPalette.over(dark, HighlightPalette.FILL_ALPHA, background);
                assertTrue(HighlightPalette.contrast(darkText, fill) >= 4.5,
                        "dark text on fill " + i + ": " + HighlightPalette.contrast(darkText, fill));
            }
        }
    }
}
