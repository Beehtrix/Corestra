package dev.nquangit.corestra.ui.manual;

import dev.nquangit.corestra.ui.component.EnumLabels;
import dev.nquangit.corestra.manual.ManualWatchHook;
import dev.nquangit.corestra.ui.component.EmptyHint;
import dev.nquangit.corestra.ui.component.StyledButton;
import dev.nquangit.corestra.watch.WatchResult;

import javax.swing.*;
import javax.swing.table.AbstractTableModel;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;

/**
 * Manual Testing "Watch" details tab: one table row per Watch key of every manual send that ran a Watch. The
 * runtime toggle and "Probe as" live in the Watch tab's Console (one place); this tab shows their state and a
 * link there. Values are shown raw; the selected row's full values and the
 * result notes are shown wrapped below. PASS/FAIL only come from the user's Watch expectations.
 */
public final class ManualWatchPanel extends JPanel {
    static final int MAX_LINES = 500;
    private static final String[] COLUMNS = {"Lane", "Key", "Before", "After", "Δ", "Expectation", "Result"};

    private final ManualWatchHook hook;
    private final List<Line> lines = new ArrayList<>();
    private final Map<String, String> fallbackNames = new LinkedHashMap<>();
    private final Model model = new Model();
    private final JTable table = new JTable(model);
    private final JTextArea detail = new JTextArea(4, 40);
    private final JLabel state = new JLabel();
    private final JButton openWatch = StyledButton.ghost("Change in the Watch tab ›");
    private Runnable openWatchTab;
    private Function<String, String> laneNames = key -> null;

    /** Creates the tab over the shared hook and subscribes to its results. */
    public ManualWatchPanel(ManualWatchHook hook) {
        super(new BorderLayout(4, 4));
        this.hook = Objects.requireNonNull(hook);
        state.setName("manualWatchState");
        openWatch.setToolTipText("\"Run on manual sends\" and \"Probe as\" are set in Watch › Console");
        openWatch.addActionListener(e -> { if (openWatchTab != null) openWatchTab.run(); });
        openWatch.setVisible(false);
        JButton clear = StyledButton.neutral("Clear");
        clear.setToolTipText("Clear the results shown here");
        clear.addActionListener(e -> { lines.clear(); model.fireTableDataChanged(); detail.setText(""); });
        JPanel top = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 2));
        top.add(state); top.add(openWatch); top.add(clear);
        add(top, BorderLayout.NORTH);
        hook.addSettingsListener(() -> SwingUtilities.invokeLater(this::updateState));
        updateState();
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.getSelectionModel().addListSelectionListener(e -> showDetail());
        detail.setEditable(false); detail.setLineWrap(true); detail.setWrapStyleWord(false);
        JSplitPane split = new JSplitPane(JSplitPane.VERTICAL_SPLIT,
                EmptyHint.wrap(table, "Turn on \"Run on manual sends\" in Watch › Console, then send a request in a Watch scope"), new JScrollPane(detail));
        split.setResizeWeight(.7);
        add(split, BorderLayout.CENTER);
        hook.addListener(result -> SwingUtilities.invokeLater(() -> show(result)));
    }

    /** Sets how lane keys are displayed (null name = "Run N"); the lane UI wires lane names here. */
    public void setLaneNames(Function<String, String> names) {
        laneNames = names == null ? key -> null : names;
        model.fireTableDataChanged(); updateState();
    }

    /** Shows the "Change in the Watch tab" link, which runs {@code open} (bootstrap: select Watch › Console). */
    public void setOpenWatchTab(Runnable open) {
        openWatchTab = open;
        openWatch.setVisible(open != null);
    }

    private void updateState() {
        String owner = hook.probeAs();
        state.setText("Watch on manual sends: " + (hook.isEnabled() ? "On" : "Off") + " · probe as "
                + (owner.isEmpty() ? "this lane" : laneLabel(owner)));
    }

    /** Adds one result (EDT). */
    void show(ManualWatchHook.Result result) {
        WatchResult watch = result.result();
        if (watch.rows().isEmpty()) lines.add(new Line(result.laneKey(), "—", "", "", "", "", EnumLabels.label(watch.status()), watch));
        for (WatchResult.Row row : watch.rows()) {
            lines.add(new Line(result.laneKey(), row.key(), raw(row.beforeRaw()), raw(row.afterRaw()), delta(row.delta()),
                    row.explanation(), verdict(row), watch));
        }
        while (lines.size() > MAX_LINES) lines.removeFirst();
        model.fireTableDataChanged();
        int last = lines.size() - 1;
        if (last >= 0) table.setRowSelectionInterval(last, last);
    }

    static String verdict(WatchResult.Row row) {
        return switch (row.verdict()) {
            case OK -> "PASS";
            case FAIL -> "FAIL";
            case ERROR -> "ERROR";
            case INFO -> row.changed() ? "CHANGED" : "NO CHANGE";
        };
    }

    private static String raw(String value) { return value == null ? "(absent)" : value; }

    private static String delta(BigDecimal delta) {
        if (delta == null) return "";
        return (delta.signum() > 0 ? "+" : "") + delta.toPlainString();
    }

    /** Display name of a lane key: its lane name, else "Run N" (EDT). */
    public String laneLabel(String key) {
        String name = laneNames.apply(key);
        if (name != null && !name.isBlank()) return name;
        return fallbackNames.computeIfAbsent(key, k -> "Run " + (fallbackNames.size() + 1));
    }

    private void showDetail() {
        int row = table.getSelectedRow();
        if (row < 0 || row >= lines.size()) { detail.setText(""); return; }
        Line line = lines.get(row);
        StringBuilder text = new StringBuilder();
        text.append(laneLabel(line.lane)).append(" · ").append(line.result.watchName()).append(" · ").append(line.result.status())
                .append(line.result.settled() ? " · settled after " + line.result.settleMillis() + " ms" : " · not settled").append('\n');
        text.append("Key: ").append(line.key).append("\nBefore: ").append(line.before).append("\nAfter: ").append(line.after).append('\n');
        if (!line.expectation.isEmpty()) text.append("Expectation: ").append(line.expectation).append('\n');
        for (String note : line.result.notes()) text.append("Note: ").append(note).append('\n');
        detail.setText(text.toString()); detail.setCaretPosition(0);
    }

    private record Line(String lane, String key, String before, String after, String delta, String expectation,
                        String verdict, WatchResult result) { }

    private final class Model extends AbstractTableModel {
        @Override public int getRowCount() { return lines.size(); }
        @Override public int getColumnCount() { return COLUMNS.length; }
        @Override public String getColumnName(int column) { return COLUMNS[column]; }
        @Override public Object getValueAt(int row, int column) {
            Line line = lines.get(row);
            return switch (column) {
                case 0 -> laneLabel(line.lane);
                case 1 -> line.key;
                case 2 -> line.before;
                case 3 -> line.after;
                case 4 -> line.delta;
                case 5 -> line.expectation;
                default -> line.verdict;
            };
        }
    }
}
