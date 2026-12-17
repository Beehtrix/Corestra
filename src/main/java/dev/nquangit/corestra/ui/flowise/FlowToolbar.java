package dev.nquangit.corestra.ui.flowise;

import dev.nquangit.corestra.access.auth.AuthProfile;
import dev.nquangit.corestra.access.data.DataProfile;
import dev.nquangit.corestra.actions.RunFlowAction;
import dev.nquangit.corestra.flow.AggregationPlan;
import dev.nquangit.corestra.flow.FlowDefinition;
import dev.nquangit.corestra.flow.FlowStep;
import dev.nquangit.corestra.flow.execution.ExecutionContext;
import dev.nquangit.corestra.flow.execution.ExecutionResult;
import dev.nquangit.corestra.flow.execution.FlowEngine;
import dev.nquangit.corestra.flow.execution.OrganizerLog;
import dev.nquangit.corestra.ui.access.AccessUiController;
import dev.nquangit.corestra.ui.component.FormDialogs;
import dev.nquangit.corestra.ui.component.MessageDialogs;
import dev.nquangit.corestra.ui.component.StyledButton;
import dev.nquangit.corestra.ui.component.Toast;
import dev.nquangit.corestra.ui.component.UiPalette;
import dev.nquangit.corestra.ui.component.WrappedText;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.ButtonGroup;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JMenu;
import javax.swing.JMenuItem;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.JRadioButtonMenuItem;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.SwingWorker;
import java.awt.BorderLayout;
import java.awt.Graphics;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.Callable;
import java.util.concurrent.CancellationException;

/**
 * Flow-level toolbar above the Flowise workspace: sidebar collapse, ▶ Run flow (the one primary action), Run step,
 * Run from here, Stop, the Run Context selector, then Send via and the Editor / Flow Log switch on the right.
 * Runs go through {@link RunFlowAction} off the EDT; the result lands in the controller (Execution tab).
 */
final class FlowToolbar extends JPanel {
    private final FlowWorkspaceController controller;
    private final AccessUiController accessController;
    final JButton runFlow = StyledButton.primary("▶ Run flow");
    final JButton runStep = StyledButton.success("▶ Run step");
    final JButton runFromHere = StyledButton.neutral("Run from here");
    final JButton stop = StyledButton.danger("■ Stop");
    final JButton context = StyledButton.neutral("Context: none ▾");
    private final JLabel status = new JLabel();
    private SwingWorker<ExecutionResult, Void> running;
    private String authProfileId = "";
    private String dataProfileId = "";
    private String customVariablesText = "";

    FlowToolbar(FlowWorkspaceController controller, AccessUiController accessController, JComponent collapse,
                JComponent sendVia, JComponent viewSwitch) {
        super(new BorderLayout(8, 0));
        this.controller = Objects.requireNonNull(controller, "controller");
        this.accessController = accessController;
        setName("flowToolbar");
        setBorder(BorderFactory.createEmptyBorder(3, 4, 4, 6));

        runFlow.setToolTipText("Execute the active flow from the first to the last enabled step");
        runStep.setToolTipText("Execute only the selected step (for debugging)");
        runFromHere.setToolTipText("Execute from the selected step to the end, reusing values extracted by the last run");
        stop.setToolTipText("Stop the running flow (the request in flight is cancelled)");
        context.setToolTipText("Auth/Data Profile and custom variables for runs started here");
        context.setVisible(accessController != null);
        status.setForeground(UiPalette.muted());
        runFlow.addActionListener(e -> runFlow());
        runStep.addActionListener(e -> runStep());
        runFromHere.addActionListener(e -> runFromHere());
        stop.addActionListener(e -> stopRun());
        context.addActionListener(e -> contextMenu().show(context, 0, context.getHeight()));

        JPanel left = row();
        if (collapse != null) { left.add(collapse); left.add(Box.createHorizontalStrut(6)); }
        for (JComponent c : new JComponent[]{runFlow, runStep, runFromHere, stop, context}) {
            left.add(c); left.add(Box.createHorizontalStrut(4));
        }
        left.add(Box.createHorizontalStrut(4));
        left.add(status);
        JPanel right = row();
        if (sendVia != null) { right.add(sendVia); right.add(Box.createHorizontalStrut(10)); }
        if (viewSwitch != null) right.add(viewSwitch);
        add(left, BorderLayout.CENTER);
        add(right, BorderLayout.EAST);

        controller.addFlowChangeListener(this::updateButtons);
        updateButtons();
    }

    private static JPanel row() {
        JPanel row = new JPanel();
        row.setLayout(new BoxLayout(row, BoxLayout.X_AXIS));
        row.setOpaque(false);
        return row;
    }

    @Override protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        g.setColor(UiPalette.hairline());
        g.fillRect(0, getHeight() - 1, getWidth(), 1);
    }

    // -------------------------------------------------------------------------
    // Runs
    // -------------------------------------------------------------------------

    private void runFlow() {
        FlowEngine engine = controller.flowEngine();
        FlowDefinition active = controller.activeFlow();
        if (engine == null || active == null) return;
        Map<String, String> variables = initialVariables(active, null);
        if (variables == null) return;
        RunFlowAction action = action(engine);
        execute(() -> action.run(active, variables), "Running flow…");
    }

    private void runStep() {
        FlowEngine engine = controller.flowEngine();
        FlowDefinition active = controller.activeFlow();
        FlowStep step = selectedStepOf(active);
        if (engine == null || step == null) return;
        Map<String, String> variables = initialVariables(active, step);
        if (variables == null) return;
        RunFlowAction action = action(engine);
        execute(() -> action.runSingleStep(active, step, variables), "Running step…");
    }

    private void runFromHere() {
        FlowEngine engine = controller.flowEngine();
        FlowDefinition active = controller.activeFlow();
        FlowStep step = selectedStepOf(active);
        if (engine == null || step == null) return;
        FlowDefinition tail = fromStep(active, step.id());
        Map<String, String> variables = initialVariables(tail, null);
        if (variables == null) return;
        Map<String, String> carried = carryOver(controller.lastExecutionResult(), active.id(), variables);
        RunFlowAction action = action(engine);
        execute(() -> action.run(tail, carried), "Running from " + ChooserLabel.of(step.name()) + "…");
    }

    private static RunFlowAction action(FlowEngine engine) {
        return new RunFlowAction(engine, Map.of(OrganizerLog.AREA, OrganizerLog.FLOWISE));
    }

    private FlowStep selectedStepOf(FlowDefinition flow) {
        FlowStep selected = controller.selectedStep();
        if (flow == null || selected == null) return null;
        return flow.steps().stream().filter(step -> step.id().equals(selected.id())).findFirst().orElse(null);
    }

    /** The flow from {@code stepId} to its end (same id, rules and trigger config; aggregation off). */
    static FlowDefinition fromStep(FlowDefinition flow, String stepId) {
        int index = 0;
        while (index < flow.steps().size() && !flow.steps().get(index).id().equals(stepId)) index++;
        List<FlowStep> tail = index >= flow.steps().size() ? List.of() : flow.steps().subList(index, flow.steps().size());
        return new FlowDefinition(flow.id(), flow.name(), flow.description(), flow.enabled(), List.copyOf(tail),
                flow.rules(), AggregationPlan.disabled(), flow.triggerConfig());
    }

    /** Run Context values overlaid by the values the last run of the same flow ended with (extracted values win). */
    static Map<String, String> carryOver(ExecutionResult last, String flowId, Map<String, String> context) {
        Map<String, String> merged = new LinkedHashMap<>(context);
        if (last != null && Objects.equals(last.flowId(), flowId)) {
            last.finalContext().map(ExecutionContext::variables).ifPresent(merged::putAll);
        }
        return merged;
    }

    private void execute(Callable<ExecutionResult> task, String runningStatus) {
        setRunning(true, runningStatus);
        running = new SwingWorker<>() {
            @Override protected ExecutionResult doInBackground() throws Exception { return task.call(); }

            @Override protected void done() {
                try {
                    ExecutionResult result = get();
                    controller.setLastExecutionResult(result);
                    status.setText(result.success() ? "Last run: OK" : "Last run: failed");
                    status.setToolTipText(result.success() ? result.flowName() : result.failureMessage());
                } catch (CancellationException stopped) {
                    status.setText("Stopped");
                    status.setToolTipText(null);
                } catch (Exception failure) {
                    Throwable cause = failure.getCause() == null ? failure : failure.getCause();
                    status.setText("Execution failed");
                    status.setToolTipText(cause.getMessage());
                    Toast.error(FlowToolbar.this, "Execution failed: " + cause.getMessage());
                } finally {
                    running = null;
                    setRunning(false, null);
                }
            }
        };
        running.execute();
    }

    private void stopRun() {
        if (running != null) running.cancel(true); // interrupts the transport; the step ends CANCELLED
    }

    private void setRunning(boolean busy, String runningStatus) {
        if (busy) {
            status.setText(runningStatus);
            status.setToolTipText(null);
        }
        updateButtons();
    }

    private void updateButtons() {
        boolean busy = running != null;
        boolean canRun = !busy && controller.flowEngine() != null && controller.activeFlow() != null;
        boolean hasStep = selectedStepOf(controller.activeFlow()) != null;
        runFlow.setEnabled(canRun);
        runStep.setEnabled(canRun && hasStep);
        runFromHere.setEnabled(canRun && hasStep);
        stop.setEnabled(busy);
    }

    // -------------------------------------------------------------------------
    // Run Context
    // -------------------------------------------------------------------------

    private Map<String, String> initialVariables(FlowDefinition flow, FlowStep onlyStep) {
        try {
            AuthProfile auth = authProfile();
            DataProfile data = dataProfile();
            validateOwnership(auth, data);
            Map<String, String> variables = FlowRunContext.variables(
                    auth, data, FlowRunContext.parseCustomVariables(customVariablesText));
            List<String> missing = ExecutionPanel.missingScopedVariables(flow, onlyStep, variables);
            if (!missing.isEmpty()) {
                MessageDialogs.showMessageDialog(this, "Run Context cannot resolve: " + String.join(", ", missing)
                                + "\nSelect the required profile or provide the key under Custom variables.",
                        "Incomplete Run Context", JOptionPane.ERROR_MESSAGE);
                return null;
            }
            return variables;
        } catch (IllegalArgumentException exception) {
            MessageDialogs.showMessageDialog(this, exception.getMessage(), "Invalid Run Context", JOptionPane.ERROR_MESSAGE);
            return null;
        }
    }

    private AuthProfile authProfile() {
        if (accessController == null || authProfileId.isBlank()) return null;
        return accessController.authProfile(authProfileId).filter(AuthProfile::enabled)
                .orElseThrow(() -> new IllegalArgumentException("Selected Auth Profile is missing or disabled. Pick another in Context."));
    }

    private DataProfile dataProfile() {
        if (accessController == null || dataProfileId.isBlank()) return null;
        return accessController.dataProfile(dataProfileId).filter(DataProfile::enabled)
                .orElseThrow(() -> new IllegalArgumentException("Selected Data Profile is missing or disabled. Pick another in Context."));
    }

    private static void validateOwnership(AuthProfile auth, DataProfile data) {
        if (auth != null && data != null && !data.ownerAuthProfileId().isBlank()
                && !data.ownerAuthProfileId().equals(auth.id())) {
            throw new IllegalArgumentException("The selected Data Profile belongs to a different Auth Profile.");
        }
    }

    /** Auth radio items, a Data submenu, custom variables and Clear. */
    JPopupMenu contextMenu() {
        JPopupMenu menu = new JPopupMenu();
        if (accessController == null) return menu;
        JLabel authTitle = new JLabel("  Auth Profile");
        authTitle.setForeground(UiPalette.muted());
        menu.add(authTitle);
        ButtonGroup auths = new ButtonGroup();
        menu.add(radio(auths, "No Auth Profile", authProfileId.isBlank(), () -> pickAuth("")));
        for (AuthProfile profile : accessController.authProfiles()) {
            if (!profile.enabled()) continue;
            String role = profile.role().isBlank() ? "" : " (" + profile.role() + ")";
            menu.add(radio(auths, ChooserLabel.of(profile.name() + role), profile.id().equals(authProfileId), () -> pickAuth(profile.id())));
        }
        menu.addSeparator();
        JMenu data = new JMenu("Data Profile" + (dataProfileId.isBlank() ? "" : ": " + dataName()));
        ButtonGroup datas = new ButtonGroup();
        data.add(radio(datas, "No Data Profile", dataProfileId.isBlank(), () -> pickData("")));
        for (DataProfile profile : accessController.dataProfiles()) {
            if (!profile.enabled()) continue;
            boolean foreign = !authProfileId.isBlank() && !profile.ownerAuthProfileId().isBlank()
                    && !profile.ownerAuthProfileId().equals(authProfileId);
            JMenuItem item = radio(datas, ChooserLabel.of(profile.name()), profile.id().equals(dataProfileId), () -> pickData(profile.id()));
            item.setEnabled(!foreign);
            if (foreign) item.setToolTipText("Belongs to another Auth Profile");
            data.add(item);
        }
        menu.add(data);
        int custom = customCount();
        JMenuItem variables = new JMenuItem("Custom variables" + (custom == 0 ? "" : " (" + custom + ")") + "…");
        variables.addActionListener(e -> editCustomVariables());
        menu.add(variables);
        menu.addSeparator();
        JMenuItem clear = new JMenuItem("Clear context");
        clear.addActionListener(e -> { authProfileId = ""; dataProfileId = ""; customVariablesText = ""; updateContextLabel(); });
        menu.add(clear);
        return menu;
    }

    private static JRadioButtonMenuItem radio(ButtonGroup group, String label, boolean selected, Runnable pick) {
        JRadioButtonMenuItem item = new JRadioButtonMenuItem(label, selected);
        item.addActionListener(e -> pick.run());
        group.add(item);
        return item;
    }

    private void pickAuth(String id) {
        authProfileId = id;
        // A Data Profile owned by another actor cannot stay selected.
        accessController.dataProfile(dataProfileId).ifPresent(data -> {
            if (!id.isBlank() && !data.ownerAuthProfileId().isBlank() && !data.ownerAuthProfileId().equals(id)) dataProfileId = "";
        });
        updateContextLabel();
    }

    private void pickData(String id) {
        dataProfileId = id;
        updateContextLabel();
    }

    private void editCustomVariables() {
        JTextArea area = new JTextArea(customVariablesText, 8, 40);
        area.setToolTipText("One key=value per line. Custom values override the selected profiles.");
        JPanel form = new JPanel(new BorderLayout(0, 6));
        form.add(new WrappedText("One key=value per line; custom values override the selected profiles.", 420), BorderLayout.NORTH);
        form.add(new JScrollPane(area), BorderLayout.CENTER);
        while (FormDialogs.showForm(this, form, "Run Context · custom variables", "flowise.runContext")) {
            try {
                FlowRunContext.parseCustomVariables(area.getText());
                customVariablesText = area.getText();
                updateContextLabel();
                return;
            } catch (IllegalArgumentException invalid) {
                MessageDialogs.showMessageDialog(this, invalid.getMessage(), "Invalid custom variables", JOptionPane.ERROR_MESSAGE);
            }
        }
    }

    private int customCount() {
        try {
            return FlowRunContext.parseCustomVariables(customVariablesText).size();
        } catch (IllegalArgumentException invalid) {
            return 0;
        }
    }

    private String dataName() {
        return accessController.dataProfile(dataProfileId).map(DataProfile::name).map(ChooserLabel::of).orElse("missing");
    }

    private void updateContextLabel() {
        List<String> parts = new ArrayList<>();
        if (!authProfileId.isBlank()) parts.add(accessController.authProfile(authProfileId).map(AuthProfile::name).orElse("missing"));
        if (!dataProfileId.isBlank()) parts.add(dataName());
        int custom = customCount();
        if (custom > 0) parts.add(custom + " custom");
        String text = parts.isEmpty() ? "none" : String.join(" · ", parts);
        context.setText("Context: " + ChooserLabel.of(text) + " ▾");
        context.setToolTipText("Run Context: " + text);
    }

    /** Menu/button text clipped like other name-based labels. */
    private static final class ChooserLabel {
        static String of(String text) {
            return dev.nquangit.corestra.ui.component.ChooserPopup.clip(text, 32);
        }
    }
}
