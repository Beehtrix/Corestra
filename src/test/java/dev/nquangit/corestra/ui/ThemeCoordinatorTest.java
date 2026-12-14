package dev.nquangit.corestra.ui;

import burp.FakeBurpTheme;
import org.junit.jupiter.api.Test;

import javax.swing.DefaultListCellRenderer;
import javax.swing.JComboBox;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.ListCellRenderer;
import java.awt.Font;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ThemeCoordinatorTest {

    @Test
    void burpThemingKeepsWhatCorestraSet() {
        JList<String> custom = new JList<>();
        ListCellRenderer<Object> own = new DefaultListCellRenderer();
        custom.setCellRenderer(own);
        JList<String> plain = new JList<>();
        JComboBox<String> combo = new JComboBox<>();
        DefaultListCellRenderer ownCombo = new DefaultListCellRenderer();
        combo.setRenderer(ownCombo);
        JTable table = new JTable();
        table.setRowHeight(28);
        JTextArea log = new JTextArea();
        Font mono = new Font(Font.MONOSPACED, Font.PLAIN, 13);
        log.setFont(mono);
        JTextArea defaultArea = new JTextArea();
        JPanel root = new JPanel();
        root.add(new JScrollPane(custom));
        root.add(plain);
        root.add(combo);
        root.add(table);
        root.add(log);
        root.add(defaultArea);

        ThemeCoordinator.keepCorestraUi(root);
        ThemeCoordinator.keepCorestraUi(root); // guards install once
        FakeBurpTheme.apply(root);

        assertSame(own, custom.getCellRenderer());
        assertTrue(custom.isFocusable(), "keyboard row actions need a focusable list");
        assertTrue(plain.isFocusable());
        assertInstanceOf(FakeBurpTheme.Renderer.class, plain.getCellRenderer()); // default renderer: Burp's look wins
        assertSame(ownCombo, combo.getRenderer());
        assertFalse(combo.isFocusable()); // Burp style kept where nothing breaks
        assertEquals(28, table.getRowHeight());
        assertSame(mono, log.getFont());
        assertEquals(Font.DIALOG, defaultArea.getFont().getFamily());
    }

    @Test
    void corestraMayStillChangeItsOwnComponents() {
        JList<String> list = new JList<>();
        JTable table = new JTable();
        table.setRowHeight(28);
        JPanel root = new JPanel();
        root.add(list);
        root.add(table);
        ThemeCoordinator.keepCorestraUi(root);

        ListCellRenderer<Object> replaced = new DefaultListCellRenderer();
        list.setCellRenderer(replaced);
        list.setFocusable(false);
        table.setRowHeight(18);

        assertSame(replaced, list.getCellRenderer());
        assertFalse(list.isFocusable());
        assertEquals(18, table.getRowHeight());
    }

    @Test
    void componentsAddedAfterThemingAreGuardedForTheNextThemeChange() {
        JPanel root = new JPanel();
        ThemeCoordinator.keepCorestraUi(root);
        JPanel later = new JPanel();
        JList<String> list = new JList<>();
        ListCellRenderer<Object> own = new DefaultListCellRenderer();
        list.setCellRenderer(own);
        later.add(list);
        root.add(later);

        FakeBurpTheme.apply(root);

        assertSame(own, list.getCellRenderer());
        assertTrue(list.isFocusable());
    }
}
