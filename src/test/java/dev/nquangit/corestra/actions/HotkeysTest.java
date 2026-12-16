package dev.nquangit.corestra.actions;

import burp.api.montoya.persistence.Preferences;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.ResourceLock;

import javax.swing.KeyStroke;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.lang.reflect.Proxy;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ResourceLock("Hotkeys")
class HotkeysTest {

    @AfterEach
    void resetRegistry() {
        Hotkeys.reset();
    }

    @Test
    void normalizesLocalCombos() {
        assertEquals("Ctrl+Shift+Enter", Hotkeys.normalize(HotkeyAction.MANUAL_RUN_SELECTED,
                " ctrl + shift + enter "));
        assertEquals("Ctrl+Alt+Shift+Enter", Hotkeys.normalize(HotkeyAction.MANUAL_RUN_SELECTED,
                "shift+ctrl+alt+enter"));
        assertEquals("Meta+V", Hotkeys.normalize(HotkeyAction.MANUAL_RUN_SELECTED, "cmd+v"));
        assertEquals("Alt+Up", Hotkeys.normalize(HotkeyAction.MOVE_UP, "alt+up"));
        assertEquals("Ctrl+Enter", Hotkeys.normalize(HotkeyAction.MANUAL_RUN_SELECTED, "ctrl+return"));
        assertEquals("Shift+F9", Hotkeys.normalize(HotkeyAction.MANUAL_BREAKPOINT, "shift+f9"));
        assertEquals("", Hotkeys.normalize(HotkeyAction.MANUAL_SAVE, "  "));
    }

    @Test
    void rejectsInvalidLocalCombos() {
        for (String combo : new String[]{"Ctrl+", "Ctrl++A", "Ctrl+Ctrl+A", "Hyper+A", "Ctrl+Escape",
                "Ctrl+é", "A", "F", "Shift+A", "Enter", "Ctrl+Alt"}) {
            assertThrows(IllegalArgumentException.class,
                    () -> Hotkeys.normalize(HotkeyAction.MANUAL_RUN_SELECTED, combo), combo);
        }
    }

    @Test
    void everyDefaultNormalizesForItsKind() {
        for (HotkeyAction action : HotkeyAction.values()) {
            assertEquals(action.defaultCombo(), Hotkeys.normalize(action, action.defaultCombo()), action.name());
        }
        assertEquals(HotkeyAction.values().length, Hotkeys.defaults().size());
    }

    @Test
    void loadsAndSavesPreferencesWithPerActionFallbacksAndBlankValues() {
        Map<String, String> stored = new HashMap<>();
        Preferences preferences = preferences(stored);
        Map<HotkeyAction, String> values = Hotkeys.defaults();
        values.put(HotkeyAction.MANUAL_SAVE, "");
        values.put(HotkeyAction.MOVE_UP, "Ctrl+Up");

        Hotkeys.save(preferences, values);
        assertEquals("", stored.get(Hotkeys.PREFIX + HotkeyAction.MANUAL_SAVE.id()));
        assertEquals(values, Hotkeys.load(preferences));

        stored.put(Hotkeys.PREFIX + HotkeyAction.MOVE_UP.id(), "Shift+A");
        stored.remove(Hotkeys.PREFIX + HotkeyAction.MOVE_DOWN.id());
        Map<HotkeyAction, String> loaded = Hotkeys.load(preferences);
        assertEquals(HotkeyAction.MOVE_UP.defaultCombo(), loaded.get(HotkeyAction.MOVE_UP));
        assertEquals("", loaded.get(HotkeyAction.MANUAL_SAVE));
        assertEquals(HotkeyAction.MOVE_DOWN.defaultCombo(), loaded.get(HotkeyAction.MOVE_DOWN));
    }

    @Test
    void validationCollectsErrorsWithoutRejectingDuplicates() {
        Map<HotkeyAction, String> raw = new EnumMap<>(HotkeyAction.class);
        raw.put(HotkeyAction.MANUAL_SAVE, "ctrl+s");
        raw.put(HotkeyAction.MANUAL_QUICK_SWITCH, "CTRL+S");
        raw.put(HotkeyAction.MOVE_UP, "Shift+A");

        Hotkeys.Validation validation = Hotkeys.validate(raw);

        assertFalse(validation.ok());
        assertEquals("Ctrl+S", validation.normalized().get(HotkeyAction.MANUAL_SAVE));
        assertEquals("Ctrl+S", validation.normalized().get(HotkeyAction.MANUAL_QUICK_SWITCH));
        assertEquals(1, validation.errors().size());
        assertTrue(validation.errors().containsKey(HotkeyAction.MOVE_UP));
    }

    @Test
    void convertsKeyEventsAndStrokes() {
        int ctrlShift = InputEvent.CTRL_DOWN_MASK | InputEvent.SHIFT_DOWN_MASK;
        assertEquals("Ctrl+Shift+Enter", Hotkeys.fromKeyEvent(ctrlShift, KeyEvent.VK_ENTER));
        assertEquals("Alt+Up", Hotkeys.fromKeyEvent(InputEvent.ALT_DOWN_MASK, KeyEvent.VK_UP));
        assertNull(Hotkeys.fromKeyEvent(InputEvent.CTRL_DOWN_MASK, KeyEvent.VK_CONTROL));
        assertNull(Hotkeys.fromKeyEvent(0, KeyEvent.VK_ESCAPE));

        assertEquals(KeyStroke.getKeyStroke(KeyEvent.VK_F, InputEvent.CTRL_DOWN_MASK | InputEvent.ALT_DOWN_MASK),
                Hotkeys.toKeyStroke("Ctrl+Alt+F"));
        assertEquals(KeyStroke.getKeyStroke(KeyEvent.VK_PAGE_UP, InputEvent.META_DOWN_MASK),
                Hotkeys.toKeyStroke("Meta+PageUp"));
        assertNull(Hotkeys.toKeyStroke(""));
    }

    @Test
    void installUpdatesHintsAndNotifiesListeners() {
        AtomicInteger calls = new AtomicInteger();
        Runnable listener = calls::incrementAndGet;
        Hotkeys.addListener(listener);
        try {
            Map<HotkeyAction, String> keys = new EnumMap<>(HotkeyAction.class);
            keys.put(HotkeyAction.MANUAL_RUN_SELECTED, "alt+enter");
            keys.put(HotkeyAction.MANUAL_SAVE, "");

            Hotkeys.install(keys);

            assertEquals("Alt+Enter", Hotkeys.combo(HotkeyAction.MANUAL_RUN_SELECTED));
            assertEquals(HotkeyAction.MOVE_UP.defaultCombo(), Hotkeys.combo(HotkeyAction.MOVE_UP));
            assertEquals(" · Alt+Enter", Hotkeys.hint(HotkeyAction.MANUAL_RUN_SELECTED));
            assertEquals("", Hotkeys.hint(HotkeyAction.MANUAL_SAVE));
            assertEquals(1, calls.get());
        } finally {
            Hotkeys.removeListener(listener);
        }
    }

    private static Preferences preferences(Map<String, String> values) {
        return (Preferences) Proxy.newProxyInstance(Preferences.class.getClassLoader(),
                new Class<?>[]{Preferences.class}, (proxy, method, arguments) -> switch (method.getName()) {
                    case "getString" -> values.get((String) arguments[0]);
                    case "setString" -> {
                        values.put((String) arguments[0], (String) arguments[1]);
                        yield null;
                    }
                    case "toString" -> "PreferencesFake";
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "equals" -> proxy == arguments[0];
                    default -> throw new UnsupportedOperationException(method.getName());
                });
    }
}
