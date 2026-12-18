package dev.nquangit.corestra.ui.flowise.highlight;

import dev.nquangit.corestra.flow.FlowDefinition;
import dev.nquangit.corestra.flow.FlowStep;
import dev.nquangit.corestra.flow.FlowStepEffective;
import dev.nquangit.corestra.flow.rule.ExtractRule;
import dev.nquangit.corestra.flow.rule.InjectRule;
import dev.nquangit.corestra.ui.component.UiTheme;

import java.awt.Color;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Variable colours of the Highlight view: a fixed 8-colour palette, assigned by the order in which each variable first
 * appears in the flow (step order; a step's inject rules before its extract rules), so one variable keeps one colour
 * on every step. Red is not in the palette: it means "missing". Orange is not either: it is the selection accent.
 */
public final class HighlightPalette {
    /** Strong colour (underline, outline, legend text) for light themes; ≥ 3:1 against white. */
    static final int[] LIGHT = {0x2F6FD6, 0x8E44AD, 0x23804B, 0x0B7F86, 0xC0307A, 0x7A6A00, 0x5258C7, 0x8B5A2B};
    /** Strong colour for dark themes; ≥ 3:1 against Burp's dark editor backgrounds. */
    static final int[] DARK = {0x6FA8FF, 0xC39BE8, 0x6FCF97, 0x4FD1C5, 0xF28AC0, 0xD9C35A, 0x9FA3FF, 0xD9A066};
    /** Fill alpha of an extract span (about a third). */
    static final int FILL_ALPHA = 0x55;

    private HighlightPalette() { }

    /** Palette index of every variable the flow's (effective) rules mention, by first appearance. */
    public static Map<String, Integer> order(FlowDefinition flow) {
        Map<String, Integer> order = new LinkedHashMap<>();
        if (flow == null) return order;
        for (FlowStep step : flow.steps()) {
            FlowStep effective = FlowStepEffective.of(flow, step);
            for (InjectRule rule : effective.injectRules()) {
                if (rule.valueSourceType() == InjectRule.ValueSourceType.VARIABLE) add(order, rule.valueSourceKey());
                rule.referencedVariableKeys().forEach(key -> add(order, key));
                if (rule.referencedVariableKeys().isEmpty()) add(order, rule.name());
            }
            for (ExtractRule rule : effective.extractRules()) add(order, rule.targetVariableName());
        }
        return order;
    }

    private static void add(Map<String, Integer> order, String variable) {
        if (variable != null && !variable.isBlank()) order.putIfAbsent(variable, order.size() % LIGHT.length);
    }

    /** Palette index of {@code variable}: its flow order, else a stable hash slot. */
    public static int index(Map<String, Integer> order, String variable) {
        Integer known = order.get(variable);
        return known != null ? known : Math.floorMod(variable == null ? 0 : variable.hashCode(), LIGHT.length);
    }

    /** Strong colour of a palette index in the current theme. */
    public static Color strong(int index) {
        return UiTheme.pick(new Color(LIGHT[index]), new Color(DARK[index]));
    }

    /** Translucent fill of a palette index in the current theme. */
    public static Color fill(int index, int alpha) {
        Color strong = strong(index);
        return new Color(strong.getRed(), strong.getGreen(), strong.getBlue(), alpha);
    }

    /** WCAG contrast ratio of two opaque colours (1..21). */
    static double contrast(int rgbA, int rgbB) {
        double a = luminance(rgbA);
        double b = luminance(rgbB);
        return (Math.max(a, b) + 0.05) / (Math.min(a, b) + 0.05);
    }

    /** {@code top} with {@code alpha} composited over opaque {@code bottom}. */
    static int over(int top, int alpha, int bottom) {
        double a = alpha / 255.0;
        int r = (int) Math.round(((top >> 16) & 0xFF) * a + ((bottom >> 16) & 0xFF) * (1 - a));
        int g = (int) Math.round(((top >> 8) & 0xFF) * a + ((bottom >> 8) & 0xFF) * (1 - a));
        int b = (int) Math.round((top & 0xFF) * a + (bottom & 0xFF) * (1 - a));
        return (r << 16) | (g << 8) | b;
    }

    private static double luminance(int rgb) {
        return 0.2126 * channel((rgb >> 16) & 0xFF) + 0.7152 * channel((rgb >> 8) & 0xFF) + 0.0722 * channel(rgb & 0xFF);
    }

    private static double channel(int value) {
        double c = value / 255.0;
        return c <= 0.03928 ? c / 12.92 : Math.pow((c + 0.055) / 1.055, 2.4);
    }
}
