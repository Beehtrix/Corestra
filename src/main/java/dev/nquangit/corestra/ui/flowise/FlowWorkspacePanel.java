package dev.nquangit.corestra.ui.flowise;

import burp.api.montoya.MontoyaApi;
import dev.nquangit.corestra.flow.FlowDefinition;
import dev.nquangit.corestra.flow.FlowStep;
import dev.nquangit.corestra.flow.execution.FlowExecutionLog;
import dev.nquangit.corestra.ui.access.AccessUiController;
import dev.nquangit.corestra.ui.component.ChooserPopup;
import dev.nquangit.corestra.actions.HotkeyAction;
import dev.nquangit.corestra.ui.ThemeCoordinator;
import dev.nquangit.corestra.ui.component.CollapsibleTabs;
import dev.nquangit.corestra.ui.component.HotkeyBinder;
import dev.nquangit.corestra.ui.component.IconButton;
import dev.nquangit.corestra.ui.component.MenuGroup;
import dev.nquangit.corestra.ui.component.PopOutWindow;
import dev.nquangit.corestra.ui.component.StableSidebarSplitPane;
import dev.nquangit.corestra.ui.component.StyledButton;
import dev.nquangit.corestra.ui.component.UiPalette;
import dev.nquangit.corestra.ui.component.UiPolish;

import javax.swing.AbstractAction;
import javax.swing.BorderFactory;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JMenuItem;
import javax.swing.JPanel;
import javax.swing.JTabbedPane;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.event.ActionEvent;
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
 *   <li><b>Top:</b> {@link FlowToolbar}: run buttons, run status, Run Context, Send via and the Editor / Flow Log switch.</li>
 *   <li><b>Left column</b> (resizable, ~450 px): the one-line {@link StepListPanel} over the detail tabs
 *       (Rules · Target · If/Then · Trigger) in a {@link CollapsibleTabs} split. Maximizing the tabs hides the steps behind a
 *       one-line "Step n/N · name ▾" selector with ◀ ▶; collapsing them (Ctrl+Alt+D) gives the steps the column.</li>
 *   <li><b>Right:</b> {@link RequestResponsePanel} (request | response) at full height.</li>
 * </ul>
 * The ⧉ strip button moves the detail tabs themselves (never a copy) into one {@link PopOutWindow} per workspace,
 * e.g. on a second monitor; the left column then shows the steps at full height over a "Bring back · Focus" bar.
 */
public final class FlowWorkspacePanel extends JPanel {

    /** Default width of the left column (steps + detail tabs). */
    static final int LEFT_COLUMN_WIDTH = 450;
    /** The request/response editors keep at least 55% of the width. */
    static final double MAX_LEFT_RATIO = 0.45;
    static final int RULES_TAB = 0, TARGET_TAB = 1, IF_THEN_TAB = 2, TRIGGER_TAB = 3;
    static final String POP_OUT_BOUNDS_KEY = "corestra.detailWindow.bounds";
    private static final String TOGGLE_DETAILS = "corestra.flowise.toggleDetails";
    private static final String POP_OUT_TIP = "Pop out details to a separate window";
    private final FlowWorkspaceController controller;
    private final MontoyaApi api;
    private final StepListPanel stepList;
    private final JPanel leftColumn = new JPanel(new BorderLayout());
    private final IconButton popOutButton = new IconButton(IconButton.Glyph.POP_OUT, POP_OUT_TIP, null, this::togglePopOut);
    private PopOutWindow popOut; // created on first use; disposed when this panel leaves the UI or on unload
    private JPanel poppedColumn; // steps + "Details are in a separate window" bar, while popped out
    java.util.function.Supplier<PopOutWindow> popOutFactory; // tests: a headless window
    private final JTabbedPane detailTabs;
    private final CollapsibleTabs leftSplit;
    private final StableSidebarSplitPane mainSplit;
    private final FlowEditorLogPanel editorLog;
    private final JPanel stepSelector = new JPanel(new BorderLayout(2, 0));
    private final StyledButton stepPicker = StyledButton.ghost("");
    private final StyledButton previous = StyledButton.icon("◀", "Previous step");
    private final StyledButton next = StyledButton.icon("▶", "Next step");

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
        this.controller = Objects.requireNonNull(controller, "controller");
        this.api = Objects.requireNonNull(api, "api");

        stepList = new StepListPanel(controller, accessController, StepListPanel.Presentation.FLOWISE);
        RequestResponsePanel reqResp = new RequestResponsePanel(controller, api, executionLog);
        detailTabs = buildDetailTabs(controller, reqResp, accessController);

        leftSplit = new CollapsibleTabs(stepList, detailTabs);
        leftSplit.setName("flowStepDetailSplit");
        leftSplit.setResizeWeight(0.45);
        leftSplit.setDividerSize(7);
        leftSplit.setBorder(BorderFactory.createEmptyBorder());
        leftSplit.addComponentListener(new ComponentAdapter() {
            private boolean positioned;

            @Override
            public void componentResized(ComponentEvent event) {
                if (!positioned && leftSplit.getHeight() > 0) {
                    if (leftSplit.mode() == CollapsibleTabs.Mode.NORMAL) {
                        leftSplit.setDividerLocation(defaultDetailDividerLocation(leftSplit.getHeight()));
                    }
                    positioned = true;
                }
            }
        });
        leftSplit.addPropertyChangeListener(CollapsibleTabs.MODE_PROPERTY, event -> updateStepSelector());
        leftSplit.addStripButton(popOutButton);

        leftColumn.setName("flowLeftColumn");
        leftColumn.add(buildStepSelector(), BorderLayout.NORTH);
        leftColumn.add(leftSplit, BorderLayout.CENTER);

        // The flow toolbar hosts Send via and the Editor / Flow Log switch, so the editors keep their full height.
        editorLog = new FlowEditorLogPanel(reqResp, new FlowLogPanel(controller, executionLog, api), null, false);
        FlowSettingsPanel settings = new FlowSettingsPanel(controller, accessController);
        settings.showFlowSwitches();
        mainSplit = new StableSidebarSplitPane(leftColumn, FlowSettingsPanel.withStepDetail(controller, editorLog, settings), LEFT_COLUMN_WIDTH);
        mainSplit.setMaxSidebarRatio(MAX_LEFT_RATIO);
        mainSplit.setName("flowRequestListSplit");
        getActionMap().put(TOGGLE_DETAILS, new AbstractAction() {
            @Override public void actionPerformed(ActionEvent event) {
                if (isPoppedOut()) popOut.focus(); else leftSplit.toggleCollapsed();
            }
        });
        HotkeyBinder.bind(this, JComponent.WHEN_ANCESTOR_OF_FOCUSED_COMPONENT, HotkeyAction.TOGGLE_DETAILS, TOGGLE_DETAILS);
        reqResp.highlight().bindToggleKey(this);

        AddStepActions addStep = new AddStepActions(controller, api);
        stepList.setAddAction("Paste raw request…", () -> addStep.pasteRaw(this));
        stepList.addAddAction("From Proxy history…", () -> addStep.fromProxyHistory(this));
        stepList.setConditionHintAction(step -> showDetailTab(IF_THEN_TAB));

        add(mainSplit, BorderLayout.CENTER); // first child: tests and callers read the split at index 0
        add(new FlowToolbar(controller, accessController, mainSplit.collapseButton(),
                new RequestSendModeControl(controller), editorLog.viewSwitch(), stepList::setExecutionStatuses), BorderLayout.NORTH);
        controller.addFlowChangeListener(this::updateStepSelector);
        controller.addFlowChangeListener(this::updatePopOutTitle);
        updateStepSelector();
    }

    /** Leaving the UI for good (not a flow switch, which re-adds this panel at once) closes the detail window. */
    @Override public void removeNotify() {
        super.removeNotify();
        SwingUtilities.invokeLater(() -> {
            if (!isDisplayable() && popOut != null) {
                popOut.dispose();
                popOut = null;
            }
        });
    }

    boolean isPoppedOut() {
        return popOut != null && popOut.isOpen();
    }

    private void togglePopOut() {
        if (isPoppedOut()) popOut.close(); else popOut();
    }

    /** Moves the detail tabs (not a copy) into the detail window; already out = brings that window to front. */
    void popOut() {
        if (isPoppedOut()) {
            popOut.focus();
            return;
        }
        if (popOut == null) popOut = popOutFactory != null ? popOutFactory.get() : newPopOutWindow();
        Component tabs = leftSplit.getBottomComponent(); // the tabs with their strip buttons
        JPanel content = new JPanel(new BorderLayout());
        content.add(tabs, BorderLayout.CENTER);
        poppedColumn = new JPanel(new BorderLayout());
        poppedColumn.add(stepList, BorderLayout.CENTER);
        poppedColumn.add(poppedBar(), BorderLayout.SOUTH);
        leftColumn.remove(leftSplit);
        leftColumn.add(poppedColumn, BorderLayout.CENTER);
        leftColumn.revalidate();
        leftColumn.repaint();
        leftSplit.setSplitButtonsVisible(false);
        popOutButton.setGlyph(IconButton.Glyph.DOCK, "Bring details back (Esc in the window)");
        updatePopOutTitle();
        popOut.open(content, () -> dock(tabs));
        updateStepSelector();
    }

    /** Puts the tabs back into the left column, keeping the split's divider and mode (also if changed meanwhile). */
    private void dock(Component tabs) {
        int divider = leftSplit.normalDividerLocation();
        CollapsibleTabs.Mode mode = leftSplit.mode();
        leftColumn.remove(poppedColumn);
        poppedColumn = null;
        leftSplit.setTopComponent(stepList);
        leftSplit.setBottomComponent(tabs);
        leftColumn.add(leftSplit, BorderLayout.CENTER);
        leftSplit.setSplitButtonsVisible(true);
        popOutButton.setGlyph(IconButton.Glyph.POP_OUT, POP_OUT_TIP);
        leftColumn.revalidate();
        leftColumn.repaint();
        SwingUtilities.invokeLater(() -> { // after the split has its size again
            if (divider > 0) leftSplit.setDividerLocation(divider);
            leftSplit.setMode(mode);
            updateStepSelector();
        });
    }

    private PopOutWindow newPopOutWindow() {
        var prefs = api.persistence().preferences();
        return PopOutWindow.frame(api.userInterface().swingUtils().suiteFrame(), root -> {
            ThemeCoordinator.applyTheme(root, api); // Burp re-themes this tree on theme changes
            UiPolish.apply(root);
        }, POP_OUT_BOUNDS_KEY, prefs::getString, prefs::setString);
    }

    private JPanel poppedBar() {
        JPanel bar = new JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.LEFT, 6, 3));
        bar.setName("flowDetailsPoppedOut");
        bar.setBorder(BorderFactory.createMatteBorder(1, 0, 0, 0, UiPalette.hairline()));
        JLabel text = new JLabel("Details are in a separate window ·");
        text.setForeground(UiPalette.muted());
        StyledButton back = StyledButton.ghost("Bring back");
        back.addActionListener(event -> { if (popOut != null) popOut.close(); });
        StyledButton focus = StyledButton.ghost("Focus");
        focus.addActionListener(event -> { if (popOut != null) popOut.focus(); });
        bar.add(text);
        bar.add(back);
        bar.add(focus);
        return bar;
    }

    private void updatePopOutTitle() {
        if (popOut != null) popOut.setTitle(popOutTitle(controller.activeFlow(), controller.selectedStep()));
    }

    /** "Corestra · flow › Step n: step" for the detail window. */
    static String popOutTitle(FlowDefinition flow, FlowStep step) {
        String title = "Corestra · " + (flow == null ? "no flow" : flow.name());
        int index = flow == null || step == null ? -1 : indexOf(flow, step.id());
        return index < 0 ? title : title + " › Step " + (index + 1) + ": " + step.name();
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
        return new ViewState(detailTabs.getSelectedIndex(), leftSplit.normalDividerLocation(), editorLog.isLogVisible(),
                leftSplit.mode());
    }

    void restoreViewState(ViewState state) {
        detailTabs.setSelectedIndex(state == null || state.detailTab() < 0 || state.detailTab() >= detailTabs.getTabCount()
                ? 0 : state.detailTab());
        editorLog.showLog(state != null && state.logVisible());
        if (state != null) {
            leftSplit.setDividerLocation(state.detailDivider());
            leftSplit.setMode(state.detailMode());
        } else {
            leftSplit.setMode(CollapsibleTabs.Mode.NORMAL);
            if (leftSplit.getHeight() > 0) leftSplit.setDividerLocation(defaultDetailDividerLocation(leftSplit.getHeight()));
        }
        updateStepSelector();
    }

    /** Divider of the left column: the steps get ~45% of the height, the detail tabs the rest. */
    static int defaultDetailDividerLocation(int availableHeight) {
        return Math.max(0, (int) Math.round(availableHeight * 0.45));
    }

    /** Selects detail tab {@code index}, un-collapsing the detail section when needed. */
    void showDetailTab(int index) {
        detailTabs.setSelectedIndex(index);
        if (isPoppedOut()) popOut.focus();
        else if (leftSplit.mode() == CollapsibleTabs.Mode.COLLAPSED) leftSplit.setMode(CollapsibleTabs.Mode.NORMAL);
    }

    // -------------------------------------------------------------------------
    // Internal
    // -------------------------------------------------------------------------

    /** "◀ Step n/N · name ▾ ▶ ☰", shown only while the step list is hidden (detail tabs maximized). */
    private JPanel buildStepSelector() {
        stepSelector.setName("flowStepSelector");
        stepSelector.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createMatteBorder(0, 0, 1, 0, UiPalette.hairline()),
                BorderFactory.createEmptyBorder(2, 4, 2, 4)));
        stepPicker.setName("flowStepPicker");
        stepPicker.setHorizontalAlignment(SwingConstants.LEFT);
        stepPicker.setToolTipText("Pick another step");
        stepPicker.setMinimumSize(new Dimension(0, 0));
        stepPicker.addActionListener(event -> stepMenu().show(stepPicker, 0, stepPicker.getHeight()));
        previous.addActionListener(event -> moveSelection(-1));
        next.addActionListener(event -> moveSelection(1));
        StyledButton showList = StyledButton.icon("☰", "Show the step list");
        showList.addActionListener(event -> leftSplit.setMode(CollapsibleTabs.Mode.NORMAL));
        JPanel arrows = new JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.RIGHT, 2, 0));
        arrows.setOpaque(false);
        arrows.add(previous);
        arrows.add(next);
        arrows.add(showList);
        stepSelector.add(stepPicker, BorderLayout.CENTER);
        stepSelector.add(arrows, BorderLayout.EAST);
        stepSelector.setVisible(false);
        return stepSelector;
    }

    private void updateStepSelector() {
        boolean listHidden = !isPoppedOut() && leftSplit.mode() == CollapsibleTabs.Mode.MAXIMIZED;
        FlowDefinition flow = controller.activeFlow();
        FlowStep step = controller.selectedStep();
        int index = flow == null || step == null ? -1 : indexOf(flow, step.id());
        int count = flow == null ? 0 : flow.steps().size();
        String text = controller.flowSettingsShown() ? "⚙ Flow settings"
                : index < 0 ? "No step selected" : "Step " + (index + 1) + "/" + count + " · " + step.name();
        stepPicker.setText(ChooserPopup.clip(text, 60) + "  ▾");
        stepPicker.setToolTipText(text.length() > 60 ? text : "Pick another step");
        previous.setEnabled(index > 0);
        next.setEnabled(index >= 0 && index < count - 1);
        if (stepSelector.isVisible() != listHidden) {
            stepSelector.setVisible(listHidden);
            stepSelector.revalidate();
        }
    }

    private void moveSelection(int delta) {
        FlowDefinition flow = controller.activeFlow();
        FlowStep step = controller.selectedStep();
        int index = flow == null || step == null ? -1 : indexOf(flow, step.id());
        int target = index + delta;
        if (index >= 0 && target >= 0 && target < flow.steps().size()) controller.setSelectedStep(flow.steps().get(target));
    }

    private javax.swing.JPopupMenu stepMenu() {
        List<MenuGroup.Entry> entries = new ArrayList<>();
        FlowDefinition flow = controller.activeFlow();
        if (flow != null) {
            JMenuItem settings = new JMenuItem("⚙ Flow settings");
            settings.addActionListener(event -> controller.showFlowSettings(true));
            entries.add(new MenuGroup.Entry(MenuGroup.EDIT, settings));
            for (int i = 0; i < flow.steps().size(); i++) {
                FlowStep step = flow.steps().get(i);
                JMenuItem item = new JMenuItem((i + 1) + ". " + ChooserPopup.clip(step.name(), 60));
                if (step.name().length() > 60) item.setToolTipText(step.name());
                item.addActionListener(event -> controller.setSelectedStep(step));
                entries.add(new MenuGroup.Entry(MenuGroup.EDIT, item));
            }
        }
        return MenuGroup.popup(entries);
    }

    private static int indexOf(FlowDefinition flow, String stepId) {
        for (int i = 0; i < flow.steps().size(); i++) if (flow.steps().get(i).id().equals(stepId)) return i;
        return -1;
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
