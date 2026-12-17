package dev.nquangit.corestra.ui.component;

import javax.swing.UIManager;
import java.awt.Color;

/**
 * Colours shared by the overlay/editor kit ({@link OverlayHost}, {@link Drawer}, {@link ChipField},
 * {@link RegexField}, {@link ConditionGroups}). Resolved on every call so runtime theme changes apply.
 * Kept in one place so they can move to a central palette later.
 */
final class KitColors {
    private KitColors() {
    }

    static Color window() {
        Color c = UIManager.getColor("TextField.background");
        return c != null ? c : UiTheme.pick(Color.WHITE, new Color(0x2B2D30));
    }

    static Color text() {
        Color c = UIManager.getColor("Label.foreground");
        return c != null ? c : UiTheme.pick(new Color(0x1F2328), new Color(0xDFE1E5));
    }

    static Color bar() {
        return UiTheme.pick(new Color(0xF6F7F8), new Color(0x26282B));
    }

    static Color line() {
        return UiTheme.pick(new Color(0xD4D7DC), new Color(0x41444A));
    }

    static Color muted() {
        return UiTheme.pick(new Color(0x646B75), new Color(0x9AA0A8));
    }

    static Color selection() {
        return UiTheme.pick(new Color(0xD9E7FC), new Color(0x2C4368));
    }

    static Color selectionBar() {
        return UiTheme.pick(new Color(0x2F6FDB), new Color(0x6EA0FF));
    }

    static Color bad() {
        return UiTheme.pick(new Color(0xC62828), new Color(0xF2948A));
    }

    static Color badBackground() {
        return UiTheme.pick(new Color(0xFDEAEA), new Color(0x3B1F1C));
    }

    static Color ok() {
        return UiTheme.pick(new Color(0x1A7F37), new Color(0x6FD08C));
    }

    static Color okBackground() {
        return UiTheme.pick(new Color(0xE2F4E7), new Color(0x173524));
    }

    /** Scrim drawn over the content behind a drawer. */
    static Color scrim() {
        return UiTheme.pick(new Color(20, 22, 26, 72), new Color(0, 0, 0, 115));
    }

    static Color focus() {
        return UiTheme.pick(new Color(0x6366F1), new Color(0xA5B4FC));
    }
}
