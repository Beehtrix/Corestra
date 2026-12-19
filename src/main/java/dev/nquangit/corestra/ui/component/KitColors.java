package dev.nquangit.corestra.ui.component;

import java.awt.Color;

/**
 * Colours of the overlay/editor kit ({@link OverlayHost}, {@link Drawer}, {@link ChipField},
 * {@link RegexField}, {@link ConditionGroups}), resolved through {@link UiPalette} on every call so
 * runtime theme changes apply. Only the drawer scrim and the header-bar fill are local.
 */
final class KitColors {
    private KitColors() {
    }

    static Color window() { return UiPalette.surface(); }

    static Color text() { return UiPalette.text(); }

    static Color bar() { return UiTheme.blend(UiPalette.panel(), UiPalette.line(), 0.12f); }

    static Color line() { return UiPalette.line(); }

    static Color muted() { return UiPalette.muted(); }

    static Color selection() { return UiPalette.selectionBackground(); }

    static Color selectionBar() { return UiPalette.selectionBar(); }

    static Color bad() { return UiPalette.Tone.BAD.foreground(); }

    static Color badBackground() { return UiPalette.Tone.BAD.background(); }

    static Color ok() { return UiPalette.Tone.OK.foreground(); }

    static Color okBackground() { return UiPalette.Tone.OK.background(); }

    /** Scrim drawn over the content behind a drawer. */
    static Color scrim() {
        return UiTheme.pick(new Color(20, 22, 26, 72), new Color(0, 0, 0, 115));
    }

    static Color focus() { return UiPalette.selectionBar(); }

    // ── View rail: a cool slate bar, darker than the tab content, so it reads as its own strip ──

    static Color rail() { return UiTheme.pick(new Color(0xE2E7EE), new Color(0x1B1E23)); }

    static Color railEdge() { return UiTheme.pick(new Color(0xBCC5D1), new Color(0x3B414B)); }

    static Color railGlyph() { return UiTheme.pick(new Color(0x334155), new Color(0xC7CFDA)); }

    static Color railHover() { return UiTheme.pick(new Color(0xCDD5E0), new Color(0x2D333C)); }

    /** Fill behind the icon of the view on screen (accent glyph and side bar on top). */
    static Color railSelected() { return UiTheme.blend(rail(), UiPalette.accent(), UiTheme.isDark() ? 0.22f : 0.16f); }

    /** Count badge: blue pill, readable on the rail and on the selected fill in both themes. */
    static Color railCount() { return UiPalette.selectionBar(); }

    static Color railCountText() { return UiTheme.pick(Color.WHITE, new Color(0x0D1117)); }
}
