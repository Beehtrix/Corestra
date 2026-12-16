package dev.nquangit.corestra.ui.project;

import dev.nquangit.corestra.actions.HotkeyAction;
import dev.nquangit.corestra.actions.Hotkeys;
import org.junit.jupiter.api.Test;

import javax.swing.SwingUtilities;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HotkeySettingsPanelTest {
    @Test
    void saveValidatesEveryRowAndAllowsDuplicates() throws Exception {
        List<Map<HotkeyAction, String>> savedMaps = new ArrayList<>();
        SwingUtilities.invokeAndWait(() -> {
            HotkeySettingsPanel panel = new HotkeySettingsPanel(Hotkeys.defaults(), savedMaps::add);
            int copyRules = HotkeyAction.COPY_RULES.ordinal();
            int save = HotkeyAction.MANUAL_SAVE.ordinal();

            panel.set(copyRules, "Shift+A");          // types a capital letter: refused
            panel.save();
            assertTrue(savedMaps.isEmpty(), "nothing saved while a row is invalid");

            panel.set(copyRules, " ctrl + s ");        // same key as Manual Save: allowed
            panel.set(HotkeyAction.ADD_TO_FLOW.ordinal(), "");
            panel.save();
            assertEquals(1, savedMaps.size());
            assertEquals("Ctrl+S", savedMaps.getFirst().get(HotkeyAction.COPY_RULES));
            assertEquals("Ctrl+S", savedMaps.getFirst().get(HotkeyAction.MANUAL_SAVE));
            assertEquals("", savedMaps.getFirst().get(HotkeyAction.ADD_TO_FLOW));
            assertEquals("Ctrl+S", panel.shortcut(HotkeyAction.values()[save]));
        });
    }
}
