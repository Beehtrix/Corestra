package dev.nquangit.corestra.ui.component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiFunction;
import java.util.function.ToIntFunction;

/**
 * Swing-free regrouping behind {@link ConditionGroups}: rows sharing a group number are AND-ed, groups are OR-ed.
 * Every operation returns new lists; {@link #flatten} renumbers groups densely 1..n (order of groups and of rows
 * inside a group is kept).
 */
public final class ConditionGrouping {
    /** No "lone" group number: every group gets a number. */
    public static final int NO_LONE_GROUP = -1;

    private ConditionGrouping() {
    }

    /**
     * Splits rows into groups in order of first appearance. Rows numbered {@code loneGroup} (e.g. 0 for Auth rules,
     * meaning "matches on its own") each form their own group.
     */
    public static <R> List<List<R>> parse(List<R> rows, ToIntFunction<R> group, int loneGroup) {
        Map<Object, List<R>> byGroup = new LinkedHashMap<>();
        for (R row : rows) {
            int g = group.applyAsInt(row);
            Object key = g == loneGroup && loneGroup != NO_LONE_GROUP ? new Object() : (Object) g;
            byGroup.computeIfAbsent(key, k -> new ArrayList<>()).add(row);
        }
        List<List<R>> out = new ArrayList<>();
        byGroup.values().forEach(list -> out.add(List.copyOf(list)));
        return List.copyOf(out);
    }

    /**
     * Ordered rows with dense group numbers 1..n. With a {@code loneGroup}, single-row groups get that number and
     * do not consume one.
     */
    public static <R> List<R> flatten(List<List<R>> groups, BiFunction<R, Integer, R> setGroup, int loneGroup) {
        List<R> out = new ArrayList<>();
        int next = 1;
        for (List<R> g : groups) {
            if (g.isEmpty()) continue;
            int number = loneGroup != NO_LONE_GROUP && g.size() == 1 ? loneGroup : next++;
            for (R row : g) out.add(setGroup.apply(row, number));
        }
        return List.copyOf(out);
    }

    /** Groups that {@link #flatten} would number (single-row groups are free with a lone group). */
    public static <R> int numberedGroups(List<List<R>> groups, int loneGroup) {
        int n = 0;
        for (List<R> g : groups) if (!g.isEmpty() && (loneGroup == NO_LONE_GROUP || g.size() > 1)) n++;
        return n;
    }

    /** Appends {@code row} to group {@code index} (AND). */
    public static <R> List<List<R>> addRow(List<List<R>> groups, int index, R row) {
        List<List<R>> out = mutable(groups);
        List<R> g = new ArrayList<>(out.get(index));
        g.add(row);
        out.set(index, List.copyOf(g));
        return List.copyOf(out);
    }

    /** Appends a new group holding {@code rows} (OR). */
    public static <R> List<List<R>> addGroup(List<List<R>> groups, List<R> rows) {
        List<List<R>> out = mutable(groups);
        if (!rows.isEmpty()) out.add(List.copyOf(rows));
        return List.copyOf(out);
    }

    /** Replaces one row. */
    public static <R> List<List<R>> replaceRow(List<List<R>> groups, int index, int row, R value) {
        List<List<R>> out = mutable(groups);
        List<R> g = new ArrayList<>(out.get(index));
        g.set(row, value);
        out.set(index, List.copyOf(g));
        return List.copyOf(out);
    }

    /** Removes one row; a group left empty disappears. */
    public static <R> List<List<R>> removeRow(List<List<R>> groups, int index, int row) {
        List<List<R>> out = mutable(groups);
        List<R> g = new ArrayList<>(out.get(index));
        g.remove(row);
        if (g.isEmpty()) out.remove(index);
        else out.set(index, List.copyOf(g));
        return List.copyOf(out);
    }

    /** Removes a whole group. */
    public static <R> List<List<R>> removeGroup(List<List<R>> groups, int index) {
        List<List<R>> out = mutable(groups);
        out.remove(index);
        return List.copyOf(out);
    }

    /** Inserts a copy of group {@code index} right after it (rows are immutable, so sharing them is safe). */
    public static <R> List<List<R>> duplicateGroup(List<List<R>> groups, int index) {
        List<List<R>> out = mutable(groups);
        out.add(index + 1, out.get(index));
        return List.copyOf(out);
    }

    /** Moves group {@code index} by {@code delta} positions (clamped). */
    public static <R> List<List<R>> moveGroup(List<List<R>> groups, int index, int delta) {
        int target = Math.max(0, Math.min(groups.size() - 1, index + delta));
        if (target == index) return groups;
        List<List<R>> out = mutable(groups);
        out.add(target, out.remove(index));
        return List.copyOf(out);
    }

    private static <R> List<List<R>> mutable(List<List<R>> groups) {
        return new ArrayList<>(groups);
    }
}
