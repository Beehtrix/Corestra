package dev.nquangit.corestra.ui.flowise;

import dev.nquangit.corestra.flow.FlowDefinition;
import dev.nquangit.corestra.flow.FlowStep;
import dev.nquangit.corestra.flow.execution.ExecutionResult;
import dev.nquangit.corestra.flow.execution.StepExecutionRecord;
import dev.nquangit.corestra.flow.rule.InjectRule;
import dev.nquangit.corestra.ui.access.AccessUiController;
import dev.nquangit.corestra.ui.component.EmptyHint;
import dev.nquangit.corestra.ui.component.RowActions;
import dev.nquangit.corestra.ui.component.StatusPill;
import dev.nquangit.corestra.ui.component.UiPalette;

import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTable;
import javax.swing.ListSelectionModel;
import javax.swing.SwingConstants;
import javax.swing.table.DefaultTableModel;
import java.awt.BorderLayout;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Shows the most recent execution result for the active flow: a one-line summary and a per-step table
 * (Step, Status, Code, Duration, Variables). Runs are started from the flow toolbar ({@link FlowToolbar}).
 */
public final class ExecutionPanel extends JPanel {

    private static final String[] COLUMNS = {"Step", "Status", "Code", "Duration (ms)", "Variables"};

    private final FlowWorkspaceController controller;
    private final JLabel summaryLabel = new JLabel("No execution results yet.", SwingConstants.LEFT);
    private final DefaultTableModel tableModel;
    private final List<String> rowStepIds = new ArrayList<>();

    /** Creates an execution panel wired to the supplied controller. */
    public ExecutionPanel(FlowWorkspaceController controller) {
        this(controller, null);
    }

    /** Kept for callers; the Run Context now lives in the flow toolbar. */
    public ExecutionPanel(FlowWorkspaceController controller, AccessUiController accessController) {
        super(new BorderLayout());
        this.controller = Objects.requireNonNull(controller, "controller");
        tableModel = new DefaultTableModel(COLUMNS, 0) {
            @Override public boolean isCellEditable(int row, int column) { return false; }
        };
        JTable table = new JTable(tableModel);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.setFillsViewportHeight(true);
        table.getTableHeader().setReorderingAllowed(false);
        table.getColumnModel().getColumn(0).setPreferredWidth(200);
        table.getColumnModel().getColumn(1).setPreferredWidth(60);
        table.getColumnModel().getColumn(2).setPreferredWidth(45);
        table.getColumnModel().getColumn(3).setPreferredWidth(95);
        table.getColumnModel().getColumn(4).setPreferredWidth(70);
        table.getColumnModel().getColumn(1).setCellRenderer(StatusPill.renderer(
                value -> "OK".equals(value) ? UiPalette.Tone.OK : UiPalette.Tone.BAD, String::valueOf));
        RowActions.on(table).edit("Select this step", () -> showStepOfSelectedRow(table)).install();

        summaryLabel.setBorder(BorderFactory.createEmptyBorder(4, 6, 4, 6));
        add(summaryLabel, BorderLayout.NORTH);
        add(EmptyHint.wrap(table, "No run yet. Use ▶ Run flow or ▶ Run step in the toolbar above."), BorderLayout.CENTER);

        controller.addFlowChangeListener(this::refresh);
        refresh();
    }

    static List<String> missingScopedVariables(
            FlowDefinition flow,
            FlowStep onlyStep,
            Map<String, String> initialVariables) {
        LinkedHashSet<String> available = new LinkedHashSet<>(initialVariables.keySet());
        available.addAll(flow.rules().defaultVariables().keySet());
        LinkedHashSet<String> missing = new LinkedHashSet<>();
        List<FlowStep> steps = onlyStep == null ? dev.nquangit.corestra.flow.FlowStepEffective.materialize(flow).steps()
                : List.of(dev.nquangit.corestra.flow.FlowStepEffective.of(flow, onlyStep));
        for (FlowStep step : steps) {
            if (onlyStep == null && !step.enabled()) {
                continue;
            }
            for (InjectRule rule : step.injectRules()) {
                if (!rule.enabled()) {
                    continue;
                }
                for (String key : rule.referencedVariableKeys()) {
                    if (isProfileScoped(key) && !available.contains(key)) {
                        missing.add(key);
                    }
                }
            }
            step.extractRules().stream().filter(rule -> rule.enabled())
                    .forEach(rule -> available.add(rule.targetVariableName()));
        }
        return List.copyOf(missing);
    }

    private static boolean isProfileScoped(String key) {
        return key.startsWith("credentials.") || key.startsWith("auth.") || key.startsWith("data.");
    }

    private void refresh() {
        tableModel.setRowCount(0);
        rowStepIds.clear();
        ExecutionResult result = controller.lastExecutionResult();
        if (result == null) {
            summaryLabel.setText("No execution results yet.");
            summaryLabel.setToolTipText(null);
            summaryLabel.setForeground(UiPalette.muted());
            return;
        }
        String message = result.success() ? "Last run: SUCCESS — " + result.flowName()
                : "Last run: FAILED — " + result.failureMessage();
        summaryLabel.setText(message);
        summaryLabel.setToolTipText(message);
        summaryLabel.setForeground((result.success() ? UiPalette.Tone.OK : UiPalette.Tone.BAD).foreground());

        FlowDefinition active = controller.activeFlow();
        for (StepExecutionRecord record : result.stepRecords()) {
            rowStepIds.add(record.stepId());
            long duration = record.completedAtEpochMillis() - record.startedAtEpochMillis();
            tableModel.addRow(new Object[]{
                    FlowLabels.stepLabel(active, record.stepId()),
                    record.success() ? "OK" : "FAIL",
                    record.responseStatusCode() > 0 ? record.responseStatusCode() : "-",
                    duration,
                    record.extractedVariables().size()
            });
        }
    }

    private void showStepOfSelectedRow(JTable table) {
        int row = table.getSelectedRow();
        FlowDefinition active = controller.activeFlow();
        if (active == null || row < 0 || row >= rowStepIds.size()) return;
        active.steps().stream().filter(step -> step.id().equals(rowStepIds.get(row))).findFirst()
                .ifPresent(controller::setSelectedStep);
    }
}
