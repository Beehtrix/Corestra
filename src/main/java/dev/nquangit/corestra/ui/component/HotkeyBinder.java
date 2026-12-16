package dev.nquangit.corestra.ui.component;

import dev.nquangit.corestra.actions.HotkeyAction;
import dev.nquangit.corestra.actions.Hotkeys;

import javax.swing.InputMap;
import javax.swing.JComponent;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import java.lang.ref.WeakReference;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;

/** Keeps Swing input-map bindings synchronized with the active hotkey registry. */
public final class HotkeyBinder {
    private static final CopyOnWriteArrayList<Binding> BINDINGS = new CopyOnWriteArrayList<>();
    private static boolean listening;

    private HotkeyBinder() { }

    /** Binds {@code action}'s current key to {@code actionName} and re-binds it after hotkey changes. */
    public static void bind(JComponent component, int condition, HotkeyAction action, String actionName) {
        Objects.requireNonNull(component, "component");
        Objects.requireNonNull(action, "action");
        Objects.requireNonNull(actionName, "actionName");
        installListener();
        for (Binding binding : BINDINGS) {
            JComponent existing = binding.component.get();
            if (existing == null) {
                BINDINGS.remove(binding);
            } else if (existing == component && binding.condition == condition
                    && binding.actionName.equals(actionName)) {
                if (binding.action != action) {
                    InputMap inputMap = component.getInputMap(condition);
                    if (binding.stroke != null && actionName.equals(inputMap.get(binding.stroke))) {
                        inputMap.remove(binding.stroke);
                    }
                    binding.action = action;
                    binding.stroke = Hotkeys.stroke(action);
                    if (binding.stroke != null) inputMap.put(binding.stroke, actionName);
                }
                return;
            }
        }
        KeyStroke stroke = Hotkeys.stroke(action);
        if (stroke != null) component.getInputMap(condition).put(stroke, actionName);
        BINDINGS.add(new Binding(component, condition, action, actionName, stroke));
    }

    private static synchronized void installListener() {
        if (listening) return;
        Hotkeys.addListener(HotkeyBinder::hotkeysChanged);
        listening = true;
    }

    private static void hotkeysChanged() {
        if (SwingUtilities.isEventDispatchThread()) {
            rebind();
        } else {
            SwingUtilities.invokeLater(HotkeyBinder::rebind);
        }
    }

    private static void rebind() {
        for (Binding binding : BINDINGS) {
            JComponent component = binding.component.get();
            if (component == null) {
                BINDINGS.remove(binding);
                continue;
            }
            InputMap inputMap = component.getInputMap(binding.condition);
            if (binding.stroke != null && binding.actionName.equals(inputMap.get(binding.stroke))) {
                inputMap.remove(binding.stroke);
            }
            binding.stroke = Hotkeys.stroke(binding.action);
            if (binding.stroke != null) inputMap.put(binding.stroke, binding.actionName);
        }
    }

    private static final class Binding {
        private final WeakReference<JComponent> component;
        private final int condition;
        private HotkeyAction action;
        private final String actionName;
        private KeyStroke stroke;

        private Binding(JComponent component, int condition, HotkeyAction action, String actionName, KeyStroke stroke) {
            this.component = new WeakReference<>(component);
            this.condition = condition;
            this.action = action;
            this.actionName = actionName;
            this.stroke = stroke;
        }
    }
}
