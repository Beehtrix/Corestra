package dev.nquangit.corestra.actions;

import org.junit.jupiter.api.Test;

import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GlobalHotkeyTest {
    private static final int CTRL_ALT = InputEvent.CTRL_DOWN_MASK | InputEvent.ALT_DOWN_MASK;

    @Test
    void matchesExactModifiersAndKey() {
        assertTrue(GlobalHotkey.matches("Ctrl+Alt+O", CTRL_ALT, KeyEvent.VK_O));
        assertFalse(GlobalHotkey.matches("Ctrl+Alt+O", CTRL_ALT | InputEvent.SHIFT_DOWN_MASK, KeyEvent.VK_O));
        assertFalse(GlobalHotkey.matches("Ctrl+Alt+O", InputEvent.CTRL_DOWN_MASK, KeyEvent.VK_O));
        assertFalse(GlobalHotkey.matches("Ctrl+Alt+O", CTRL_ALT, KeyEvent.VK_P));
        // Mouse-button masks don't matter.
        assertTrue(GlobalHotkey.matches("Ctrl+Alt+O", CTRL_ALT | InputEvent.BUTTON1_DOWN_MASK, KeyEvent.VK_O));
    }

    @Test
    void altGrTypingIsNotAHotkey() {
        // Windows reports AltGr as Ctrl+Alt: AltGr+O on a Polish layout types 'ó' and must not open the picker.
        assertFalse(GlobalHotkey.isHotkeyPress(CTRL_ALT, 'ó'));
        assertFalse(GlobalHotkey.isHotkeyPress(CTRL_ALT | InputEvent.ALT_GRAPH_DOWN_MASK, KeyEvent.CHAR_UNDEFINED));
        assertTrue(GlobalHotkey.isHotkeyPress(CTRL_ALT, KeyEvent.CHAR_UNDEFINED));
        assertTrue(GlobalHotkey.isHotkeyPress(CTRL_ALT, (char) 0x0f)); // control character for Ctrl+O
        assertTrue(GlobalHotkey.isHotkeyPress(CTRL_ALT, 'o'));
    }

    @Test
    void matchesDigitsAndFunctionKeys() {
        assertTrue(GlobalHotkey.matches("Ctrl+7", InputEvent.CTRL_DOWN_MASK, KeyEvent.VK_7));
        assertTrue(GlobalHotkey.matches("Ctrl+Shift+F5", InputEvent.CTRL_DOWN_MASK | InputEvent.SHIFT_DOWN_MASK, KeyEvent.VK_F5));
        assertTrue(GlobalHotkey.matches("Meta+F13", InputEvent.META_DOWN_MASK, KeyEvent.VK_F13));
        assertTrue(GlobalHotkey.matches("Cmd+F24", InputEvent.META_DOWN_MASK, KeyEvent.VK_F24));
    }
}
