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
}
