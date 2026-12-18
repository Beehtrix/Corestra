package dev.nquangit.corestra.ui.flowise;

import burp.api.montoya.MontoyaApi;
import dev.nquangit.corestra.flow.FlowDefinition;
import dev.nquangit.corestra.flow.FlowStep;
import dev.nquangit.corestra.flow.execution.FlowExecutionLog;
import dev.nquangit.corestra.ui.access.AccessUiController;
import dev.nquangit.corestra.ui.component.CollapsibleTabs;
import dev.nquangit.corestra.ui.component.StableSidebarSplitPane;

import javax.swing.BorderFactory;
import javax.swing.JPanel;
import javax.swing.JTabbedPane;
import javax.swing.JTextArea;
import javax.swing.JScrollPane;
import java.awt.BorderLayout;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * The content panel for a single flow tab inside the Flowise editor.
 *
 * <p>Layout:
 * <ul>
 *   <li><b>Left:</b> {@link StepListPanel} — ordered, drag-and-drop step list with enable/disable, rename and Send via; at most a third of the width.</li>
 *   <li><b>Top:</b> {@link FlowToolbar}: run buttons, Run Context, Send via and the Editor / Flow Log switch.</li>
 *   <li><b>Right:</b> vertically split detail area:
 *     <ul>
 *       <li><b>Top:</b> {@link RequestResponsePanel} — Burp-native request/response editors.</li>
 *       <li><b>Bottom:</b> Compact tab strip with Rules, Execution, Aggregation, and Notes tabs.</li>
 *     </ul>
 *   </li>
 * </ul>
 */
public final class FlowWorkspacePanel extends JPanel {

    private static final int MAX_DEFAULT_DETAIL_HEIGHT = 210;
    private static final int MIN_DEFAULT_DETAIL_HEIGHT = 130;
    static final int SIDEBAR_WIDTH = 380;
    // The step editor always keeps at least two thirds of the width, even on a 1280px Burp window.
    static final double MAX_SIDEBAR_RATIO = 1 / 3.0;
    private final JTabbedPane detailTabs;
    private final CollapsibleTabs rightSplit;
    private final StableSidebarSplitPane mainSplit;
    private final FlowEditorLogPanel editorLog;

    /**
     * Creates a workspace panel for one flow, wired to the supplied controller.
     *
     * @param controller the workspace controller that owns flow and step selection state
     * @param api        the Montoya API used to create Burp-native editors
     * @throws NullPointerException if either argument is {@code null}
     */
    public FlowWorkspacePanel(FlowWorkspaceController controller, MontoyaApi api) {
        this(controller, api, null, new FlowExecutionLog());
    }

    /**
     * Creates a workspace panel for one flow, wired to the supplied controllers.
     *
     * @param controller the workspace controller that owns flow and step selection state
     * @param api the Montoya API used to create Burp-native editors
     * @param accessController optional Access Testing controller for workflow actions
     * @throws NullPointerException if controller or api is {@code null}
     */
    public FlowWorkspacePanel(
            FlowWorkspaceController controller,
            MontoyaApi api,
            AccessUiController accessController) {
        this(controller, api, accessController, new FlowExecutionLog());
    }

    /** Creates a workspace panel with a shared execution timeline. */
    public FlowWorkspacePanel(
            FlowWorkspaceController controller,
            MontoyaApi api,
            AccessUiController accessController,
            FlowExecutionLog executionLog) {
        super(new BorderLayout());
        Objects.requireNonNull(controller, "controller");
        Objects.requireNonNull(api, "api");

        StepListPanel stepList = new StepListPanel(controller, accessController, StepListPanel.Presentation.FLOWISE);
        RequestResponsePanel reqResp = new RequestResponsePanel(controller, api, executionLog);
        detailTabs = buildDetailTabs(controller, api, reqResp, accessController,
                Objects.requireNonNull(executionLog, "executionLog"));

        rightSplit = new CollapsibleTabs(reqResp, detailTabs);
        rightSplit.setName("flowRequestDetailSplit");
        rightSplit.setResizeWeight(1.0);
        rightSplit.setDividerSize(7);
        rightSplit.setBorder(BorderFactory.createEmptyBorder());
        rightSplit.addComponentListener(new ComponentAdapter() {
            private boolean positioned;

            @Override
            public void componentResized(ComponentEvent event) {
                if (!positioned && rightSplit.getHeight() > 0) {
                    if (rightSplit.mode() == CollapsibleTabs.Mode.NORMAL) {
                        rightSplit.setDividerLocation(defaultDetailDividerLocation(rightSplit.getHeight()));
                    }
                    positioned = true;
                }
            }
        });

        // The flow toolbar hosts Send via and the Editor / Flow Log switch, so the editor area keeps its full height.
        editorLog = new FlowEditorLogPanel(rightSplit, new FlowLogPanel(controller, executionLog, api), null, false);
        FlowSettingsPanel settings = new FlowSettingsPanel(controller, accessController);
        settings.showFlowSwitches();
        mainSplit = new StableSidebarSplitPane(stepList, FlowSettingsPanel.withStepDetail(controller, editorLog, settings), SIDEBAR_WIDTH);
        mainSplit.setMaxSidebarRatio(MAX_SIDEBAR_RATIO);
        mainSplit.setName("flowRequestListSplit");
        rightSplit.bindToggleKey(this);
        reqResp.highlight().bindToggleKey(this);

        AddStepActions addStep = new AddStepActions(controller, api);
        stepList.setAddAction("Paste raw request…", () -> addStep.pasteRaw(this));
        stepList.addAddAction("From Proxy history…", () -> addStep.fromProxyHistory(this));

        add(mainSplit, BorderLayout.CENTER); // first child: tests and callers read the split at index 0
        add(new FlowToolbar(controller, accessController, mainSplit.collapseButton(),
                new RequestSendModeControl(controller), editorLog.viewSwitch()), BorderLayout.NORTH);
    }

    // Preserve per-flow view preferences without retaining another native editor workspace.
    record ViewState(int detailTab, int detailDivider, boolean logVisible, CollapsibleTabs.Mode detailMode) {
        ViewState {
            if (detailMode == null) detailMode = CollapsibleTabs.Mode.NORMAL;
        }

        ViewState(int detailTab, int detailDivider, boolean logVisible) {
            this(detailTab, detailDivider, logVisible, CollapsibleTabs.Mode.NORMAL);
        }
    }

    ViewState viewState() {
        return new ViewState(detailTabs.getSelectedIndex(), rightSplit.normalDividerLocation(), editorLog.isLogVisible(),
                rightSplit.mode());
    }

    void restoreViewState(ViewState state) {
        detailTabs.setSelectedIndex(state == null ? 0 : state.detailTab());
        editorLog.showLog(state != null && state.logVisible());
        if (state != null) {
            rightSplit.setDividerLocation(state.detailDivider());
            rightSplit.setMode(state.detailMode());
        } else {
            rightSplit.setMode(CollapsibleTabs.Mode.NORMAL);
            if (rightSplit.getHeight() > 0) rightSplit.setDividerLocation(defaultDetailDividerLocation(rightSplit.getHeight()));
        }
    }

    static int defaultDetailDividerLocation(int availableHeight) {
        int proportionalHeight = (int) Math.round(availableHeight * 0.26);
        int detailHeight = Math.min(MAX_DEFAULT_DETAIL_HEIGHT,
                Math.max(MIN_DEFAULT_DETAIL_HEIGHT, proportionalHeight));
        return Math.max(0, availableHeight - detailHeight);
    }

    // -------------------------------------------------------------------------
    // Internal
    // -------------------------------------------------------------------------

    private static JTabbedPane buildDetailTabs(
            FlowWorkspaceController controller,
            MontoyaApi api,
            RequestResponsePanel requestResponsePanel,
            AccessUiController accessController,
            FlowExecutionLog executionLog) {
        JTabbedPane tabs = new JTabbedPane(JTabbedPane.TOP);

        RuleSummaryPanel rules = new RuleSummaryPanel(
                controller, requestResponsePanel::regexSelection, accessController, requestResponsePanel::displayedResponse);
        tabs.addTab("Rules", rules);
        requestResponsePanel.highlight().linkRules(rules, () -> tabs.setSelectedComponent(rules));
        tabs.addTab("Target", new StepTargetPanel(controller));
        tabs.addTab("Conditions & Actions", new ConditionActionPanel(controller));
        tabs.addTab("Execution", new ExecutionPanel(controller, accessController));
        tabs.addTab("Auto Trigger", new TriggerPanel(controller, accessController));
        tabs.addTab("Aggregation", new AggregationPanel(controller));
        tabs.addTab("Notes", buildNotesPanel(controller));

        return tabs;
    }

    /** Notes of the selected step; saved on focus loss, Ctrl+S (customizable) and before the selection changes. */
    static JPanel buildNotesPanel(FlowWorkspaceController controller) {
        JTextArea notes = new JTextArea();
        notes.setLineWrap(true);
        notes.setWrapStyleWord(true);
        notes.setEditable(true);
        String[] shownStepId = {null}; // the step whose notes the editor holds

        controller.addFlowChangeListener(() -> {
            FlowStep step = controller.selectedStep();
            String id = step == null ? null : step.id();
            if (!Objects.equals(id, shownStepId[0])) {
                String previous = shownStepId[0];
                shownStepId[0] = id;
                saveNotes(controller, previous, notes.getText()); // a selection change must not drop typed notes
            } else if (notes.isFocusOwner()) {
                return; // keep what is being typed; it is saved on focus loss
            }
            FlowStep current = controller.selectedStep();
            String text = current != null ? Objects.requireNonNullElse(current.notes(), "") : "";
            if (!notes.getText().equals(text)) notes.setText(text);
        });
        notes.addFocusListener(new java.awt.event.FocusAdapter() {
            @Override public void focusLost(java.awt.event.FocusEvent event) {
                if (!event.isTemporary()) saveNotes(controller, shownStepId[0], notes.getText());
            }
        });
        notes.getActionMap().put("saveNotes", new javax.swing.AbstractAction() {
            @Override public void actionPerformed(java.awt.event.ActionEvent event) {
                saveNotes(controller, shownStepId[0], notes.getText());
            }
        });
        dev.nquangit.corestra.ui.component.HotkeyBinder.bind(notes, javax.swing.JComponent.WHEN_FOCUSED,
                dev.nquangit.corestra.actions.HotkeyAction.NOTES_SAVE, "saveNotes");
        notes.setToolTipText("Saved automatically when you leave the notes"
                + dev.nquangit.corestra.actions.Hotkeys.hint(dev.nquangit.corestra.actions.HotkeyAction.NOTES_SAVE));

        JPanel panel = new JPanel(new BorderLayout());
        panel.setBorder(BorderFactory.createEmptyBorder(4, 6, 4, 6));
        panel.add(new JScrollPane(notes), BorderLayout.CENTER);
        return panel;
    }

    /** Stores {@code text} as the notes of step {@code stepId} (any flow); no-op when unchanged or gone. */
    static void saveNotes(FlowWorkspaceController controller, String stepId, String text) {
        if (stepId == null) return;
        for (FlowDefinition flow : controller.flows()) {
            for (FlowStep step : flow.steps()) {
                if (!step.id().equals(stepId)) continue;
                if (Objects.requireNonNullElse(step.notes(), "").equals(text)) return;
                List<FlowStep> steps = new ArrayList<>(flow.steps());
                steps.replaceAll(s -> s.id().equals(stepId) ? s.withNotes(text) : s);
                controller.updateFlow(new FlowDefinition(flow.id(), flow.name(), flow.description(),
                        flow.enabled(), steps, flow.rules(), flow.aggregation(), flow.triggerConfig()));
                return;
            }
        }
    }
}
