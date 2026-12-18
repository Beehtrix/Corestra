package dev.nquangit.corestra.ui.flowise;

import burp.api.montoya.MontoyaApi;
import dev.nquangit.corestra.flow.FlowDefinition;
import dev.nquangit.corestra.flow.FlowStep;
import dev.nquangit.corestra.flow.execution.FlowExecutionLog;
import dev.nquangit.corestra.ui.access.AccessUiController;
import dev.nquangit.corestra.ui.component.CollapsibleTabs;
import dev.nquangit.corestra.ui.component.PopOutWindow;
import dev.nquangit.corestra.ui.component.StableSidebarSplitPane;

import javax.swing.JPanel;
import javax.swing.JTabbedPane;
import java.awt.BorderLayout;
import java.util.Objects;

/**
 * The content panel for a single flow tab inside the Flowise editor.
 *
 * <p>Layout:
 * <ul>
 *   <li><b>Top:</b> {@link FlowToolbar}: run buttons, run status, Run Context, Send via and the Editor / Flow Log switch.</li>
 *   <li><b>Left column</b> (resizable, ~450 px): a {@link StepDetailColumn} (shared with Manual Testing): the one-line
 *       {@link StepListPanel} over the detail tabs (Rules · Target · If/Then · Trigger), collapse / maximize with a
 *       "Step n/N · name ▾" selector, and the ⧉ pop-out to one {@link PopOutWindow} per workspace.</li>
 *   <li><b>Right:</b> {@link RequestResponsePanel} (request | response) at full height.</li>
 * </ul>
 */
public final class FlowWorkspacePanel extends JPanel {

    /** Default width of the left column (steps + detail tabs). */
    static final int LEFT_COLUMN_WIDTH = 450;
    /** The request/response editors keep at least 55% of the width. */
    static final double MAX_LEFT_RATIO = 0.45;
    static final int RULES_TAB = 0, TARGET_TAB = 1, IF_THEN_TAB = 2, TRIGGER_TAB = 3;
    static final String POP_OUT_BOUNDS_KEY = "corestra.detailWindow.bounds";
    private final StepListPanel stepList;
    private final StepDetailColumn leftColumn;
    java.util.function.Supplier<PopOutWindow> popOutFactory; // tests: a headless window
    private final JTabbedPane detailTabs;
    private final CollapsibleTabs leftSplit;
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

        stepList = new StepListPanel(controller, accessController, StepListPanel.Presentation.FLOWISE);
        RequestResponsePanel reqResp = new RequestResponsePanel(controller, api, executionLog);
        detailTabs = buildDetailTabs(controller, reqResp, accessController);
        leftColumn = new StepDetailColumn("flow", controller, stepList, detailTabs, null,
                () -> popOutFactory != null ? popOutFactory.get() : StepDetailColumn.window(api, POP_OUT_BOUNDS_KEY));
        leftSplit = leftColumn.split();

        // The flow toolbar hosts Send via and the Editor / Flow Log switch, so the editors keep their full height.
        editorLog = new FlowEditorLogPanel(reqResp, new FlowLogPanel(controller, executionLog, api), null, false);
        FlowSettingsPanel settings = new FlowSettingsPanel(controller, accessController);
        settings.showFlowSwitches();
        mainSplit = new StableSidebarSplitPane(leftColumn, FlowSettingsPanel.withStepDetail(controller, editorLog, settings), LEFT_COLUMN_WIDTH);
        mainSplit.setMaxSidebarRatio(MAX_LEFT_RATIO);
        mainSplit.setName("flowRequestListSplit");
        leftColumn.bindToggleKey(this);
        reqResp.highlight().bindToggleKey(this);

        AddStepActions addStep = new AddStepActions(controller, api);
        stepList.setAddAction("Paste raw request…", () -> addStep.pasteRaw(this));
        stepList.addAddAction("From Proxy history…", () -> addStep.fromProxyHistory(this));
        stepList.setConditionHintAction(step -> showDetailTab(IF_THEN_TAB));

        add(mainSplit, BorderLayout.CENTER); // first child: tests and callers read the split at index 0
        add(new FlowToolbar(controller, accessController, mainSplit.collapseButton(),
                new RequestSendModeControl(controller), editorLog.viewSwitch(), stepList::setExecutionStatuses), BorderLayout.NORTH);
    }

    boolean isPoppedOut() {
        return leftColumn.isPoppedOut();
    }

    /** Moves the detail tabs (not a copy) into the detail window; already out = brings that window to front. */
    void popOut() {
        leftColumn.popOut();
    }

    /** "Corestra · flow › Step n: step" for the detail window. */
    static String popOutTitle(FlowDefinition flow, FlowStep step) {
        return StepDetailColumn.popOutTitle(null, flow, step);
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
        StepDetailColumn.ViewState column = leftColumn.viewState();
        return new ViewState(column.detailTab(), column.detailDivider(), editorLog.isLogVisible(), column.detailMode());
    }

    void restoreViewState(ViewState state) {
        editorLog.showLog(state != null && state.logVisible());
        leftColumn.restoreViewState(state == null ? null
                : new StepDetailColumn.ViewState(state.detailTab(), state.detailDivider(), state.detailMode()));
    }

    /** Divider of the left column: the steps get ~45% of the height, the detail tabs the rest. */
    static int defaultDetailDividerLocation(int availableHeight) {
        return StepDetailColumn.defaultDetailDividerLocation(availableHeight);
    }

    /** Selects detail tab {@code index}, un-collapsing the detail section when needed. */
    void showDetailTab(int index) {
        leftColumn.showDetailTab(index);
    }

    private static JTabbedPane buildDetailTabs(
            FlowWorkspaceController controller,
            RequestResponsePanel requestResponsePanel,
            AccessUiController accessController) {
        JTabbedPane tabs = new JTabbedPane(JTabbedPane.TOP);
        RuleSummaryPanel rules = new RuleSummaryPanel(
                controller, requestResponsePanel::regexSelection, accessController, requestResponsePanel::displayedResponse);
        rules.showRunHints(true);
        rules.useInlineEditor();
        tabs.addTab("Rules", rules);
        // Leaving Rules while a rule page has unsaved changes asks first; "Keep editing" stays on Rules.
        tabs.addChangeListener(event -> {
            if (tabs.getSelectedComponent() != rules && !rules.confirmLeaveEditor()) tabs.setSelectedComponent(rules);
        });
        requestResponsePanel.highlight().linkRules(rules, () -> tabs.setSelectedComponent(rules));
        tabs.addTab("Target", new StepTargetPanel(controller));
        tabs.addTab("If/Then", new ConditionActionPanel(controller));
        tabs.addTab("Trigger", new TriggerTab(controller, accessController));
        return tabs;
    }
}
