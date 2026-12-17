package dev.nquangit.corestra.ui.flowise;

import dev.nquangit.corestra.flow.FlowDefinition;
import dev.nquangit.corestra.flow.FlowStep;
import dev.nquangit.corestra.flow.TargetRule;
import dev.nquangit.corestra.ui.component.MessageDialogs;
import dev.nquangit.corestra.ui.component.StyledButton;
import dev.nquangit.corestra.ui.component.WrappedText;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JCheckBox;
import javax.swing.JComponent;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.util.List;
import java.util.Objects;

/** Target override controls for the selected Flowise step. */
public final class StepTargetPanel extends JPanel {
    private final FlowWorkspaceController controller;
    private final WrappedText status = new WrappedText("No step selected.", 620);
    private final WrappedText preview = new WrappedText("", 620);
    private final StyledButton edit = StyledButton.neutral("Set step rule…");
    private final StyledButton useFlow = StyledButton.neutral("Use flow target");
    private final JCheckBox enabled = new JCheckBox("Enabled");
    private boolean refreshing;

    /** Creates target controls bound to the selected step in {@code controller}. */
    public StepTargetPanel(FlowWorkspaceController controller) {
        super(new BorderLayout());
        this.controller = Objects.requireNonNull(controller, "controller");
        setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));

        JPanel content = new JPanel();
        content.setLayout(new BoxLayout(content, BoxLayout.Y_AXIS));
        status.setAlignmentX(LEFT_ALIGNMENT);
        content.add(status);
        content.add(Box.createVerticalStrut(8));

        JPanel actions = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        actions.setAlignmentX(LEFT_ALIGNMENT);
        actions.add(edit);
        actions.add(useFlow);
        actions.add(enabled);
        content.add(actions);
        content.add(Box.createVerticalStrut(8));
        JComponent previewSection = dev.nquangit.corestra.ui.component.Section.of("Preview", null, preview);
        previewSection.setAlignmentX(LEFT_ALIGNMENT);
        content.add(previewSection);
        add(content, BorderLayout.NORTH);

        edit.addActionListener(event -> editRule());
        useFlow.addActionListener(event -> clearOwnRule());
        enabled.addActionListener(event -> setOwnEnabled());
        controller.addFlowChangeListener(this::refresh);
        refresh();
    }

    private void editRule() {
        FlowDefinition flow = controller.activeFlow();
        FlowStep step = currentStep();
        if (flow == null || step == null) return;
        TargetRule saved = TargetRuleForm.show(this, flow, step, step.targetRule());
        if (saved != null) controller.setSelectedStepTargetRule(saved);
    }

    private void clearOwnRule() {
        FlowStep step = currentStep();
        if (step == null || step.targetRule() == null) return;
        if (step.targetRule().enabled() && MessageDialogs.showConfirmDialog(this,
                "Remove the enabled step target rule and use the flow target instead?", "Use flow target",
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.WARNING_MESSAGE) != JOptionPane.OK_OPTION) return;
        controller.setSelectedStepTargetRule(null);
    }

    private void setOwnEnabled() {
        if (refreshing) return;
        FlowStep step = currentStep();
        if (step != null && step.targetRule() != null)
            controller.setSelectedStepTargetRule(step.targetRule().withEnabled(enabled.isSelected()));
    }

    private void refresh() {
        FlowDefinition flow = controller.activeFlow();
        FlowStep step = currentStep();
        refreshing = true;
        try {
            boolean selected = flow != null && step != null;
            TargetRule own = selected ? step.targetRule() : null;
            TargetRule inherited = selected ? flow.rules().targetRuleFor(step.id(), step.requestTemplate()) : null;
            edit.setEnabled(selected);
            edit.setText(own == null ? "Set step rule…" : "Edit step rule…");
            useFlow.setEnabled(own != null);
            enabled.setEnabled(own != null);
            enabled.setSelected(own != null && own.enabled());
            status.setText(status(own, inherited, selected));
            TargetRule effective = own != null && own.enabled() ? own : inherited;
            List<String> lines = selected ? TargetRuleForm.previewLines(flow, step, effective) : List.of();
            preview.setText(String.join("\n", lines));
            preview.setCaretPosition(0);
        } finally {
            refreshing = false;
        }
    }

    /** The selected step as stored in the active flow (the selection may still hold the instance before a save). */
    private FlowStep currentStep() {
        FlowDefinition flow = controller.activeFlow();
        FlowStep selected = controller.selectedStep();
        if (flow == null || selected == null) return null;
        return flow.steps().stream().filter(step -> step.id().equals(selected.id())).findFirst().orElse(null);
    }

    private static String status(TargetRule own, TargetRule inherited, boolean selected) {
        if (!selected) return "No step selected.";
        if (own != null && own.enabled()) return "Own rule '" + own.name() + "' (overrides the flow's rules).";
        if (own != null && inherited != null)
            return "Own rule '" + own.name() + "' is disabled; uses flow rule '" + inherited.name() + "'.";
        if (own != null) return "Own rule '" + own.name() + "' is disabled; sends to the captured origin.";
        if (inherited != null) return "Uses flow rule '" + inherited.name() + "'.";
        return "Sends to the captured origin (no target rule).";
    }
}
