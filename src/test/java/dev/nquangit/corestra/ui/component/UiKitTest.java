package dev.nquangit.corestra.ui.component;

import org.junit.jupiter.api.Test;

import javax.swing.JMenuItem;
import javax.swing.JPopupMenu;
import javax.swing.JTable;
import javax.swing.table.DefaultTableModel;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Point;
import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Logic of the shared UI kit: segment stepping and selection, toast stacking, empty-state actions, table header bar. */
class UiKitTest {
    @Test
    void segmentStepSkipsDisabledSegmentsAndDoesNotWrap() {
        boolean[] enabled = {true, false, true, true};
        assertEquals(2, SegmentedControl.step(enabled, 0, 1));
        assertEquals(0, SegmentedControl.step(enabled, 2, -1));
        assertEquals(3, SegmentedControl.step(enabled, 3, 1));
        assertEquals(0, SegmentedControl.step(enabled, 0, -1));
        assertEquals(0, SegmentedControl.step(new boolean[]{true, false}, 0, 1));
    }

    @Test
    void segmentedControlSelectsFirstAndNotifiesOnlyOnChange() {
        SegmentedControl<String> control = new SegmentedControl<String>()
                .addSegment("a", "A", null).addSegment("b", "B", "tip").addSegment("c", "C", null);
        List<String> seen = new ArrayList<>();
        control.addChangeListener(seen::add);
        assertEquals("a", control.getSelected());
        control.setSelected("b");
        control.setSelected("b");
        control.setSelected("unknown");
        assertEquals("b", control.getSelected());
        assertEquals(List.of("b"), seen);
        control.setSegmentEnabled("c", false);
        assertFalse(control.getComponent(2).isEnabled());
        control.setEnabled(false);
        control.setEnabled(true);
        assertFalse(control.getComponent(2).isEnabled()); // stays disabled per segment
        assertTrue(control.getComponent(1).isEnabled());
        assertEquals(List.of("a", "b", "c"), control.values());
    }

    @Test
    void toastStackKeepsThreeNewestAndLaysThemOutBottomUp() {
        ToastStack<String> stack = new ToastStack<>();
        assertEquals(Optional.empty(), stack.push("1"));
        stack.push("2");
        stack.push("3");
        assertEquals(Optional.of("1"), stack.push("4"));
        assertEquals(List.of("2", "3", "4"), stack.items());
        assertTrue(stack.remove("3"));
        assertFalse(stack.remove("3"));

        Rectangle host = new Rectangle(100, 50, 800, 600);
        List<Point> points = ToastStack.layout(host, List.of(new Dimension(200, 30), new Dimension(300, 40)));
        int bottom = 50 + 600 - ToastStack.MARGIN;
        assertEquals(new Point(900 - ToastStack.MARGIN - 300, bottom - 40), points.get(1)); // newest at the bottom
        assertEquals(new Point(900 - ToastStack.MARGIN - 200, bottom - 40 - ToastStack.GAP - 30), points.get(0));
        // Wider than the host: stays inside its left edge.
        assertEquals(100 + ToastStack.MARGIN, ToastStack.layout(new Rectangle(100, 0, 50, 100), List.of(new Dimension(400, 20))).get(0).x);
    }

    @Test
    void toastsWithActionsOrErrorsStayLonger() {
        int plain = ToastStack.visibleMillis(UiPalette.Tone.OK, false);
        assertTrue(ToastStack.visibleMillis(UiPalette.Tone.BAD, false) > plain);
        assertTrue(ToastStack.visibleMillis(UiPalette.Tone.OK, true) > ToastStack.visibleMillis(UiPalette.Tone.BAD, false));
    }

    @Test
    void emptyStateActionsShowOnlyWhileTableIsEmpty() {
        DefaultTableModel model = new DefaultTableModel(new Object[]{"Name"}, 0);
        JTable table = new JTable(model);
        AtomicInteger added = new AtomicInteger();
        var layer = (javax.swing.JLayer<?>) EmptyHint.wrap(table, "No rules yet.", EmptyHint.action("+ Add rule", added::incrementAndGet));
        assertTrue(layer.getGlassPane().isVisible());
        StyledButton button = find(layer.getGlassPane(), StyledButton.class);
        assertEquals("+ Add rule", button.getText());
        button.doClick();
        assertEquals(1, added.get());
        model.addRow(new Object[]{"x"});
        assertFalse(layer.getGlassPane().isVisible());
        table.setModel(new DefaultTableModel(new Object[]{"Name"}, 0));
        assertTrue(layer.getGlassPane().isVisible());
        assertThrows(IllegalArgumentException.class, () -> EmptyHint.wrap(new JTable(), "x",
                EmptyHint.action("1", () -> { }), EmptyHint.action("2", () -> { }), EmptyHint.action("3", () -> { }),
                EmptyHint.action("4", () -> { })));
    }

    @Test
    void headerBarAddRunsFirstAddActionAndMoreOpensTheRowMenu() {
        JTable table = new JTable(new DefaultTableModel(new Object[][]{{"a"}}, new Object[]{"Name"}));
        AtomicInteger added = new AtomicInteger();
        RowActions actions = RowActions.on(table).edit(() -> { }).add("Add rule", added::incrementAndGet)
                .add("Import…", () -> { }).remove(() -> { }).install();
        TableHeaderBar bar = actions.headerBar("Rules");
        assertEquals("Add rule", bar.addButton().getToolTipText());
        bar.addButton().doClick();
        assertEquals(1, added.get());
        table.setRowSelectionInterval(0, 0);
        assertEquals(labels(actions.menu()), List.of("Add rule", "Import…", "Edit", "Remove"));

        TableHeaderBar noAdd = RowActions.on(new JTable()).edit(() -> { }).install().headerBar("Shortcuts");
        assertNull(noAdd.addButton());
        assertEquals("More actions", noAdd.moreButton().getToolTipText());
    }

    @Test
    void iconButtonIsSquareAndNamedByItsTooltip() {
        StyledButton icon = StyledButton.icon("+", "Add rule");
        Dimension size = icon.getPreferredSize();
        assertEquals(size.width, size.height);
        assertEquals("Add rule", icon.getAccessibleContext().getAccessibleName());
        assertEquals(StyledButton.neutral("Run").getPreferredSize().height, StyledButton.primary("Run").getPreferredSize().height);
    }

    private static List<String> labels(JPopupMenu menu) {
        List<String> labels = new ArrayList<>();
        for (Component item : menu.getComponents()) if (item instanceof JMenuItem menuItem) labels.add(menuItem.getText());
        return labels;
    }

    private static <T> T find(Component root, Class<T> type) {
        if (type.isInstance(root)) return type.cast(root);
        if (root instanceof java.awt.Container container) {
            for (Component child : container.getComponents()) {
                T found = find(child, type);
                if (found != null) return found;
            }
        }
        return null;
    }
}
