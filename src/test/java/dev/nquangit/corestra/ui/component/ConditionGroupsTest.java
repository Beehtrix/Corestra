package dev.nquangit.corestra.ui.component;

import org.junit.jupiter.api.Test;

import javax.swing.JTextField;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ConditionGroupsTest {
    record Row(int group, String text) {
        Row withGroup(int g) {
            return new Row(g, text);
        }
    }

    @Test
    void rowsAreRenumberedAndEditsReportTheFullList() {
        List<Consumer<Row>> editCallbacks = new ArrayList<>();
        ConditionGroups<Row> editor = new ConditionGroups<>(Row::group, Row::withGroup, (row, edited) -> {
            editCallbacks.add(edited);
            return new JTextField(row.text());
        }, () -> new Row(1, ""));
        List<List<Row>> events = new ArrayList<>();
        editor.addChangeListener(events::add);
        editor.setRows(List.of(new Row(4, "a"), new Row(9, "b"), new Row(4, "c")));
        assertEquals(List.of(new Row(1, "a"), new Row(1, "c"), new Row(2, "b")), editor.getRows());
        assertEquals(3, editCallbacks.size());
        editCallbacks.get(2).accept(new Row(2, "B"));
        assertEquals(List.of(List.of(new Row(1, "a"), new Row(1, "c"), new Row(2, "B"))), events);
        assertEquals(3, editCallbacks.size(), "an edit rebuilds nothing");
    }

    @Test
    void thirtyRowsBuildQuickly() {
        List<Row> rows = new ArrayList<>();
        for (int i = 0; i < 30; i++) rows.add(new Row(i % 10 + 1, "r" + i));
        ConditionGroups<Row> editor = new ConditionGroups<>(Row::group, Row::withGroup,
                (row, edited) -> new JTextField(row.text()), () -> new Row(1, ""));
        long start = System.nanoTime();
        editor.setRows(rows);
        long ms = (System.nanoTime() - start) / 1_000_000;
        assertEquals(30, editor.getRows().size());
        org.junit.jupiter.api.Assertions.assertTrue(ms < 1500, "built in " + ms + " ms");
    }
}
