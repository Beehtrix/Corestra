package dev.nquangit.corestra.ui.component;

import javax.swing.UIManager;
import java.awt.Color;

/**
 * The one place for Corestra's semantic colours. Every method resolves the light or dark value at call time through
 * {@link UiTheme#pick}, so call it while painting or rendering (never cache the result in a field): Burp can switch
 * theme at runtime.
 */
public final class UiPalette {
    private UiPalette() {
    }

    /** Status tones for pills, toasts, empty states and coloured text. */
    public enum Tone {
        OK(0xE2F4E7, 0x1A7F37, 0x173524, 0x6FD08C),
        BAD(0xFDEAEA, 0xC62828, 0x3B1F1C, 0xF2948A),
        WARN(0xFFF2D2, 0x8F5B00, 0x3A2F14, 0xF2C661),
        INFO(0xE7EDFD, 0x2F5BD3, 0x1F2A47, 0x9DB6FF),
        MUTED(0xE7E9EC, 0x646B75, 0x33363B, 0x9AA0A8);

        private final int backgroundLight;
        private final int foregroundLight;
        private final int backgroundDark;
        private final int foregroundDark;

        Tone(int backgroundLight, int foregroundLight, int backgroundDark, int foregroundDark) {
            this.backgroundLight = backgroundLight;
            this.foregroundLight = foregroundLight;
            this.backgroundDark = backgroundDark;
            this.foregroundDark = foregroundDark;
        }

        /** Pastel fill in light themes, deep fill in dark themes. */
        public Color background() {
            return UiTheme.pick(new Color(backgroundLight), new Color(backgroundDark));
        }

        /** Text, bar and border colour readable on {@link #background()} and on the panel background. */
        public Color foreground() {
            return UiTheme.pick(new Color(foregroundLight), new Color(foregroundDark));
        }
    }

    /** Burp orange: the one main action per screen, active tab bars. */
    public static Color accent() {
        return UiTheme.pick(new Color(0xFF6633), new Color(0xFF7A4D));
    }

    /** Accent while hovered (light: a little darker; dark: a little lighter). */
    public static Color accentHover() {
        return UiTheme.pick(new Color(0xF0551F), new Color(0xFF9670));
    }

    /** Text on an accent fill. */
    public static Color onAccent() {
        return Color.WHITE;
    }

    /** Selected row / segment background (same as the Flowise step list). */
    public static Color selectionBackground() {
        return UiTheme.pick(new Color(0xD0E3FF), new Color(0x173D66));
    }

    /** Selection bar and keyboard focus ring. */
    public static Color selectionBar() {
        return UiTheme.pick(new Color(0x2563BE), new Color(0x79B8FF));
    }

    /** Borders of buttons, fields and segmented controls. */
    public static Color line() {
        Color color = firstColor("Component.borderColor", "Separator.foreground");
        return color != null ? color : UiTheme.pick(new Color(0xD4D7DC), new Color(0x41444A));
    }

    /** Lighter divider under section headers and between rows. */
    public static Color hairline() {
        return UiTheme.blend(line(), panel(), 0.4f);
    }

    /** Panel background. */
    public static Color panel() {
        Color color = UIManager.getColor("Panel.background");
        return color != null ? color : UiTheme.pick(new Color(0xF6F7F8), new Color(0x26282B));
    }

    /** Fill of fields and bordered buttons (white in light themes). */
    public static Color surface() {
        Color color = firstColor("TextField.background", "List.background");
        return color != null ? color : UiTheme.pick(Color.WHITE, new Color(0x2B2D30));
    }

    /** Normal text. */
    public static Color text() {
        Color color = UIManager.getColor("Label.foreground");
        return color != null ? color : UiTheme.pick(new Color(0x1F2328), new Color(0xDFE1E5));
    }

    /** Secondary text: descriptions, hints, counts. */
    public static Color muted() {
        Color color = UIManager.getColor("Label.disabledForeground");
        return color != null ? color : Tone.MUTED.foreground();
    }

    /** {@code base} moved toward the text colour by {@code ratio}: hover and pressed fills that work in both themes. */
    public static Color shade(Color base, float ratio) {
        return UiTheme.blend(base, text(), ratio);
    }

    private static Color firstColor(String... keys) {
        for (String key : keys) {
            Color color = UIManager.getColor(key);
            if (color != null) return color;
        }
        return null;
    }
}
