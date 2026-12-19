package dev.nquangit.corestra.ui.flowise;

import dev.nquangit.corestra.ui.component.Tooltips;
import dev.nquangit.corestra.ui.component.EnumLabels;
import dev.nquangit.corestra.ui.component.MessageDialogs;
import dev.nquangit.corestra.ui.component.ConditionalCells;
import dev.nquangit.corestra.ui.component.EmptyHint;

import dev.nquangit.corestra.flow.FlowDefinition;
import dev.nquangit.corestra.flow.FlowStep;
import dev.nquangit.corestra.flow.execution.FlowEngine;
import dev.nquangit.corestra.flow.control.ConditionMatchPolicy;
import dev.nquangit.corestra.flow.control.ConditionValueSource;
import dev.nquangit.corestra.flow.control.StepAction;
import dev.nquangit.corestra.flow.control.StepActionType;
import dev.nquangit.corestra.flow.control.StepCondition;
import dev.nquangit.corestra.flow.control.StepConditionActionRule;
import dev.nquangit.corestra.flow.control.StepConditionOperator;
import dev.nquangit.corestra.flow.control.StepConditionSource;
import dev.nquangit.corestra.ui.component.FormDialogs;
import dev.nquangit.corestra.ui.component.RowActions;
import dev.nquangit.corestra.ui.component.SegmentedControl;
import dev.nquangit.corestra.ui.component.StyledButton;
import dev.nquangit.corestra.ui.component.TableHeaderBar;
import dev.nquangit.corestra.ui.component.UiPalette;

import javax.swing.BorderFactory;
import javax.swing.DefaultCellEditor;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JSplitPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.table.DefaultTableModel;
import javax.swing.table.TableCellEditor;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Displays and edits post-step If/Then (condition &amp; action) rules for the selected flow step: one line per rule
 * ({@link ConditionActionText}), a check box toggles it, a pill shows what it did in the last run of the flow.
 */
public final class ConditionActionPanel extends JPanel {
    private static final String[] COLUMNS = {"Rule"};

    private final FlowWorkspaceController controller;
    private final DefaultTableModel model;
    private final JTable table;
    private final TableHeaderBar bar;

    /**
     * Creates a condition/action editor panel.
     *
     * @param controller workspace controller
     */
    public ConditionActionPanel(FlowWorkspaceController controller) {
        super(new BorderLayout());
        this.controller = Objects.requireNonNull(controller, "controller");
        this.model = readOnlyModel();
        this.table = new JTable(model) {
            @Override public javax.swing.JToolTip createToolTip() {
                javax.swing.JToolTip tip = new dev.nquangit.corestra.ui.component.MultiLineToolTip();
                tip.setComponent(this);
                return tip;
            }

            @Override public String getToolTipText(java.awt.event.MouseEvent event) {
                int row = rowAtPoint(event.getPoint());
                return row < 0 ? null : tooltip(row);
            }
        };
        javax.swing.ToolTipManager.sharedInstance().registerComponent(table);
        RuleRowRenderer renderer = new RuleRowRenderer();
        table.setDefaultRenderer(Object.class, renderer);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.setFillsViewportHeight(true);
        table.setTableHeader(null);
        table.setShowGrid(false);
        table.setIntercellSpacing(new Dimension(0, 1));
        table.setRowHeight(renderer.rowHeight(table));
        table.addMouseListener(new java.awt.event.MouseAdapter() {
            @Override public void mousePressed(java.awt.event.MouseEvent event) {
                int row = table.rowAtPoint(event.getPoint());
                if (row < 0 || !javax.swing.SwingUtilities.isLeftMouseButton(event) || event.getClickCount() != 1
                        || event.getX() > RuleRowRenderer.CHECK_WIDTH) return;
                table.setRowSelectionInterval(row, row);
                toggleRule();
                event.consume();
            }
        });
        bar = RowActions.on(table).add("Add rule", this::addRule).edit(this::editRule)
                .item("Duplicate", this::duplicateRule)
                .item("Enable / disable", this::toggleRule)
                .item("Move up", dev.nquangit.corestra.actions.HotkeyAction.MOVE_UP, () -> moveRule(-1))
                .item("Move down", dev.nquangit.corestra.actions.HotkeyAction.MOVE_DOWN, () -> moveRule(1))
                .remove(this::removeRule)
                .clearAll("rules", this::clearAllRules).install().headerBar("If / Then · 0");
        bar.setToolTipText(Tooltips.text("Rules run after this step's response, top to bottom: retry, sleep, stop or run another flow. "
                + "Click the check box to turn one off; double-click edits."));
        JPanel content = new JPanel(new BorderLayout(0, 2));
        content.setBorder(BorderFactory.createEmptyBorder(2, 6, 4, 6));
        content.add(bar, BorderLayout.NORTH);
        content.add(EmptyHint.wrap(table, "No If/Then rules: the flow continues after this step's response."), BorderLayout.CENTER);
        add(content, BorderLayout.CENTER);
        controller.addFlowChangeListener(this::refresh);
        refresh();
    }

    private static DefaultTableModel readOnlyModel() {
        return new DefaultTableModel(COLUMNS, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };
    }

    private void refresh() {
        int selected = table.getSelectedRow();
        model.setRowCount(0);
        FlowStep step = controller.selectedStep();
        bar.setTitle("If / Then · " + (step == null ? 0 : step.conditionActionRules().size()));
        if (step == null) {
            return;
        }
        FlowDefinition flow = controller.activeFlow();
        var result = controller.lastExecutionResult();
        boolean sameFlow = flow != null && result != null && result.flowId().equals(flow.id());
        for (StepConditionActionRule rule : step.conditionActionRules()) {
            ConditionActionText.LastRun last = sameFlow && rule.enabled() ? ConditionActionText.lastRun(rule, step.id(), result) : null;
            UiPalette.Tone tone = last == null ? null : switch (last.outcome()) {
                case FIRED -> UiPalette.Tone.OK;
                case FAILED -> UiPalette.Tone.BAD;
                case NOT_MATCHED -> UiPalette.Tone.MUTED;
            };
            model.addRow(new Object[]{new RuleRowRenderer.Row(rule, ConditionActionText.line(rule, this::flowName), rule.enabled(),
                    false, false, last == null ? null : last.text(), tone)});
        }
        if (selected >= 0 && selected < model.getRowCount()) table.setRowSelectionInterval(selected, selected);
    }

    private String flowName(String flowId) {
        return FlowLabels.flowLabels(controller.flows()).get(flowId);
    }

    /** Name, then each enabled condition and action on its own line. */
    private String tooltip(int row) {
        FlowStep step = controller.selectedStep();
        if (step == null || row >= step.conditionActionRules().size()) return null;
        StepConditionActionRule rule = step.conditionActionRules().get(row);
        List<String> lines = new ArrayList<>();
        lines.add(rule.name() + (rule.enabled() ? "" : " (off)"));
        List<StepCondition> conditions = rule.conditions().stream().filter(StepCondition::enabled).toList();
        lines.add(conditions.isEmpty() ? "When: always" : "When " + (rule.matchPolicy() == ConditionMatchPolicy.ANY ? "any" : "all") + " of:");
        conditions.forEach(condition -> lines.add("  " + ConditionActionText.condition(condition)));
        lines.add("Then:");
        rule.actions().stream().filter(StepAction::enabled).forEach(action -> lines.add("  " + ConditionActionText.action(action, this::flowName)));
        Object value = model.getValueAt(row, 0);
        if (value instanceof RuleRowRenderer.Row shown && shown.pill() != null) lines.add("Last run: " + shown.pill());
        return String.join("\n", lines);
    }

    private void moveRule(int direction) {
        FlowStep step = controller.selectedStep();
        int row = table.getSelectedRow();
        int target = row + direction;
        if (step == null || row < 0 || row >= step.conditionActionRules().size() || target < 0 || target >= step.conditionActionRules().size()) {
            return;
        }
        List<StepConditionActionRule> rules = new ArrayList<>(step.conditionActionRules());
        rules.add(target, rules.remove(row));
        saveStep(step.withConditionActionRules(rules));
        table.setRowSelectionInterval(target, target);
    }

    private void addRule() {
        FlowStep step = controller.selectedStep();
        if (step == null) {
            return;
        }
        RuleDialog.show(this, null, controller.flows()).ifPresent(saved ->
                saveStep(step.withConditionActionRules(append(step.conditionActionRules(), saved))));
    }

    private void editRule() {
        FlowStep step = controller.selectedStep();
        int row = table.getSelectedRow();
        if (step == null || row < 0 || row >= step.conditionActionRules().size()) {
            return;
        }
        StepConditionActionRule existing = step.conditionActionRules().get(row);
        RuleDialog.show(this, existing, controller.flows()).ifPresent(saved ->
                saveStep(step.withConditionActionRules(replace(step.conditionActionRules(), row, saved))));
    }

    private void toggleRule() {
        FlowStep step = controller.selectedStep();
        int row = table.getSelectedRow();
        if (step == null || row < 0 || row >= step.conditionActionRules().size()) {
            return;
        }
        StepConditionActionRule rule = step.conditionActionRules().get(row);
        saveStep(step.withConditionActionRules(replace(step.conditionActionRules(), row, new StepConditionActionRule(
                rule.id(), rule.name(), !rule.enabled(), rule.matchPolicy(), rule.conditions(), rule.actions()))));
    }

    private void duplicateRule() {
        FlowStep step = controller.selectedStep();
        int row = table.getSelectedRow();
        if (step == null || row < 0 || row >= step.conditionActionRules().size()) {
            return;
        }
        saveStep(step.withConditionActionRules(RuleDuplicates.conditionAction(step.conditionActionRules(), row)));
        if (row + 1 < table.getRowCount()) table.setRowSelectionInterval(row + 1, row + 1);
    }

    private void removeRule() {
        FlowStep step = controller.selectedStep();
        int row = table.getSelectedRow();
        if (step == null || row < 0 || row >= step.conditionActionRules().size()) {
            return;
        }
        saveStep(step.withConditionActionRules(remove(step.conditionActionRules(), row)));
    }

    /** Clear all: saves the step with no rules, like removing each one. */
    void clearAllRules() {
        FlowStep step = controller.selectedStep();
        if (step == null || step.conditionActionRules().isEmpty()) {
            return;
        }
        saveStep(step.withConditionActionRules(List.of()));
    }

    private void saveStep(FlowStep updatedStep) {
        FlowDefinition active = controller.activeFlow();
        if (active == null) {
            return;
        }
        List<FlowStep> newSteps = new ArrayList<>(active.steps());
        for (int i = 0; i < newSteps.size(); i++) {
            if (newSteps.get(i).id().equals(updatedStep.id())) {
                newSteps.set(i, updatedStep);
                break;
            }
        }
        FlowDefinition updated = new FlowDefinition(
                active.id(), active.name(), active.description(), active.enabled(),
                newSteps, active.rules(), active.aggregation(), active.triggerConfig());
        controller.updateFlow(updated);
        controller.setSelectedStep(updatedStep);
    }

    private static <T> List<T> append(List<T> values, T value) {
        List<T> updated = new ArrayList<>(values);
        updated.add(value);
        return updated;
    }

    private static <T> List<T> replace(List<T> values, int index, T value) {
        List<T> updated = new ArrayList<>(values);
        updated.set(index, value);
        return updated;
    }

    private static <T> List<T> remove(List<T> values, int index) {
        List<T> updated = new ArrayList<>(values);
        updated.remove(index);
        return updated;
    }

    private static final class RuleDialog {
        private final JTextField name = new JTextField(24);
        private final JCheckBox enabled = new JCheckBox("Enabled");
        private final SegmentedControl<ConditionMatchPolicy> matchPolicy = new SegmentedControl<ConditionMatchPolicy>()
                .addSegment(ConditionMatchPolicy.ALL, "All conditions", "Every enabled condition must match (AND)")
                .addSegment(ConditionMatchPolicy.ANY, "Any condition", "At least one enabled condition matches (OR)");
        private final JLabel error = new JLabel(" ");
        private final ConditionTable conditions;
        private final ActionTable actions;
        private final String id;

        private RuleDialog(StepConditionActionRule initial, List<FlowDefinition> flows) {
            this.id = initial == null ? UUID.randomUUID().toString() : initial.id();
            name.setText(initial == null ? "New Condition Action Rule" : initial.name());
            enabled.setSelected(initial == null || initial.enabled());
            matchPolicy.setSelected(initial == null ? ConditionMatchPolicy.ALL : initial.matchPolicy());
            conditions = new ConditionTable(initial == null ? List.of() : initial.conditions());
            actions = new ActionTable(initial == null ? List.of() : initial.actions(), flows);
            dev.nquangit.corestra.ui.component.ThemeChanges.foreground(error, () -> UiPalette.Tone.BAD.foreground());
        }

        private static Optional<StepConditionActionRule> show(
                Component parent,
                StepConditionActionRule initial,
                List<FlowDefinition> flows) {
            RuleDialog editor = new RuleDialog(initial, flows);
            JPanel panel = editor.panel();
            while (FormDialogs.showForm(parent, panel,
                    initial == null ? "Add Condition & Actions" : "Edit Condition & Actions", "flowise.conditionRule")) {
                try {
                    return Optional.of(editor.toRule());
                } catch (IllegalArgumentException exception) {
                    editor.error.setText(exception.getMessage()); // shown inline; the form reopens as it was
                }
            }
            return Optional.empty();
        }

        private JPanel panel() {
            JPanel top = new JPanel(new GridBagLayout());
            top.setBorder(BorderFactory.createEmptyBorder(0, 0, 6, 0));
            top.add(new JLabel("Name"), constraints(0, 0, 0, GridBagConstraints.NONE));
            top.add(name, constraints(1, 0, 1, GridBagConstraints.HORIZONTAL));
            top.add(enabled, constraints(2, 0, 0, GridBagConstraints.NONE));
            matchPolicy.setToolTipText("For HTTP 403 or 429 use one Response status IN 403,429 condition, or two equals conditions with Any.");

            JPanel conditionsPage = new JPanel(new BorderLayout(0, 2));
            conditionsPage.add(conditions.headerBar("When").addTrailing(matchPolicy), BorderLayout.NORTH);
            conditionsPage.add(conditions, BorderLayout.CENTER);
            JPanel actionsPage = new JPanel(new BorderLayout(0, 2));
            actionsPage.add(actions.headerBar("Then, top to bottom"), BorderLayout.NORTH);
            actionsPage.add(actions, BorderLayout.CENTER);
            JSplitPane split = new JSplitPane(JSplitPane.VERTICAL_SPLIT, conditionsPage, actionsPage);
            split.setResizeWeight(0.55);
            split.setBorder(BorderFactory.createEmptyBorder());

            JPanel panel = new JPanel(new BorderLayout());
            panel.setPreferredSize(new Dimension(760, 440));
            panel.add(top, BorderLayout.NORTH);
            panel.add(split, BorderLayout.CENTER);
            panel.add(error, BorderLayout.SOUTH);
            return panel;
        }

        private StepConditionActionRule toRule() {
            String trimmedName = name.getText().strip();
            if (trimmedName.isBlank()) {
                throw new IllegalArgumentException("Rule name must not be blank");
            }
            List<StepCondition> configuredConditions = conditions.conditions();
            if (enabled.isSelected()) validateConditions(matchPolicy.getSelected(), configuredConditions);
            return new StepConditionActionRule(
                    id,
                    trimmedName,
                    enabled.isSelected(),
                    matchPolicy.getSelected(),
                    configuredConditions,
                    actions.actions());
        }

        private static GridBagConstraints constraints(int x, int y, double weightX, int fill) {
            GridBagConstraints constraints = new GridBagConstraints();
            constraints.gridx = x;
            constraints.gridy = y;
            constraints.weightx = weightX;
            constraints.insets = new Insets(2, 2, 2, 6);
            constraints.anchor = GridBagConstraints.WEST;
            constraints.fill = fill;
            return constraints;
        }
    }

    static final class ConditionTable extends JPanel {
        private static final String[] COLUMNS = {
                "Enabled", "Source", "Selector", "Operator", "Value Source", "Expected", "Case", "Negate", "Id"};

        private final DefaultTableModel model = new DefaultTableModel(COLUMNS, 0) {
            @Override
            public Class<?> getColumnClass(int columnIndex) {
                return switch (columnIndex) {
                    case 0, 6, 7 -> Boolean.class;
                    default -> Object.class;
                };
            }

            @Override
            public boolean isCellEditable(int row, int column) {
                return applies(row, column);
            }

            @Override
            public void setValueAt(Object aValue, int row, int column) {
                super.setValueAt(aValue, row, column);
                if (column != 1 && column != 3) return;
                if (!applies(row, 2) && !text(row, 2, "").isEmpty()) super.setValueAt("", row, 2);
                if (!applies(row, 4) && getValueAt(row, 4) != ConditionValueSource.STATIC) super.setValueAt(ConditionValueSource.STATIC, row, 4);
                if (!applies(row, 5) && !text(row, 5, "").isEmpty()) super.setValueAt("", row, 5);
                if (!applies(row, 6) && bool(row, 6)) super.setValueAt(false, row, 6);
            }
        };
        private final JTable table = EnumLabels.install(new JTable(model));
        private final RowActions rows;

        /** Selector only for named lookups; value and Case only where the operator compares (Case not for regex/numbers). */
        private boolean applies(int row, int column) {
            StepConditionOperator operator = enumValue(row, 3, StepConditionOperator.class, StepConditionOperator.EQUALS);
            return switch (column) {
                case 2 -> enumValue(row, 1, StepConditionSource.class, StepConditionSource.RESPONSE_STATUS).usesSelector();
                case 4, 5 -> operator.needsValue();
                case 6 -> operator.needsValue() && !operator.isNumeric() && operator != StepConditionOperator.MATCHES_REGEX;
                default -> true;
            };
        }

        ConditionTable(List<StepCondition> conditions) {
            super(new BorderLayout());
            table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
            table.setFillsViewportHeight(true);
            table.getColumnModel().getColumn(1).setCellEditor(new DefaultCellEditor(EnumLabels.combo(StepConditionSource.values())));
            table.getColumnModel().getColumn(3).setCellEditor(new DefaultCellEditor(EnumLabels.combo(StepConditionOperator.values())));
            table.getColumnModel().getColumn(4).setCellEditor(new DefaultCellEditor(EnumLabels.combo(ConditionValueSource.values())));
            hideIdColumn(table, 8);
            ConditionalCells.install(table, 2, row -> applies(row, 2), null,
                    row -> switch (enumValue(row, 1, StepConditionSource.class, StepConditionSource.RESPONSE_STATUS)) {
                        case RESPONSE_HEADER, REQUEST_HEADER -> "Header name";
                        case RESPONSE_FORM_FIELD, REQUEST_FORM_FIELD -> "Form field name";
                        case VARIABLE -> "Variable name";
                        default -> "JSON path, for example data.status";
                    });
            ConditionalCells.install(table, 4, row -> applies(row, 4), null,
                    row -> "STATIC compares with Expected as typed; VARIABLE reads the variable named in Expected");
            ConditionalCells.install(table, 5, row -> applies(row, 5), null,
                    row -> enumValue(row, 4, ConditionValueSource.class, ConditionValueSource.STATIC) == ConditionValueSource.VARIABLE
                            ? "Name of the variable holding the expected value" : switch (enumValue(row, 3, StepConditionOperator.class, StepConditionOperator.EQUALS)) {
                        case IN -> "Comma-separated values, for example 403,429";
                        case MATCHES_REGEX -> "Regular expression";
                        case NUMERIC_GT, NUMERIC_GTE, NUMERIC_LT, NUMERIC_LTE -> "Number";
                        default -> "Text to compare";
                    });
            ConditionalCells.install(table, 6, row -> applies(row, 6), null, row -> "Tick to compare case-sensitively");
            setConditions(conditions);
            table.getTableHeader().setToolTipText(Tooltips.text("EXECUTION_FAILURE / EQUALS / true matches failed execution, not HTTP 403/429. "
                    + "FAILURE_TYPE: TIMEOUT, CONNECTION_ERROR, CONNECTION_REFUSED, DNS_ERROR, TLS_ERROR, NO_RESPONSE, "
                    + "TRANSPORT_ERROR (IN for a list). RESPONSE_STATUS / NOT_EXISTS = no HTTP response. "
                    + "Input, session binding and cancellation errors remain terminal."));
            Runnable addCondition = () -> model.addRow(new Object[]{
                    true,
                    StepConditionSource.RESPONSE_STATUS,
                    "",
                    StepConditionOperator.EQUALS,
                    ConditionValueSource.STATIC,
                    "200",
                    false,
                    false,
                    UUID.randomUUID().toString()});
            rows = RowActions.on(table).add("Add condition", addCondition).remove(() -> removeSelected(table, model))
                    .clearAll("conditions", this::clearAll).install();
            add(EmptyHint.wrap(table, "No conditions yet.", EmptyHint.action("+ Add condition", addCondition)), BorderLayout.CENTER);
        }

        TableHeaderBar headerBar(String title) {
            return rows.headerBar(title);
        }

        void clearAll() {
            clearRows(table, model);
        }

        private void setConditions(List<StepCondition> conditions) {
            model.setRowCount(0);
            for (StepCondition condition : conditions) {
                model.addRow(new Object[]{
                        condition.enabled(),
                        condition.source(),
                        condition.selector(),
                        condition.operator(),
                        condition.expectedValueSource(),
                        condition.expectedValue(),
                        condition.caseSensitive(),
                        condition.negate(),
                        condition.id()});
            }
        }

        List<StepCondition> conditions() {
            stopEditing(table);
            List<StepCondition> conditions = new ArrayList<>();
            for (int row = 0; row < model.getRowCount(); row++) {
                StepConditionSource source = enumValue(row, 1, StepConditionSource.class, StepConditionSource.RESPONSE_STATUS);
                String selector = text(row, 2, "");
                StepConditionOperator operator = enumValue(row, 3, StepConditionOperator.class, StepConditionOperator.EQUALS);
                conditions.add(new StepCondition(
                        text(row, 8, UUID.randomUUID().toString()),
                        conditionName(source, selector, operator),
                        bool(row, 0),
                        source,
                        selector,
                        operator,
                        enumValue(row, 4, ConditionValueSource.class, ConditionValueSource.STATIC),
                        text(row, 5, ""),
                        bool(row, 6),
                        bool(row, 7)));
            }
            return conditions;
        }

        private String text(int row, int column, String fallback) {
            Object value = model.getValueAt(row, column);
            return value == null ? fallback : value.toString().strip();
        }

        private boolean bool(int row, int column) {
            Object value = model.getValueAt(row, column);
            return value instanceof Boolean bool ? bool : Boolean.parseBoolean(Objects.toString(value, "false"));
        }

        private <T extends Enum<T>> T enumValue(int row, int column, Class<T> type, T fallback) {
            Object value = model.getValueAt(row, column);
            if (type.isInstance(value)) {
                return type.cast(value);
            }
            try {
                return Enum.valueOf(type, Objects.toString(value, fallback.name()));
            } catch (IllegalArgumentException exception) {
                return fallback;
            }
        }
    }

    static final class ActionTable extends JPanel {
        private static final String[] COLUMNS = {"Enabled", "Type", "Parameter", "Id"};

        private final List<FlowOption> flowOptions;
        private final Map<String, StepAction> originalActions = new LinkedHashMap<>();
        private final DefaultTableModel model = new DefaultTableModel(COLUMNS, 0) {
            @Override
            public Class<?> getColumnClass(int columnIndex) {
                return columnIndex == 0 ? Boolean.class : Object.class;
            }

            @Override
            public boolean isCellEditable(int row, int column) {
                return column != 2 || parametersEditable(row);
            }

            @Override
            public void setValueAt(Object aValue, int row, int column) {
                StepActionType before = enumValue(row, 1, StepActionType.class, StepActionType.BREAK_FLOW);
                super.setValueAt(aValue, row, column);
                if (column == 1) {
                    StepActionType type = enumValue(row, 1, StepActionType.class, StepActionType.BREAK_FLOW);
                    if (type != before) {
                        super.setValueAt(switch (type) {
                            case BREAK_FLOW -> "";
                            case SLEEP -> "1";
                            case RETRY_CURRENT_STEP, RETRY_FLOW_FROM_START -> Integer.toString(FlowEngine.DEFAULT_RETRY_LIMIT);
                            case TRIGGER_FLOW -> flowOptions.isEmpty() ? "" : flowOptions.getFirst();
                        }, row, 2);
                    }
                }
            }
        };
        private final JTable table;
        private final RowActions rows;

        ActionTable(List<StepAction> actions, List<FlowDefinition> flows) {
            super(new BorderLayout());
            this.flowOptions = flowOptions(flows);
            this.table = new ActionJTable(model, flowOptions);
            table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
            table.setFillsViewportHeight(true);
            table.getColumnModel().getColumn(1).setCellEditor(new DefaultCellEditor(EnumLabels.combo(StepActionType.values())));
            hideIdColumn(table, 3);
            ConditionalCells.install(table, 2, this::parametersEditable, (row, value) -> {
                String text = Objects.toString(value, "").strip();
                if (text.isEmpty()) return "";
                return switch (enumValue(row, 1, StepActionType.class, StepActionType.BREAK_FLOW)) {
                    case SLEEP -> text + " s";
                    case RETRY_CURRENT_STEP, RETRY_FLOW_FROM_START -> "max " + text + ("1".equals(text) ? " retry" : " retries");
                    default -> text;
                };
            });
            setActions(actions);
            table.getTableHeader().setToolTipText(Tooltips.text("Parameter: Sleep = seconds (0–" + FlowEngine.MAX_SLEEP_SECONDS
                    + "); Retry = additional attempts (0–" + FlowEngine.MAX_RETRY_LIMIT + ", default "
                    + FlowEngine.DEFAULT_RETRY_LIMIT + "); Trigger flow = flow to run. "
                    + "Actions run top to bottom: place Sleep before Retry. Exhausted retries stop the flow."));
            Runnable addAction = () -> model.addRow(new Object[]{
                            true,
                            StepActionType.BREAK_FLOW,
                            "",
                            UUID.randomUUID().toString()});
            rows = RowActions.on(table).add("Add action", addAction)
                    .item("Move up", () -> moveSelected(-1)).item("Move down", () -> moveSelected(1))
                    .remove(() -> removeSelected(table, model))
                    .clearAll("actions", this::clearAll).install();
            add(EmptyHint.wrap(table, "No actions.", EmptyHint.action("+ Add action", addAction)), BorderLayout.CENTER);
        }

        /** Header with visible ↑ / ↓ (order matters: actions run top to bottom). */
        TableHeaderBar headerBar(String title) {
            StyledButton up = StyledButton.icon("↑", "Move up"), down = StyledButton.icon("↓", "Move down");
            up.addActionListener(e -> moveSelected(-1));
            down.addActionListener(e -> moveSelected(1));
            return rows.headerBar(title).addTrailing(down).addTrailing(up);
        }

        void clearAll() {
            clearRows(table, model);
        }

        private void setActions(List<StepAction> actions) {
            model.setRowCount(0);
            originalActions.clear();
            for (StepAction action : actions) {
                originalActions.put(action.id(), action);
                Object parameter = parameterValue(action);
                if (action.type() == StepActionType.TRIGGER_FLOW) {
                    // Show the flow name; a deleted target keeps its id so saving does not retarget it.
                    String flowId = parameter.toString();
                    parameter = flowOptions.stream().filter(option -> option.id().equals(flowId)).findFirst()
                            .orElse(new FlowOption(flowId, flowId.isBlank() ? "" : "(missing flow)"));
                }
                model.addRow(new Object[]{
                        action.enabled(),
                        action.type(),
                        parameter,
                        action.id()});
            }
        }

        List<StepAction> actions() {
            stopEditing(table);
            List<StepAction> actions = new ArrayList<>();
            for (int row = 0; row < model.getRowCount(); row++) {
                StepActionType type = enumValue(row, 1, StepActionType.class, StepActionType.BREAK_FLOW);
                String id = text(row, 3, UUID.randomUUID().toString());
                StepAction original = originalActions.get(id);
                Map<String, String> parameters = new LinkedHashMap<>();
                if (original != null && original.type() == type) parameters.putAll(original.parameters());
                parameters.putAll(parametersFor(type, model.getValueAt(row, 2)));
                actions.add(new StepAction(
                        id,
                        original != null && original.type() == type ? original.name() : actionName(type),
                        bool(row, 0),
                        type,
                        parameters));
            }
            return actions;
        }

        private boolean parametersEditable(int row) {
            StepActionType type = enumValue(row, 1, StepActionType.class, StepActionType.BREAK_FLOW);
            return type != StepActionType.BREAK_FLOW;
        }

        private void moveSelected(int direction) {
            stopEditing(table);
            int row = table.getSelectedRow();
            int target = row + direction;
            if (row < 0 || target < 0 || target >= model.getRowCount()) {
                return;
            }
            model.moveRow(row, row, target);
            table.setRowSelectionInterval(target, target);
        }

        private String text(int row, int column, String fallback) {
            Object value = model.getValueAt(row, column);
            return value == null ? fallback : value.toString().strip();
        }

        private boolean bool(int row, int column) {
            Object value = model.getValueAt(row, column);
            return value instanceof Boolean bool ? bool : Boolean.parseBoolean(Objects.toString(value, "false"));
        }

        private <T extends Enum<T>> T enumValue(int row, int column, Class<T> type, T fallback) {
            Object value = model.getValueAt(row, column);
            if (type.isInstance(value)) {
                return type.cast(value);
            }
            try {
                return Enum.valueOf(type, Objects.toString(value, fallback.name()));
            } catch (IllegalArgumentException exception) {
                return fallback;
            }
        }
    }

    private static final class ActionJTable extends JTable {
        private final List<FlowOption> flowOptions;

        private ActionJTable(DefaultTableModel model, List<FlowOption> flowOptions) {
            super(model);
            this.flowOptions = flowOptions;
        }

        @Override
        public TableCellEditor getCellEditor(int row, int column) {
            if (column == 2 && actionTypeAt(row) == StepActionType.TRIGGER_FLOW) {
                JComboBox<FlowOption> combo = new JComboBox<>(flowOptions.toArray(FlowOption[]::new));
                Object current = getValueAt(row, column);
                combo.setSelectedItem(current instanceof FlowOption option && flowOptions.contains(option)
                        ? option : flowOptionFor(Objects.toString(current, ""), flowOptions));
                return new DefaultCellEditor(combo);
            }
            return super.getCellEditor(row, column);
        }

        private StepActionType actionTypeAt(int row) {
            Object value = getValueAt(row, 1);
            if (value instanceof StepActionType type) {
                return type;
            }
            try {
                return StepActionType.valueOf(Objects.toString(value, StepActionType.BREAK_FLOW.name()));
            } catch (IllegalArgumentException exception) {
                return StepActionType.BREAK_FLOW;
            }
        }
    }

    private static void removeSelected(JTable table, DefaultTableModel model) {
        stopEditing(table);
        int row = table.getSelectedRow();
        if (row >= 0 && row < model.getRowCount()) {
            model.removeRow(row);
        }
    }

    private static void clearRows(JTable table, DefaultTableModel model) {
        stopEditing(table);
        model.setRowCount(0);
    }

    private static void stopEditing(JTable table) {
        TableCellEditor editor = table.getCellEditor();
        if (editor != null) {
            editor.stopCellEditing();
        }
    }

    private static void hideIdColumn(JTable table, int column) {
        table.getColumnModel().getColumn(column).setMinWidth(0);
        table.getColumnModel().getColumn(column).setMaxWidth(0);
        table.getColumnModel().getColumn(column).setPreferredWidth(0);
    }

    private static String conditionName(
            StepConditionSource source,
            String selector,
            StepConditionOperator operator) {
        String suffix = selector == null || selector.isBlank() ? "" : " " + selector.strip();
        return source + suffix + " " + operator;
    }

    private static String actionName(StepActionType type) {
        return switch (type) {
            case BREAK_FLOW -> "Break flow";
            case SLEEP -> "Sleep";
            case RETRY_CURRENT_STEP -> "Retry current step";
            case RETRY_FLOW_FROM_START -> "Retry flow from start";
            case TRIGGER_FLOW -> "Trigger flow";
        };
    }

    private static Object parameterValue(StepAction action) {
        return switch (action.type()) {
            case SLEEP -> action.parameters().getOrDefault("seconds", "1");
            case TRIGGER_FLOW -> action.parameters().getOrDefault("flowId", "");
            case RETRY_CURRENT_STEP, RETRY_FLOW_FROM_START -> action.parameters().getOrDefault("maxAttempts", Integer.toString(FlowEngine.DEFAULT_RETRY_LIMIT));
            case BREAK_FLOW -> "";
        };
    }

    private static Map<String, String> parametersFor(StepActionType type, Object value) {
        String text = value instanceof FlowOption option
                ? option.id()
                : Objects.toString(value, "").strip();
        return switch (type) {
            case SLEEP -> Map.of("seconds", boundedInteger(text, FlowEngine.MAX_SLEEP_SECONDS, "Sleep seconds"));
            case RETRY_CURRENT_STEP, RETRY_FLOW_FROM_START -> Map.of("maxAttempts",
                    boundedInteger(text, FlowEngine.MAX_RETRY_LIMIT, "Additional retry attempts"));
            case TRIGGER_FLOW -> Map.of("flowId", text);
            case BREAK_FLOW -> Map.of();
        };
    }

    private static String boundedInteger(String text, long maximum, String label) {
        try {
            long value = Long.parseLong(text);
            if (value >= 0 && value <= maximum) return Long.toString(value);
        } catch (NumberFormatException ignored) { }
        throw new IllegalArgumentException(label + " must be a whole number between 0 and " + maximum);
    }

    static void validateConditions(ConditionMatchPolicy policy, List<StepCondition> conditions) {
        var statusEquals = new java.util.LinkedHashSet<String>();
        for (StepCondition condition : conditions) {
            if (!condition.enabled() || condition.source() != StepConditionSource.RESPONSE_STATUS
                    || condition.expectedValueSource() != ConditionValueSource.STATIC) continue;
            String expected = condition.expectedValue().strip();
            if (condition.operator() == StepConditionOperator.EQUALS) {
                if (expected.contains(",") || expected.contains("|")) {
                    throw new IllegalArgumentException("Response status EQUALS accepts one code. For 403 or 429, use IN with 403,429, or separate EQUALS conditions with Match = ANY.");
                }
                if (!condition.negate() && expected.matches("[0-9]{3}")) statusEquals.add(expected);
            }
            if (condition.operator() == StepConditionOperator.IN && !expected.matches("[0-9]{3}(\\s*,\\s*[0-9]{3})*")) {
                throw new IllegalArgumentException("Response status IN uses comma-separated codes, for example 403,429.");
            }
        }
        if (policy == ConditionMatchPolicy.ALL && statusEquals.size() > 1) {
            throw new IllegalArgumentException("ALL cannot match different response status codes at once (" + String.join(", ", statusEquals)
                    + "). Choose ANY, or use one IN condition with comma-separated codes.");
        }
    }

    private static List<FlowOption> flowOptions(List<FlowDefinition> flows) {
        List<FlowOption> options = new ArrayList<>();
        FlowLabels.flowLabels(flows).forEach((id, label) -> options.add(new FlowOption(id, label)));
        return List.copyOf(options);
    }

    private static FlowOption flowOptionFor(String value, List<FlowOption> options) {
        for (FlowOption option : options) {
            if (option.id().equals(value) || option.toString().equals(value)) {
                return option;
            }
        }
        return options.isEmpty() ? new FlowOption(value, value) : options.getFirst();
    }

    private record FlowOption(String id, String name) {
        @Override
        public String toString() {
            return name;
        }
    }

    /** Rail badge: enabled condition/action rules of {@code step} (0 without a step). */
    public static int count(FlowStep step) {
        return step == null ? 0 : (int) step.conditionActionRules().stream().filter(StepConditionActionRule::enabled).count();
    }
}
