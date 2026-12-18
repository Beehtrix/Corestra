package dev.nquangit.corestra.ui.flowise;

import dev.nquangit.corestra.flow.AggregationPlan;
import dev.nquangit.corestra.flow.FlowDefinition;
import dev.nquangit.corestra.flow.FlowStep;
import dev.nquangit.corestra.flow.rule.ExtractRule;
import dev.nquangit.corestra.ui.component.ChipField;
import dev.nquangit.corestra.ui.component.EnumLabels;
import dev.nquangit.corestra.ui.component.Section;
import dev.nquangit.corestra.ui.component.StyledButton;
import dev.nquangit.corestra.ui.component.UiPalette;
import dev.nquangit.corestra.ui.component.WrappedText;

import javax.swing.BorderFactory;
import javax.swing.DefaultComboBoxModel;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import java.awt.BorderLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;

/**
 * Response aggregation, in two parts: {@link Part#STEP} (the Trigger tab: this step's participation plus a one-line
 * summary of the flow's aggregation with a link to ⚙ Flow settings) and {@link Part#FLOW} (the Flow settings section:
 * mode, final step, variables). Auto-saves on change.
 *
 * <p>Aggregation is active when a final step target is configured (finalStepId or useTriggeredStep); per-step
 * participation is {@link FlowStep#includeInAggregation()}.</p>
 */
public final class AggregationPanel extends JPanel {
    /** Which half of the aggregation settings a panel shows. */
    public enum Part { STEP, FLOW }

    private final FlowWorkspaceController controller;
    private final JCheckBox includeInAggBox = new JCheckBox("Include this step's response in the live response");
    private final WrappedText flowSummary = new WrappedText(" ", 380);
    private final JComboBox<AggregationPlan.Mode> modeCombo = EnumLabels.combo(AggregationPlan.Mode.values());
    private final JComboBox<StepItem> finalStepCombo = new JComboBox<>();
    final ChipField varsField = ChipField.free("Variable name, then Enter");
    private final JLabel varsLabel = new JLabel("Variables:");
    private boolean refreshing = false;

    public AggregationPanel(FlowWorkspaceController controller, Part part) {
        super(new BorderLayout());
        this.controller = Objects.requireNonNull(controller, "controller");
        includeInAggBox.setOpaque(false);
        includeInAggBox.setToolTipText("When this step runs via auto-trigger, append its response body to the aggregation result");
        varsField.splitOnWhitespace(true);
        varsField.suggestions(this::extractedVariables);

        JPanel form = new JPanel(new GridBagLayout());
        form.setOpaque(false);
        GridBagConstraints lc = new GridBagConstraints();
        lc.anchor = GridBagConstraints.WEST; lc.insets = new Insets(2, 0, 2, 8); lc.gridx = 0;
        GridBagConstraints fc = new GridBagConstraints();
        fc.fill = GridBagConstraints.HORIZONTAL; fc.weightx = 1; fc.insets = new Insets(2, 0, 2, 0); fc.gridx = 1;
        lc.gridy = fc.gridy = 0; form.add(new JLabel("Mode:"), lc); form.add(modeCombo, fc);
        lc.gridy = fc.gridy = 1; form.add(new JLabel("Final step:"), lc); form.add(finalStepCombo, fc);
        lc.gridy = fc.gridy = 2; form.add(varsLabel, lc); form.add(varsField, fc);

        if (part == Part.FLOW) {
            JComponent content = Section.stack(Section.of("Live response aggregation",
                    "When the flow runs via auto-trigger, the live response gets the responses of the steps that opt in "
                            + "(step Trigger tab).", form));
            content.setBorder(BorderFactory.createEmptyBorder(0, 8, 8, 8));
            JScrollPane scroll = new JScrollPane(content);
            scroll.setBorder(BorderFactory.createEmptyBorder());
            add(scroll, BorderLayout.CENTER);
        } else {
            dev.nquangit.corestra.ui.component.ThemeChanges.foreground(flowSummary, () -> UiPalette.muted());
            flowSummary.setName("aggregationSummary");
            StyledButton edit = StyledButton.ghost("Edit in ⚙ Flow settings");
            edit.setToolTipText("Mode, final step and variables of the flow's aggregation");
            edit.addActionListener(e -> controller.showFlowSettings(true));
            JPanel link = new JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.LEFT, 0, 0));
            link.setOpaque(false);
            link.add(edit);
            JPanel body = new JPanel(new BorderLayout(0, 2));
            body.setOpaque(false);
            body.add(includeInAggBox, BorderLayout.NORTH);
            body.add(flowSummary, BorderLayout.CENTER);
            body.add(link, BorderLayout.SOUTH);
            add(body, BorderLayout.CENTER);
        }

        includeInAggBox.addActionListener(e -> saveStep());
        modeCombo.addActionListener(e -> { updateVarsVisibility(); saveAgg(); });
        finalStepCombo.addActionListener(e -> saveAgg());
        varsField.addChangeListener(values -> saveAgg());
        controller.addFlowChangeListener(this::refresh);
        refresh();
    }

    private List<String> extractedVariables() {
        FlowDefinition active = controller.activeFlow();
        if (active == null) return List.of();
        LinkedHashSet<String> names = new LinkedHashSet<>();
        for (FlowStep step : active.steps()) for (ExtractRule rule : step.extractRules()) names.add(rule.targetVariableName());
        return List.copyOf(names);
    }

    private void refresh() {
        refreshing = true;
        try {
            FlowDefinition active = controller.activeFlow();
            FlowStep step = controller.selectedStep();
            boolean hasFlow = active != null;
            boolean hasStep = hasFlow && step != null && active.steps().stream().anyMatch(s -> s.id().equals(step.id()));
            includeInAggBox.setEnabled(hasStep);
            modeCombo.setEnabled(hasFlow);
            finalStepCombo.setEnabled(hasFlow);
            varsField.setEnabled(hasFlow);
            includeInAggBox.setSelected(hasStep && step.includeInAggregation());
            flowSummary.setText(hasFlow ? summary(active) : " ");
            if (!hasFlow) {
                modeCombo.setSelectedIndex(0);
                finalStepCombo.setModel(new DefaultComboBoxModel<>());
                varsField.setValues(List.of());
                return;
            }
            AggregationPlan plan = active.aggregation();
            modeCombo.setSelectedItem(plan.mode());
            DefaultComboBoxModel<StepItem> stepModel = new DefaultComboBoxModel<>();
            stepModel.addElement(new StepItem(null, "Triggered step (relative)", true));
            stepModel.addElement(new StepItem(null, "— none —", false));
            for (FlowStep s : active.steps()) stepModel.addElement(new StepItem(s.id(), FlowLabels.stepLabel(active, s.id()), false));
            finalStepCombo.setModel(stepModel);
            if (plan.useTriggeredStep()) {
                finalStepCombo.setSelectedIndex(0);
            } else {
                finalStepCombo.setSelectedIndex(1);
                for (int i = 2; i < stepModel.getSize(); i++) {
                    if (plan.finalStepId().equals(stepModel.getElementAt(i).id)) { finalStepCombo.setSelectedIndex(i); break; }
                }
            }
            if (!varsField.getValues().equals(plan.selectedExtractVariables())) varsField.setValues(plan.selectedExtractVariables());
        } finally {
            refreshing = false;
        }
        updateVarsVisibility();
    }

    /** One line about the flow's aggregation, for the step Trigger tab. */
    static String summary(FlowDefinition flow) {
        AggregationPlan plan = flow.aggregation();
        if (!plan.enabled()) return "Flow aggregation is off (no final step), so nothing is added.";
        String target = plan.useTriggeredStep() ? "the triggered step" : FlowLabels.stepLabel(flow, plan.finalStepId());
        long included = flow.steps().stream().filter(FlowStep::includeInAggregation).count();
        return "Flow: " + EnumLabels.label(plan.mode()) + " into " + target + "'s response · "
                + included + (included == 1 ? " step opts in" : " steps opt in")
                + (plan.mode() == AggregationPlan.Mode.APPEND_SELECTED_EXTRACTS && !plan.selectedExtractVariables().isEmpty()
                ? " · " + String.join(", ", plan.selectedExtractVariables()) : "");
    }

    private void updateVarsVisibility() {
        boolean show = modeCombo.getSelectedItem() == AggregationPlan.Mode.APPEND_SELECTED_EXTRACTS;
        varsLabel.setVisible(show);
        varsField.setVisible(show);
    }

    private void saveStep() {
        if (refreshing) return;
        FlowStep step = controller.selectedStep();
        FlowDefinition active = controller.activeFlow();
        if (step == null || active == null || active.steps().stream().noneMatch(s -> s.id().equals(step.id()))) return;
        FlowStep updated = step.withIncludeInAggregation(includeInAggBox.isSelected());
        List<FlowStep> steps = new ArrayList<>(active.steps());
        steps.replaceAll(s -> s.id().equals(updated.id()) ? updated : s);
        controller.updateFlow(new FlowDefinition(active.id(), active.name(), active.description(), active.enabled(),
                steps, active.rules(), active.aggregation(), active.triggerConfig()));
        controller.setSelectedStep(updated);
    }

    private void saveAgg() {
        if (refreshing) return;
        FlowDefinition active = controller.activeFlow();
        if (active == null) return;
        AggregationPlan.Mode mode = (AggregationPlan.Mode) modeCombo.getSelectedItem();
        StepItem sel = (StepItem) finalStepCombo.getSelectedItem();
        boolean useTriggeredStep = sel != null && sel.useTriggeredStep;
        String finalStepId = (sel != null && !sel.useTriggeredStep && sel.id != null) ? sel.id : "";
        boolean aggEnabled = useTriggeredStep || !finalStepId.isEmpty(); // enabled whenever a target is configured
        List<String> vars = varsField.getValues().stream().map(String::strip).filter(v -> !v.isEmpty()).toList();
        AggregationPlan next = new AggregationPlan(aggEnabled, mode, finalStepId, vars, useTriggeredStep);
        if (next.equals(active.aggregation())) return;
        controller.updateFlow(new FlowDefinition(active.id(), active.name(), active.description(), active.enabled(),
                active.steps(), active.rules(), next, active.triggerConfig()));
    }

    private static final class StepItem {
        final String id;
        final String name;
        final boolean useTriggeredStep;

        StepItem(String id, String name, boolean useTriggeredStep) {
            this.id = id; this.name = name; this.useTriggeredStep = useTriggeredStep;
        }

        @Override public String toString() { return name; }
    }
}
