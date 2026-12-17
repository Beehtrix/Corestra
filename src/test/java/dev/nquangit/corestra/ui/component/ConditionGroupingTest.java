package dev.nquangit.corestra.ui.component;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ConditionGroupingTest {
    record Row(int group, String name) {
        Row withGroup(int g) {
            return new Row(g, name);
        }
    }

    private static List<List<Row>> parse(Row... rows) {
        return ConditionGrouping.parse(List.of(rows), Row::group, ConditionGrouping.NO_LONE_GROUP);
    }

    private static List<Row> flat(List<List<Row>> groups) {
        return ConditionGrouping.flatten(groups, Row::withGroup, ConditionGrouping.NO_LONE_GROUP);
    }

    @Test
    void parseGroupsInFirstAppearanceOrderAndFlattenRenumbersDensely() {
        List<List<Row>> groups = parse(new Row(5, "a"), new Row(2, "b"), new Row(5, "c"));
        assertEquals(List.of(List.of(new Row(5, "a"), new Row(5, "c")), List.of(new Row(2, "b"))), groups);
        assertEquals(List.of(new Row(1, "a"), new Row(1, "c"), new Row(2, "b")), flat(groups));
    }

    @Test
    void loneGroupRowsStandAloneAndKeepTheirNumber() {
        List<List<Row>> groups = ConditionGrouping.parse(
                List.of(new Row(0, "a"), new Row(0, "b"), new Row(3, "c"), new Row(3, "d")), Row::group, 0);
        assertEquals(3, groups.size());
        assertEquals(List.of(new Row(0, "a"), new Row(0, "b"), new Row(1, "c"), new Row(1, "d")),
                ConditionGrouping.flatten(groups, Row::withGroup, 0));
        assertEquals(1, ConditionGrouping.numberedGroups(groups, 0));
        assertEquals(3, ConditionGrouping.numberedGroups(groups, ConditionGrouping.NO_LONE_GROUP));
    }

    @Test
    void rowOperationsKeepOrderAndDropEmptyGroups() {
        List<List<Row>> groups = parse(new Row(1, "a"), new Row(2, "b"));
        groups = ConditionGrouping.addRow(groups, 0, new Row(9, "x"));
        assertEquals(List.of(new Row(1, "a"), new Row(1, "x"), new Row(2, "b")), flat(groups));
        groups = ConditionGrouping.replaceRow(groups, 0, 1, new Row(9, "y"));
        groups = ConditionGrouping.removeRow(groups, 1, 0);
        assertEquals(List.of(new Row(1, "a"), new Row(1, "y")), flat(groups));
        groups = ConditionGrouping.addGroup(groups, List.of(new Row(7, "z")));
        assertEquals(new Row(2, "z"), flat(groups).get(2));
    }

    @Test
    void groupOperations() {
        List<List<Row>> groups = parse(new Row(1, "a"), new Row(2, "b"), new Row(3, "c"));
        assertEquals(List.of("c", "a", "b"), names(ConditionGrouping.moveGroup(groups, 2, -5)));
        assertEquals(List.of("a", "c", "b"), names(ConditionGrouping.moveGroup(groups, 1, 1)));
        assertEquals(groups, ConditionGrouping.moveGroup(groups, 0, -1));
        assertEquals(List.of("a", "a", "b", "c"), names(ConditionGrouping.duplicateGroup(groups, 0)));
        assertEquals(List.of(new Row(1, "a"), new Row(2, "a"), new Row(3, "b"), new Row(4, "c")),
                flat(ConditionGrouping.duplicateGroup(groups, 0)));
        assertEquals(List.of("a", "c"), names(ConditionGrouping.removeGroup(groups, 1)));
    }

    private static List<String> names(List<List<Row>> groups) {
        return groups.stream().flatMap(List::stream).map(Row::name).toList();
    }
}
