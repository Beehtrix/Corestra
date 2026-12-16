package dev.nquangit.corestra.actions;

import burp.api.montoya.persistence.Preferences;

import javax.swing.KeyStroke;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;

/** Process-wide registry for Corestra hotkey preferences and active bindings. */
public final class Hotkeys {
    public static final String PREFIX = "corestra.hotkey.";

    private static final CopyOnWriteArrayList<Runnable> LISTENERS = new CopyOnWriteArrayList<>();
    private static Map<HotkeyAction, String> active = defaults();

    private Hotkeys() { }

    /** Returns every action's normalized default combo. */
    public static Map<HotkeyAction, String> defaults() {
        Map<HotkeyAction, String> result = new EnumMap<>(HotkeyAction.class);
        for (HotkeyAction action : HotkeyAction.values()) {
            result.put(action, normalize(action, action.defaultCombo()));
        }
        return result;
    }

    /** Loads all combos, using an action's default when its stored value is missing or invalid. */
    public static Map<HotkeyAction, String> load(Preferences preferences) {
        Objects.requireNonNull(preferences, "preferences");
        Map<HotkeyAction, String> result = new EnumMap<>(HotkeyAction.class);
        for (HotkeyAction action : HotkeyAction.values()) {
            String stored = preferences.getString(PREFIX + action.id());
            try {
                result.put(action, stored == null ? normalize(action, action.defaultCombo()) : normalize(action, stored));
            } catch (IllegalArgumentException exception) {
                result.put(action, normalize(action, action.defaultCombo()));
            }
        }
        return result;
    }

    /** Normalizes and saves a combo for every action. */
    public static void save(Preferences preferences, Map<HotkeyAction, String> keys) {
        Objects.requireNonNull(preferences, "preferences");
        Objects.requireNonNull(keys, "keys");
        for (HotkeyAction action : HotkeyAction.values()) {
            String value = keys.containsKey(action) ? keys.get(action) : action.defaultCombo();
            preferences.setString(PREFIX + action.id(), normalize(action, value));
        }
    }

    /** Returns a canonical combo for the action, or empty when disabled. */
    public static String normalize(HotkeyAction action, String combo) {
        Objects.requireNonNull(action, "action");
        if (action.kind() != HotkeyAction.Kind.LOCAL) {
            return CorestraHotkeys.normalize(combo);
        }
        if (combo == null || combo.isBlank()) {
            return "";
        }
        String[] parts = combo.split("\\+", -1);
        if (parts.length == 0) {
            throw new IllegalArgumentException("Missing key");
        }
        boolean ctrl = false;
        boolean alt = false;
        boolean shift = false;
        boolean meta = false;
        for (int index = 0; index < parts.length - 1; index++) {
            String token = parts[index].strip().toLowerCase(Locale.ROOT);
            if (token.isEmpty()) throw new IllegalArgumentException("Empty hotkey token");
            switch (token) {
                case "ctrl" -> {
                    if (ctrl) throw new IllegalArgumentException("Duplicate modifier");
                    ctrl = true;
                }
                case "alt" -> {
                    if (alt) throw new IllegalArgumentException("Duplicate modifier");
                    alt = true;
                }
                case "shift" -> {
                    if (shift) throw new IllegalArgumentException("Duplicate modifier");
                    shift = true;
                }
                case "meta", "cmd" -> {
                    if (meta) throw new IllegalArgumentException("Duplicate modifier");
                    meta = true;
                }
                default -> throw new IllegalArgumentException("Unsupported modifier");
            }
        }
        String key = canonicalKey(parts[parts.length - 1]);
        boolean functionKey = key.matches("F([1-9]|1[0-9]|2[0-4])");
        if (!functionKey && !ctrl && !alt && !meta) {
            throw new IllegalArgumentException("Hotkey needs Ctrl, Alt or Meta");
        }
        StringBuilder result = new StringBuilder();
        appendModifier(result, ctrl, "Ctrl");
        appendModifier(result, alt, "Alt");
        appendModifier(result, shift, "Shift");
        appendModifier(result, meta, "Meta");
        return result.append(key).toString();
    }

    /** Validates supplied actions independently without checking duplicate combos. */
    public static Validation validate(Map<HotkeyAction, String> raw) {
        Objects.requireNonNull(raw, "raw");
        Map<HotkeyAction, String> normalized = new EnumMap<>(HotkeyAction.class);
        Map<HotkeyAction, String> errors = new EnumMap<>(HotkeyAction.class);
        for (HotkeyAction action : HotkeyAction.values()) {
            if (!raw.containsKey(action)) continue;
            try {
                normalized.put(action, normalize(action, raw.get(action)));
            } catch (IllegalArgumentException exception) {
                errors.put(action, exception.getMessage());
            }
        }
        return new Validation(normalized, errors);
    }

    /** Validation result in enum declaration order. */
    public record Validation(Map<HotkeyAction, String> normalized, Map<HotkeyAction, String> errors) {
        /** Returns whether every supplied combo was valid. */
        public boolean ok() { return errors.isEmpty(); }
    }

    /** Replaces active combos, defaulting missing actions, then notifies listeners on the caller thread. */
    public static void install(Map<HotkeyAction, String> keys) {
        Objects.requireNonNull(keys, "keys");
        Map<HotkeyAction, String> replacement = new EnumMap<>(HotkeyAction.class);
        for (HotkeyAction action : HotkeyAction.values()) {
            replacement.put(action, normalize(action,
                    keys.containsKey(action) ? keys.get(action) : action.defaultCombo()));
        }
        synchronized (Hotkeys.class) {
            active = replacement;
        }
        LISTENERS.forEach(Runnable::run);
    }

    /** Returns an action's active canonical combo. */
    public static String combo(HotkeyAction action) {
        synchronized (Hotkeys.class) {
            return active.get(Objects.requireNonNull(action, "action"));
        }
    }

    /** Returns a mutable enum-map snapshot of active combos. */
    public static Map<HotkeyAction, String> current() {
        synchronized (Hotkeys.class) {
            return new EnumMap<>(active);
        }
    }

    /** Returns the active Swing keystroke, or null when disabled. */
    public static KeyStroke stroke(HotkeyAction action) {
        return toKeyStroke(combo(action));
    }

    /** Parses a canonical Burp or local combo into a Swing keystroke. */
    public static KeyStroke toKeyStroke(String canonicalCombo) {
        if (canonicalCombo == null || canonicalCombo.isBlank()) return null;
        String[] parts = canonicalCombo.split("\\+", -1);
        int modifiers = 0;
        for (int index = 0; index < parts.length - 1; index++) {
            modifiers |= switch (parts[index].strip().toLowerCase(Locale.ROOT)) {
                case "ctrl" -> InputEvent.CTRL_DOWN_MASK;
                case "alt" -> InputEvent.ALT_DOWN_MASK;
                case "shift" -> InputEvent.SHIFT_DOWN_MASK;
                case "meta", "cmd" -> InputEvent.META_DOWN_MASK;
                default -> throw new IllegalArgumentException("Unsupported modifier");
            };
        }
        int keyCode = keyCode(canonicalKey(parts[parts.length - 1]));
        return KeyStroke.getKeyStroke(keyCode, modifiers);
    }

    /** Converts a supported AWT key event to a canonical local combo. */
    public static String fromKeyEvent(int modifiersEx, int keyCode) {
        String key = keyName(keyCode);
        if (key == null) return null;
        StringBuilder result = new StringBuilder();
        appendModifier(result, (modifiersEx & InputEvent.CTRL_DOWN_MASK) != 0, "Ctrl");
        appendModifier(result, (modifiersEx & InputEvent.ALT_DOWN_MASK) != 0, "Alt");
        appendModifier(result, (modifiersEx & InputEvent.SHIFT_DOWN_MASK) != 0, "Shift");
        appendModifier(result, (modifiersEx & InputEvent.META_DOWN_MASK) != 0, "Meta");
        return result.append(key).toString();
    }

    /** Returns a tooltip suffix for an enabled action. */
    public static String hint(HotkeyAction action) {
        String combo = combo(action);
        return combo.isEmpty() ? "" : " · " + combo;
    }

    /** Registers a change listener. */
    public static void addListener(Runnable listener) {
        LISTENERS.add(Objects.requireNonNull(listener, "listener"));
    }

    /** Removes a change listener. */
    public static void removeListener(Runnable listener) {
        LISTENERS.remove(listener);
    }

    /** Restores all defaults and notifies existing listeners. */
    public static void reset() {
        synchronized (Hotkeys.class) {
            active = defaults();
        }
        LISTENERS.forEach(Runnable::run);
    }

    private static void appendModifier(StringBuilder result, boolean present, String modifier) {
        if (present) result.append(modifier).append('+');
    }

    private static String canonicalKey(String raw) {
        String key = raw.strip();
        if (key.isEmpty()) throw new IllegalArgumentException("Missing key");
        String lower = key.toLowerCase(Locale.ROOT);
        if (lower.matches("[a-z0-9]")) {
            return lower.toUpperCase(Locale.ROOT);
        }
        if (lower.matches("f([1-9]|1[0-9]|2[0-4])")) return lower.toUpperCase(Locale.ROOT);
        return switch (lower) {
            case "enter", "return" -> "Enter";
            case "space" -> "Space";
            case "tab" -> "Tab";
            case "backspace" -> "Backspace";
            case "delete" -> "Delete";
            case "insert" -> "Insert";
            case "home" -> "Home";
            case "end" -> "End";
            case "pageup" -> "PageUp";
            case "pagedown" -> "PageDown";
            case "left" -> "Left";
            case "right" -> "Right";
            case "up" -> "Up";
            case "down" -> "Down";
            default -> throw new IllegalArgumentException("Unsupported key");
        };
    }

    private static int keyCode(String key) {
        if (key.length() == 1) return KeyEvent.getExtendedKeyCodeForChar(key.charAt(0));
        if (key.matches("F([1-9]|1[0-9]|2[0-4])")) {
            int number = Integer.parseInt(key.substring(1));
            return number <= 12 ? KeyEvent.VK_F1 + number - 1 : KeyEvent.VK_F13 + number - 13;
        }
        return switch (key) {
            case "Enter" -> KeyEvent.VK_ENTER;
            case "Space" -> KeyEvent.VK_SPACE;
            case "Tab" -> KeyEvent.VK_TAB;
            case "Backspace" -> KeyEvent.VK_BACK_SPACE;
            case "Delete" -> KeyEvent.VK_DELETE;
            case "Insert" -> KeyEvent.VK_INSERT;
            case "Home" -> KeyEvent.VK_HOME;
            case "End" -> KeyEvent.VK_END;
            case "PageUp" -> KeyEvent.VK_PAGE_UP;
            case "PageDown" -> KeyEvent.VK_PAGE_DOWN;
            case "Left" -> KeyEvent.VK_LEFT;
            case "Right" -> KeyEvent.VK_RIGHT;
            case "Up" -> KeyEvent.VK_UP;
            case "Down" -> KeyEvent.VK_DOWN;
            default -> throw new IllegalArgumentException("Unsupported key");
        };
    }

    private static String keyName(int keyCode) {
        if (keyCode >= KeyEvent.VK_A && keyCode <= KeyEvent.VK_Z) return String.valueOf((char) keyCode);
        if (keyCode >= KeyEvent.VK_0 && keyCode <= KeyEvent.VK_9) return String.valueOf((char) keyCode);
        if (keyCode >= KeyEvent.VK_F1 && keyCode <= KeyEvent.VK_F12) return "F" + (keyCode - KeyEvent.VK_F1 + 1);
        if (keyCode >= KeyEvent.VK_F13 && keyCode <= KeyEvent.VK_F24) return "F" + (keyCode - KeyEvent.VK_F13 + 13);
        return switch (keyCode) {
            case KeyEvent.VK_ENTER -> "Enter";
            case KeyEvent.VK_SPACE -> "Space";
            case KeyEvent.VK_TAB -> "Tab";
            case KeyEvent.VK_BACK_SPACE -> "Backspace";
            case KeyEvent.VK_DELETE -> "Delete";
            case KeyEvent.VK_INSERT -> "Insert";
            case KeyEvent.VK_HOME -> "Home";
            case KeyEvent.VK_END -> "End";
            case KeyEvent.VK_PAGE_UP -> "PageUp";
            case KeyEvent.VK_PAGE_DOWN -> "PageDown";
            case KeyEvent.VK_LEFT -> "Left";
            case KeyEvent.VK_RIGHT -> "Right";
            case KeyEvent.VK_UP -> "Up";
            case KeyEvent.VK_DOWN -> "Down";
            default -> null;
        };
    }
}
