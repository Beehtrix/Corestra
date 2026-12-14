package dev.nquangit.corestra.ui;

import burp.FakeBurpListRenderer;
import org.junit.jupiter.api.Test;

import javax.swing.DefaultListCellRenderer;
import javax.swing.JComboBox;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.ListCellRenderer;

import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;

class ThemeCoordinatorTest {

    @Test
    void burpThemingKeepsRenderersCorestraSet() {
        JList<String> custom = new JList<>();
        ListCellRenderer<Object> own = new DefaultListCellRenderer();
        custom.setCellRenderer(own);
        JList<String> plain = new JList<>();
        JComboBox<String> combo = new JComboBox<>();
        DefaultListCellRenderer ownCombo = new DefaultListCellRenderer();
        combo.setRenderer(ownCombo);
        JPanel root = new JPanel();
        root.add(new JScrollPane(custom));
        root.add(plain);
        root.add(combo);

        ThemeCoordinator.keepOwnRenderers(root);
        ThemeCoordinator.keepOwnRenderers(root); // guard installs once
        custom.setCellRenderer(new FakeBurpListRenderer());
        plain.setCellRenderer(new FakeBurpListRenderer());
        combo.setRenderer(new FakeBurpListRenderer());

        assertSame(own, custom.getCellRenderer());
        assertInstanceOf(FakeBurpListRenderer.class, plain.getCellRenderer()); // default renderer: Burp's look wins
        assertSame(ownCombo, combo.getRenderer());

        ListCellRenderer<Object> replaced = new DefaultListCellRenderer();
        custom.setCellRenderer(replaced); // Corestra may still change its own renderer
        assertSame(replaced, custom.getCellRenderer());
    }
}
