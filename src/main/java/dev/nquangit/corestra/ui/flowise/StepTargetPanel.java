package dev.nquangit.corestra.ui.flowise;

import dev.nquangit.corestra.flow.FlowDefinition;
import dev.nquangit.corestra.flow.FlowStep;
import dev.nquangit.corestra.flow.TargetRule;
import dev.nquangit.corestra.ui.component.MenuGroup;
import dev.nquangit.corestra.ui.component.MessageDialogs;
import dev.nquangit.corestra.ui.component.StatusPill;
import dev.nquangit.corestra.ui.component.StyledButton;
import dev.nquangit.corestra.ui.component.UiPalette;
import dev.nquangit.corestra.ui.component.WrappedText;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JMenuItem;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Target of the selected Flowise step, compact: a pill (Captured / Flow rule / Own rule), one line saying where the
 * request goes, the preview, and one Override… / Edit override… button; "Use flow target" and enabling or disabling the
 * override are in ⋯.
 */
public final class StepTargetPanel extends JPanel {
    private final FlowWorkspaceController controller;
    final StatusPill source = new StatusPill("Captured", UiPalette.Tone.MUTED);
    final WrappedText status = new WrappedText("No step selected.", 420);
    private final WrappedText preview = new WrappedText("", 420);
    final StyledButton edit = StyledButton.neutral("Override…");
    private final StyledButton more = StyledButton.icon("⋯", "More target actions");

    /** Creates target controls bound to the selected step in {@code controller}. */
    public StepTargetPanel(FlowWorkspaceController controller) {
        super(new BorderLayout());
        this.controller = Objects.requireNonNull(controller, "controller");
        setBorder(BorderFactory.createEmptyBorder(6, 8, 8, 8));

        JPanel content = new JPanel();
        content.setLayout(new BoxLayout(content, BoxLayout.Y_AXIS));
        JPanel head = new JPanel(new BorderLayout(6, 0));
        head.setAlignmentX(LEFT_ALIGNMENT);
        JPanel pill = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 2));
        pill.add(source);
        head.add(pill, BorderLayout.WEST);
        JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 4, 0));
        actions.add(edit);
        actions.add(more);
        head.add(actions, BorderLayout.EAST);
        content.add(head);
        content.add(Box.createVerticalStrut(4));
        status.setAlignmentX(LEFT_ALIGNMENT);
        content.add(status);
        content.add(Box.createVerticalStrut(8));
        dev.nquangit.corestra.ui.component.ThemeChanges.foreground(preview, () -> UiPalette.muted());
        JPanel previewSection = new JPanel(new BorderLayout());
        previewSection.setAlignmentX(LEFT_ALIGNMENT);
        previewSection.add(preview, BorderLayout.CENTER);
        content.add(previewSection);
        add(content, BorderLayout.NORTH);

        edit.addActionListener(event -> editRule());
        more.addActionListener(event -> moreMenu().show(more, 0, more.getHeight()));
        controller.addFlowChangeListener(this::refresh);
        refresh();
    }

    javax.swing.JPopupMenu moreMenu() {
        FlowStep step = currentStep();
        TargetRule own = step == null ? null : step.targetRule();
        List<MenuGroup.Entry> entries = new ArrayList<>();
        JMenuItem toggle = new JMenuItem(own != null && own.enabled() ? "Disable override" : "Enable override");
        toggle.setEnabled(own != null);
        toggle.addActionListener(event -> setOwnEnabled(own == null || !own.enabled()));
        entries.add(new MenuGroup.Entry(MenuGroup.EDIT, toggle));
        JMenuItem useFlow = new JMenuItem("Use flow target (remove override)…");
        useFlow.setEnabled(own != null);
        useFlow.addActionListener(event -> clearOwnRule());
        entries.add(new MenuGroup.Entry(MenuGroup.DELETE, useFlow));
        return MenuGroup.popup(entries);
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

    private void setOwnEnabled(boolean enabled) {
        FlowStep step = currentStep();
        if (step != null && step.targetRule() != null) controller.setSelectedStepTargetRule(step.targetRule().withEnabled(enabled));
    }

    private void refresh() {
        FlowDefinition flow = controller.activeFlow();
        FlowStep step = currentStep();
        boolean selected = flow != null && step != null;
        TargetRule own = selected ? step.targetRule() : null;
        TargetRule inherited = selected ? flow.rules().targetRuleFor(step.id(), step.requestTemplate()) : null;
        edit.setEnabled(selected);
        edit.setText(own == null ? "Override…" : "Edit override…");
        more.setEnabled(own != null);
        TargetRule effective = own != null && own.enabled() ? own : inherited;
        source.setText(effective == null ? "Captured" : effective == own ? "Own rule" : "Flow rule");
        source.setTone(effective == null ? UiPalette.Tone.MUTED : effective == own ? UiPalette.Tone.WARN : UiPalette.Tone.INFO);
        source.setVisible(selected);
        status.setText(status(own, inherited, selected));
        List<String> lines = selected ? TargetRuleForm.previewLines(flow, step, effective) : List.of();
        preview.setText(String.join("\n", lines));
        preview.setCaretPosition(0);
        revalidate();
    }

    /** The selected step as stored in the active flow (the selection may still hold the instance before a save). */
    private FlowStep currentStep() {
        FlowDefinition flow = controller.activeFlow();
        FlowStep selected = controller.selectedStep();
        if (flow == null || selected == null) return null;
        return flow.steps().stream().filter(step -> step.id().equals(selected.id())).findFirst().orElse(null);
    }

    static String status(TargetRule own, TargetRule inherited, boolean selected) {
        if (!selected) return "No step selected.";
        if (own != null && own.enabled()) return "Override '" + own.name() + "' (replaces the flow's rules).";
        if (own != null && inherited != null)
            return "Override '" + own.name() + "' is off; uses flow rule '" + inherited.name() + "'.";
        if (own != null) return "Override '" + own.name() + "' is off; sends to the captured origin.";
        if (inherited != null) return "Uses flow rule '" + inherited.name() + "'.";
        return "Sends to the captured origin.";
    }

    /** Rail badge: 1 when an enabled target rule applies to {@code step} (its own, else the flow's matching one), else 0. */
    static int count(FlowDefinition flow, FlowStep step) {
        if (flow == null || step == null) return 0;
        TargetRule own = step.targetRule();
        return own != null && own.enabled() || flow.rules().targetRuleFor(step.id(), step.requestTemplate()) != null ? 1 : 0;
    }
}
