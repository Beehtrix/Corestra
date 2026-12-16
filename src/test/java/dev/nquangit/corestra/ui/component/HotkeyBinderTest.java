package dev.nquangit.corestra.ui.component;

import dev.nquangit.corestra.actions.HotkeyAction;
import dev.nquangit.corestra.actions.Hotkeys;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.ResourceLock;

import javax.swing.AbstractAction;
import javax.swing.ActionMap;
import javax.swing.InputMap;
import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import java.awt.event.ActionEvent;
import java.util.EnumMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

@ResourceLock("Hotkeys")
class HotkeyBinderTest {

    @AfterEach
    void resetRegistry() throws Exception {
        SwingUtilities.invokeAndWait(Hotkeys::reset);
    }

    @Test
    void bindsAndRebindsOnTheEdt() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            JPanel panel = panelWithAction("run");
            HotkeyBinder.bind(panel, JComponent.WHEN_ANCESTOR_OF_FOCUSED_COMPONENT,
                    HotkeyAction.MANUAL_RUN_SELECTED, "run");
            InputMap inputMap = panel.getInputMap(JComponent.WHEN_ANCESTOR_OF_FOCUSED_COMPONENT);
            KeyStroke oldStroke = Hotkeys.stroke(HotkeyAction.MANUAL_RUN_SELECTED);
            assertEquals("run", inputMap.get(oldStroke));

            Map<HotkeyAction, String> changed = new EnumMap<>(HotkeyAction.class);
            changed.put(HotkeyAction.MANUAL_RUN_SELECTED, "Alt+Enter");
            Hotkeys.install(changed);

            assertNull(inputMap.get(oldStroke));
            assertEquals("run", inputMap.get(KeyStroke.getKeyStroke("alt ENTER")));
        });
    }

    @Test
    void duplicateBindIsSingleAndDoesNotRemoveAnOverriddenMapping() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            JPanel panel = panelWithAction("run");
            int condition = JComponent.WHEN_FOCUSED;
            HotkeyBinder.bind(panel, condition, HotkeyAction.MANUAL_RUN_SELECTED, "run");
            HotkeyBinder.bind(panel, condition, HotkeyAction.MANUAL_RUN_SELECTED, "run");
            InputMap inputMap = panel.getInputMap(condition);
            KeyStroke oldStroke = Hotkeys.stroke(HotkeyAction.MANUAL_RUN_SELECTED);
            inputMap.put(oldStroke, "other");

            Map<HotkeyAction, String> changed = new EnumMap<>(HotkeyAction.class);
            changed.put(HotkeyAction.MANUAL_RUN_SELECTED, "Alt+Enter");
            Hotkeys.install(changed);

            assertEquals("other", inputMap.get(oldStroke));
            assertEquals("run", inputMap.get(KeyStroke.getKeyStroke("alt ENTER")));
        });
    }

    private static JPanel panelWithAction(String name) {
        JPanel panel = new JPanel();
        ActionMap actions = panel.getActionMap();
        actions.put(name, new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent event) { }
        });
        return panel;
    }
}
