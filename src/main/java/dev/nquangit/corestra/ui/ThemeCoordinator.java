package dev.nquangit.corestra.ui;

import burp.api.montoya.MontoyaApi;

import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JList;
import javax.swing.ListCellRenderer;
import javax.swing.plaf.UIResource;
import java.awt.Component;
import java.awt.Container;
import java.awt.Font;
import java.beans.PropertyChangeEvent;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * Provides helper methods for applying the active Burp theme to Swing components.
 *
 * <p>Call {@link #applyTheme(Component, MontoyaApi)} on root panels and key child panels
 * to keep the extension UI visually aligned with Burp Suite's current look and feel.
 * Do not hardcode colors or fonts; instead obtain them from
 * {@link #currentFont(MontoyaApi)} or from {@code UIManager} defaults.</p>
 */
public final class ThemeCoordinator {

    private ThemeCoordinator() {
        // Utility class — not instantiable.
    }

    /**
     * Applies the active Burp theme to the supplied component and all of its descendants.
     *
     * <p>This delegates to {@code api.userInterface().applyThemeToComponent(component)},
     * which recursively applies Burp's current look-and-feel colours and fonts.</p>
     *
     * @param component the root Swing component to theme
     * @param api       the Montoya API instance for the running extension
     * @throws NullPointerException if either argument is {@code null}
     */
    public static void applyTheme(Component component, MontoyaApi api) {
        Objects.requireNonNull(component, "component");
        Objects.requireNonNull(api, "api");
        keepOwnRenderers(component);
        api.userInterface().applyThemeToComponent(component);
    }

    private static final String GUARDED = "corestra.keepOwnRenderer";

    /**
     * Burp's theming replaces the renderer of every JList and JComboBox it reaches with its own (Burp 2025:
     * {@code JList.setCellRenderer(new burp.Zvh1())}), now and on each theme change, so custom rows never showed.
     * Guards each list/combo below {@code root}: a renderer Corestra set is put back when a Burp class replaces it.
     */
    static void keepOwnRenderers(Component root) {
        if (root instanceof JList<?> list) {
            @SuppressWarnings("unchecked") JList<Object> l = (JList<Object>) list;
            guard(l, "cellRenderer", old -> l.setCellRenderer((ListCellRenderer<Object>) old));
        } else if (root instanceof JComboBox<?> combo) {
            @SuppressWarnings("unchecked") JComboBox<Object> c = (JComboBox<Object>) combo;
            guard(c, "renderer", old -> c.setRenderer((ListCellRenderer<Object>) old));
        }
        if (root instanceof Container container) {
            for (Component child : container.getComponents()) keepOwnRenderers(child);
        }
    }

    private static void guard(JComponent component, String property, Consumer<Object> restore) {
        if (component.getClientProperty(GUARDED) != null) return;
        component.putClientProperty(GUARDED, Boolean.TRUE);
        component.addPropertyChangeListener(property, (PropertyChangeEvent event) -> {
            Object old = event.getOldValue();
            if (old != null && !(old instanceof UIResource) && !fromBurp(old) && fromBurp(event.getNewValue())) {
                restore.accept(old);
            }
        });
    }

    private static boolean fromBurp(Object value) {
        return value != null && value.getClass().getName().startsWith("burp.");
    }

    /**
     * Returns the font currently in use by the Burp Suite user interface.
     *
     * <p>Use this font when constructing labels or text components that must match
     * the Burp display font rather than the platform default.</p>
     *
     * @param api the Montoya API instance for the running extension
     * @return the current Burp display font
     * @throws NullPointerException if {@code api} is {@code null}
     */
    public static Font currentFont(MontoyaApi api) {
        Objects.requireNonNull(api, "api");
        return api.userInterface().currentDisplayFont();
    }
}
