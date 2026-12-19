package dev.nquangit.corestra.ui.flowise;

import dev.nquangit.corestra.ui.component.Tooltips;
import dev.nquangit.corestra.flow.FlowDefinition;
import dev.nquangit.corestra.flow.FlowRuleSet;
import dev.nquangit.corestra.flow.FlowStep;
import dev.nquangit.corestra.flow.StoredRequestTemplate;
import dev.nquangit.corestra.flow.TargetRule;
import dev.nquangit.corestra.flow.rule.ExtractRule;
import dev.nquangit.corestra.flow.rule.InjectRule;
import dev.nquangit.corestra.ui.access.AccessUiController;
import dev.nquangit.corestra.ui.component.ChooserPopup;
import dev.nquangit.corestra.ui.component.Drawer;
import dev.nquangit.corestra.ui.component.EmptyHint;
import dev.nquangit.corestra.ui.component.Section;
import dev.nquangit.corestra.ui.component.TableHeaderBar;
import dev.nquangit.corestra.ui.component.FormDialogs;
import dev.nquangit.corestra.ui.component.MenuGroup;
import dev.nquangit.corestra.ui.component.RowActions;
import dev.nquangit.corestra.ui.component.Toast;
import dev.nquangit.corestra.ui.component.WrappedText;
import dev.nquangit.corestra.util.Duplicates;

import javax.swing.BorderFactory;
import javax.swing.BoxLayout;
import javax.swing.JCheckBox;
import javax.swing.JComponent;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTable;
import javax.swing.ListSelectionModel;
import javax.swing.table.DefaultTableModel;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * Flow settings of the active flow, opened as an overlay {@link Drawer} from the pinned "⚙ Flow settings" row: shared
 * inject/extract rules, default variables, ordered target rules and flow switches (enable, session-handling
 * prerequisite, Organizer log). The step detail stays visible behind it. Rule changes are one
 * {@code controller.updateActiveFlowRules}. This panel only holds the pages; {@link #withStepDetail} shows them.
 * Call on the EDT.
 */
public final class FlowSettingsPanel extends JPanel {
    private static final String[] INJECT_COLUMNS = {"On", "Name", "Target", "Selector", "Value", "Skips steps"};
    private static final String[] EXTRACT_COLUMNS = {"On", "Name", "Type", "Selector", "→ Variable", "Skips steps"};
    private static final String[] TARGET_COLUMNS = {"On", "Name", "Match", "Connect to", "Path", "Host", "SNI", "Skips steps"};

    private final FlowWorkspaceController controller;
    private final AccessUiController accessController;
    final RuleTransfer transfer;
    final DefaultTableModel injectModel = ruleModel(INJECT_COLUMNS);
    final DefaultTableModel extractModel = ruleModel(EXTRACT_COLUMNS);
    final DefaultTableModel variablesModel = new DefaultTableModel(new Object[]{"Key", "Value"}, 0);
    final DefaultTableModel targetModel = ruleModel(TARGET_COLUMNS);
    final JTable injectTable = table(injectModel);
    final JTable extractTable = table(extractModel);
    final JTable variablesTable = table(variablesModel);
    final JTable targetTable = table(targetModel);
    private boolean refreshing;
    private final JComboBox<dev.nquangit.corestra.flow.OrganizerLogMode> organizerLog = OrganizerLogControl.flowSelector();
    final JCheckBox flowEnabledBox = new JCheckBox("Enable this flow");
    final JCheckBox sessionHandlingBox = new JCheckBox("Register as session-handling prerequisite");
    private final JComponent rulesPage;
    private final JComponent variablesPage;
    private final JComponent targetPage;
    private final JComponent flowPage;
    private final JComponent flowSwitches;

    public FlowSettingsPanel(FlowWorkspaceController controller, AccessUiController accessController) {
        super(new BorderLayout());
        this.controller = Objects.requireNonNull(controller, "controller");
        this.accessController = accessController;
        this.transfer = new RuleTransfer(controller);
        setName("flowSettingsPanel");
        for (JTable rules : List.of(injectTable, extractTable, targetTable)) {
            rules.getColumnModel().getColumn(0).setMaxWidth(40);
        }

        TableHeaderBar injectBar = RowActions.on(injectTable).add("Add inject rule", this::addInject).edit(this::editInject)
                .item("Exclude steps…", () -> excludeSteps(false))
                .item("Copy rule(s) to clipboard", dev.nquangit.corestra.actions.HotkeyAction.COPY_RULES, () -> copySelected(false)).group(MenuGroup.CLIPBOARD)
                .add("Paste rules", dev.nquangit.corestra.actions.HotkeyAction.PASTE_RULES, () -> transfer.pasteToSettings(this, false)).group(MenuGroup.CLIPBOARD)
                .item("Duplicate", () -> duplicate(false))
                .remove(() -> remove(false))
                .clearAll("shared inject rules", () -> saveRules(rules().sharedExtractRules(), List.of())).install()
                .headerBar("Inject rules");
        TableHeaderBar extractBar = RowActions.on(extractTable).add("Add extract rule", this::addExtract).edit(this::editExtract)
                .item("Exclude steps…", () -> excludeSteps(true))
                .item("Copy rule(s) to clipboard", dev.nquangit.corestra.actions.HotkeyAction.COPY_RULES, () -> copySelected(true)).group(MenuGroup.CLIPBOARD)
                .add("Paste rules", dev.nquangit.corestra.actions.HotkeyAction.PASTE_RULES, () -> transfer.pasteToSettings(this, true)).group(MenuGroup.CLIPBOARD)
                .item("Duplicate", () -> duplicate(true))
                .remove(() -> remove(true))
                .clearAll("shared extract rules", () -> saveRules(List.of(), rules().sharedInjectRules())).install()
                .headerBar("Extract rules");
        TableHeaderBar variablesBar = RowActions.on(variablesTable).add("Add variable", this::addVariable)
                .copy("Copy placeholder", row -> "{{" + cell(variablesModel, row, 0) + "}}")
                .copyValue("Copy value", row -> cell(variablesModel, row, 1))
                .remove(this::removeVariables)
                .clearAll("default variables", () -> saveVariables(Map.of())).install()
                .headerBar("Default variables");
        TableHeaderBar targetBar = RowActions.on(targetTable).add("Add target rule", this::addTarget).edit(this::editTarget)
                .item("Exclude steps…", this::excludeTargetSteps)
                .item("Duplicate", this::duplicateTarget)
                .item("Move up", () -> moveTarget(-1)).group(MenuGroup.EDIT)
                .item("Move down", () -> moveTarget(1)).group(MenuGroup.EDIT)
                .remove(this::removeTargets)
                .clearAll("target rules", () -> saveTargets(List.of())).install()
                .headerBar("Target rules");

        injectModel.addTableModelListener(event -> { if (!refreshing && event.getColumn() == 0) toggle(false, event.getFirstRow()); });
        extractModel.addTableModelListener(event -> { if (!refreshing && event.getColumn() == 0) toggle(true, event.getFirstRow()); });
        variablesModel.addTableModelListener(event -> { if (!refreshing) saveVariablesFromTable(); });
        targetModel.addTableModelListener(event -> { if (!refreshing && event.getColumn() == 0) toggleTarget(event.getFirstRow()); });

        JSplitPane rulesSplit = new JSplitPane(JSplitPane.VERTICAL_SPLIT,
                page(injectBar, "Applied to every step before the step's own rules; a step rule with the same target and selector wins.",
                        EmptyHint.wrap(injectTable, "No shared inject rules (e.g. a User-Agent header).",
                                EmptyHint.action("+ Add inject rule", this::addInject),
                                EmptyHint.action("Paste rules", () -> transfer.pasteToSettings(this, false)))),
                page(extractBar, "Run on every step's response after its own extractors; a step extractor of the same variable wins.",
                        EmptyHint.wrap(extractTable, "No shared extract rules.",
                                EmptyHint.action("+ Add extract rule", this::addExtract),
                                EmptyHint.action("Paste rules", () -> transfer.pasteToSettings(this, true)))));
        rulesSplit.setResizeWeight(0.5);
        rulesSplit.setBorder(BorderFactory.createEmptyBorder());
        rulesPage = rulesSplit;
        variablesPage = page(variablesBar, "Initial values of every run. Run Context or lane values win; values extracted during "
                + "the run win over both. Edit cells in place.", EmptyHint.wrap(variablesTable, "No default variables.",
                EmptyHint.action("+ Add variable", this::addVariable)));
        targetPage = page(targetBar, "The first enabled rule whose Match fits a step's captured host decides where it connects; a "
                + "step's own target rule wins. Fields render at send time ({{var}}, pipes, $1).",
                EmptyHint.wrap(targetTable, "No target rules (e.g. dev → prod).", EmptyHint.action("+ Add target rule", this::addTarget)));

        flowEnabledBox.setToolTipText("Master switch — when disabled this flow is skipped by session handling and auto-trigger");
        flowEnabledBox.addActionListener(event -> saveFlowSwitches());
        sessionHandlingBox.addActionListener(event -> saveFlowSwitches());
        JPanel switches = new JPanel();
        switches.setLayout(new BoxLayout(switches, BoxLayout.Y_AXIS));
        switches.setOpaque(false);
        switches.add(flowEnabledBox);
        switches.add(sessionHandlingBox);
        flowSwitches = Section.of("Flow", "Disabled flows are skipped by session handling and auto-trigger.", switches);
        flowSwitches.setVisible(false); // Flowise only; Manual Testing flows are never triggered
        JLabel organizerLabel = new JLabel("Steps without their own:");
        organizerLabel.setLabelFor(organizerLog);
        organizerLabel.setToolTipText(Tooltips.text(OrganizerLogControl.HINT));
        JPanel organizer = new JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.LEFT, 6, 0));
        organizer.setOpaque(false);
        organizer.add(organizerLabel);
        organizer.add(organizerLog);
        organizerLog.addActionListener(event -> {
            if (refreshing || controller.activeFlow() == null) return;
            var mode = (dev.nquangit.corestra.flow.OrganizerLogMode) organizerLog.getSelectedItem();
            if (mode != null && mode != rules().organizerLog()) controller.updateActiveFlowRules(rules().withOrganizerLog(mode));
        });
        JComponent flowStack = Section.stack(flowSwitches, Section.of("Organizer log", OrganizerLogControl.HINT, organizer));
        flowStack.setBorder(BorderFactory.createEmptyBorder(0, 8, 8, 8));
        flowPage = flowStack;

        controller.addFlowChangeListener(this::refresh);
        refresh();
    }

    /**
     * Flowise: shows "Enable this flow" and "Register as session-handling prerequisite" on the Flow page, and adds the
     * Aggregation page (live response aggregation of auto-triggered runs).
     */
    public void showFlowSwitches() {
        flowSwitches.setVisible(true);
        if (aggregationPage == null) aggregationPage = new AggregationPanel(controller, AggregationPanel.Part.FLOW);
    }

    /** The overlay pages: Shared rules, Default variables, Target, [Aggregation,] Flow. */
    List<Drawer.Section> drawerSections() {
        List<Drawer.Section> sections = new java.util.ArrayList<>(List.of(
                new Drawer.Section("Shared rules", () -> badge(rules().sharedInjectRules().size() + rules().sharedExtractRules().size()), rulesPage),
                new Drawer.Section("Default variables", () -> badge(rules().defaultVariables().size()), variablesPage),
                new Drawer.Section("Target", () -> badge(rules().targetRules().size()), targetPage)));
        if (aggregationPage != null) sections.add(new Drawer.Section("Aggregation",
                () -> controller.activeFlow() != null && controller.activeFlow().aggregation().enabled() ? "on" : null, aggregationPage));
        sections.add(new Drawer.Section("Flow", null, flowPage));
        return sections;
    }

    private javax.swing.JComponent aggregationPage;

    private static String badge(int count) {
        return count == 0 ? null : Integer.toString(count);
    }

    /**
     * Returns {@code stepDetail} wrapped so that the Flow settings overlay opens over it whenever the controller asks
     * for it ({@link FlowWorkspaceController#showFlowSettings} or {@link FlowWorkspaceController#selectFlowSettings});
     * closing the overlay restores the previous step when the settings row had taken the selection.
     */
    public static JPanel withStepDetail(FlowWorkspaceController controller, java.awt.Component stepDetail, FlowSettingsPanel settings) {
        JPanel panel = new JPanel(new BorderLayout());
        panel.add(stepDetail, BorderLayout.CENTER);
        Drawer.Handle[] drawer = {null};
        String[] lastStep = {null};
        int[] reveals = {controller.flowSettingsReveals()};
        Runnable sync = () -> {
            FlowStep step = controller.selectedStep();
            if (step != null) lastStep[0] = step.id();
            boolean open = drawer[0] != null && drawer[0].isOpen();
            boolean wanted = controller.flowSettingsShown();
            boolean reveal = reveals[0] != controller.flowSettingsReveals();
            reveals[0] = controller.flowSettingsReveals();
            if (wanted && open && reveal && drawer[0].isStashed()) {
                drawer[0].restore(); // asked again while hidden by a click outside: the same overlay comes back
                drawer[0].refresh();
            } else if (wanted && !open && panel.isShowing()) {
                FlowDefinition flow = controller.activeFlow();
                drawer[0] = Drawer.open(panel, new Drawer.Spec("Flow settings · " + ChooserPopup.clip(flow.name(), 40))
                        .sections(settings.drawerSections())
                        .footerText("Saved automatically · Esc to close")
                        .width(0.7, 520, 1100).key("flowise.flowSettings")
                        .onClosed(() -> {
                            controller.showFlowSettings(false);
                            if (controller.flowSettingsSelected()) {
                                FlowDefinition active = controller.activeFlow();
                                controller.setSelectedStep(active == null ? null : active.steps().stream()
                                        .filter(s -> s.id().equals(lastStep[0])).findFirst()
                                        .orElse(active.steps().isEmpty() ? null : active.steps().getFirst()));
                            }
                        }));
            } else if (!wanted && open) {
                drawer[0].dispose();
            } else if (open) {
                drawer[0].refresh();
            }
        };
        controller.addFlowChangeListener(sync);
        return panel;
    }

    // -------------------------------------------------------------------------
    // Refresh
    // -------------------------------------------------------------------------

    private void refresh() {
        if (variablesTable.isEditing()) return; // keep the cell being typed in
        FlowDefinition flow = controller.activeFlow();
        FlowRuleSet rules = flow == null ? FlowRuleSet.empty() : flow.rules();
        refreshing = true;
        try {
            injectModel.setRowCount(0);
            for (InjectRule rule : rules.sharedInjectRules()) {
                injectModel.addRow(new Object[]{rule.enabled(), rule.name(), rule.target(),
                        rule.target().usesTargetSelector() ? rule.targetSelector() : "", RuleSummaryPanel.valueText(rule),
                        skips(flow, rules.excludedSteps(rule.id()))});
            }
            extractModel.setRowCount(0);
            for (ExtractRule rule : rules.sharedExtractRules()) {
                extractModel.addRow(new Object[]{rule.enabled(), rule.name(), rule.extractorType(),
                        rule.extractorType().usesSourceSelector() ? rule.sourceSelector() : "", rule.targetVariableName(),
                        skips(flow, rules.excludedSteps(rule.id()))});
            }
            organizerLog.setSelectedItem(rules.organizerLog());
            organizerLog.setEnabled(flow != null);
            flowEnabledBox.setEnabled(flow != null);
            sessionHandlingBox.setEnabled(flow != null);
            flowEnabledBox.setSelected(flow != null && flow.enabled());
            sessionHandlingBox.setSelected(flow != null && flow.triggerConfig().sessionHandlingIntegrationEnabled());
            targetModel.setRowCount(0);
            for (TargetRule rule : rules.targetRules()) {
                targetModel.addRow(new Object[]{rule.enabled(), rule.name(), targetMatch(rule), targetConnect(rule),
                        rule.pathFromUrl() ? "URL" : "Template", targetHost(rule), targetSni(rule),
                        skips(flow, rules.excludedSteps(rule.id()))});
            }
            List<Object[]> rows = new ArrayList<>();
            rules.defaultVariables().forEach((key, value) -> rows.add(new Object[]{key, value}));
            if (!sameRows(rows)) {
                variablesModel.setRowCount(0);
                rows.forEach(variablesModel::addRow);
            }
        } finally {
            refreshing = false;
        }
    }

    private boolean sameRows(List<Object[]> rows) {
        if (rows.size() != variablesModel.getRowCount()) return false;
        for (int i = 0; i < rows.size(); i++) {
            if (!Objects.equals(rows.get(i)[0], cell(variablesModel, i, 0))
                    || !Objects.equals(rows.get(i)[1], Objects.toString(variablesModel.getValueAt(i, 1), ""))) return false;
        }
        return true;
    }

    /** "—" when the rule applies everywhere, else the skipped steps' labels. */
    static String skips(FlowDefinition flow, Set<String> excluded) {
        if (flow == null || excluded.isEmpty()) return "—";
        List<String> labels = new ArrayList<>();
        for (int i = 0; i < flow.steps().size(); i++) {
            FlowStep step = flow.steps().get(i);
            if (excluded.contains(step.id())) labels.add((i + 1) + ". " + FlowLabels.stepLabel(flow, step.id()));
        }
        return labels.isEmpty() ? "—" : String.join(", ", labels);
    }

    // -------------------------------------------------------------------------
    // Rules
    // -------------------------------------------------------------------------

    private FlowRuleSet rules() {
        FlowDefinition flow = controller.activeFlow();
        return flow == null ? FlowRuleSet.empty() : flow.rules();
    }

    private void saveRules(List<ExtractRule> extract, List<InjectRule> inject) {
        controller.updateActiveFlowRules(rules().withSharedRules(extract, inject));
    }

    /** The rule editors need a step for context; shared rules have none, so they get a blank one (last step's sample). */
    private FlowStep contextStep() {
        FlowDefinition flow = controller.activeFlow();
        FlowStep sample = flow == null || flow.steps().isEmpty() ? null : flow.steps().getLast();
        return new FlowStep("flow-settings", "Flow settings", true, "",
                sample == null ? new StoredRequestTemplate("GET", "https", "", 443, "/", List.of(), "") : sample.requestTemplate(),
                List.of(), List.of(), List.of(), FlowStep.StepErrorStrategy.FAIL_FLOW)
                .withLastResponseRaw(sample == null ? null : sample.lastResponseRaw());
    }

    private void addInject() {
        if (controller.activeFlow() == null) return;
        RuleEditorDialog.openForInject(this, controller, contextStep(), null, accessController, saved -> {
            List<InjectRule> inject = new ArrayList<>(rules().sharedInjectRules());
            inject.add(saved);
            saveRules(rules().sharedExtractRules(), inject);
        });
    }

    private void editInject() {
        int row = injectTable.getSelectedRowCount() == 1 ? injectTable.getSelectedRow() : -1;
        if (row < 0 || row >= rules().sharedInjectRules().size()) return;
        InjectRule rule = rules().sharedInjectRules().get(row);
        RuleEditorDialog.openForInject(this, controller, contextStep(), rule, accessController, saved ->
                saveRules(rules().sharedExtractRules(), replace(rules().sharedInjectRules(), rule.id(), saved, InjectRule::id)));
    }

    private void addExtract() {
        if (controller.activeFlow() == null) return;
        RuleEditorDialog.openForExtract(this, controller, contextStep(), null, saved -> {
            List<ExtractRule> extract = new ArrayList<>(rules().sharedExtractRules());
            extract.add(saved);
            saveRules(extract, rules().sharedInjectRules());
        });
    }

    private void editExtract() {
        int row = extractTable.getSelectedRowCount() == 1 ? extractTable.getSelectedRow() : -1;
        if (row < 0 || row >= rules().sharedExtractRules().size()) return;
        ExtractRule rule = rules().sharedExtractRules().get(row);
        RuleEditorDialog.openForExtract(this, controller, contextStep(), rule, saved ->
                saveRules(replace(rules().sharedExtractRules(), rule.id(), saved, ExtractRule::id), rules().sharedInjectRules()));
    }

    private static <T> List<T> replace(List<T> rules, String id, T saved, java.util.function.Function<T, String> ids) {
        return rules.stream().map(rule -> ids.apply(rule).equals(id) ? saved : rule).toList();
    }

    void toggle(boolean extract, int row) {
        FlowRuleSet rules = rules();
        Object value = (extract ? extractModel : injectModel).getValueAt(row, 0);
        boolean enabled = Boolean.TRUE.equals(value);
        if (extract && row < rules.sharedExtractRules().size()) {
            List<ExtractRule> next = new ArrayList<>(rules.sharedExtractRules());
            ExtractRule rule = next.get(row);
            next.set(row, rule.copyAs(rule.id(), rule.name(), enabled));
            saveRules(next, rules.sharedInjectRules());
        } else if (!extract && row < rules.sharedInjectRules().size()) {
            List<InjectRule> next = new ArrayList<>(rules.sharedInjectRules());
            InjectRule rule = next.get(row);
            next.set(row, rule.copyAs(rule.id(), rule.name(), enabled));
            saveRules(rules.sharedExtractRules(), next);
        }
    }

    private void duplicate(boolean extract) {
        FlowRuleSet rules = rules();
        JTable table = extract ? extractTable : injectTable;
        int row = table.getSelectedRow();
        if (row < 0 || row >= (extract ? rules.sharedExtractRules() : rules.sharedInjectRules()).size()) return;
        if (extract) saveRules(RuleDuplicates.extract(rules.sharedExtractRules(), row), rules.sharedInjectRules());
        else saveRules(rules.sharedExtractRules(), RuleDuplicates.inject(rules.sharedInjectRules(), row));
    }

    void remove(boolean extract) {
        FlowRuleSet rules = rules();
        Set<Integer> rows = new LinkedHashSet<>();
        Arrays.stream((extract ? extractTable : injectTable).getSelectedRows()).forEach(rows::add);
        if (rows.isEmpty()) return;
        if (extract) {
            List<ExtractRule> kept = new ArrayList<>();
            for (int i = 0; i < rules.sharedExtractRules().size(); i++) if (!rows.contains(i)) kept.add(rules.sharedExtractRules().get(i));
            saveRules(kept, rules.sharedInjectRules());
        } else {
            List<InjectRule> kept = new ArrayList<>();
            for (int i = 0; i < rules.sharedInjectRules().size(); i++) if (!rows.contains(i)) kept.add(rules.sharedInjectRules().get(i));
            saveRules(rules.sharedExtractRules(), kept);
        }
    }

    private void copySelected(boolean extract) {
        FlowRuleSet rules = rules();
        int[] rows = (extract ? extractTable : injectTable).getSelectedRows();
        if (extract) transfer.copy(this, Arrays.stream(rows).filter(r -> r < rules.sharedExtractRules().size())
                .mapToObj(rules.sharedExtractRules()::get).toList(), List.of());
        else transfer.copy(this, List.of(), Arrays.stream(rows).filter(r -> r < rules.sharedInjectRules().size())
                .mapToObj(rules.sharedInjectRules()::get).toList());
    }

    /** Opens a step checklist for the selected rule: checked steps get the rule, unchecked ones skip it. */
    private void excludeSteps(boolean extract) {
        FlowDefinition flow = controller.activeFlow();
        JTable table = extract ? extractTable : injectTable;
        int row = table.getSelectedRowCount() == 1 ? table.getSelectedRow() : -1;
        if (flow == null || row < 0) return;
        String ruleId = extract ? flow.rules().sharedExtractRules().get(row).id() : flow.rules().sharedInjectRules().get(row).id();
        String ruleName = extract ? flow.rules().sharedExtractRules().get(row).name() : flow.rules().sharedInjectRules().get(row).name();
        ExcludeForm form = new ExcludeForm(flow, ruleName, flow.rules().excludedSteps(ruleId));
        if (!FormDialogs.showForm(this, form.panel, "Steps using '" + dev.nquangit.corestra.ui.component.ChooserPopup.clip(ruleName, 40) + "'")) return;
        controller.updateActiveFlowRules(rules().withExcludedSteps(ruleId, form.excluded()));
    }

    // -------------------------------------------------------------------------
    // Target rules
    // -------------------------------------------------------------------------

    private void addTarget() {
        FlowDefinition flow = controller.activeFlow();
        if (flow == null) return;
        TargetRule saved = TargetRuleForm.show(this, flow, null, null);
        if (saved == null) return;
        List<TargetRule> next = new ArrayList<>(rules().targetRules());
        next.add(saved);
        saveTargets(next);
    }

    private void editTarget() {
        FlowDefinition flow = controller.activeFlow();
        int row = targetTable.getSelectedRowCount() == 1 ? targetTable.getSelectedRow() : -1;
        if (flow == null || row < 0 || row >= rules().targetRules().size()) return;
        TargetRule existing = rules().targetRules().get(row);
        TargetRule saved = TargetRuleForm.show(this, flow, null, existing);
        if (saved != null) saveTargets(replace(rules().targetRules(), existing.id(), saved, TargetRule::id));
    }

    private void excludeTargetSteps() {
        FlowDefinition flow = controller.activeFlow();
        int row = targetTable.getSelectedRowCount() == 1 ? targetTable.getSelectedRow() : -1;
        if (flow == null || row < 0 || row >= flow.rules().targetRules().size()) return;
        TargetRule rule = flow.rules().targetRules().get(row);
        ExcludeForm form = new ExcludeForm(flow, rule.name(), flow.rules().excludedSteps(rule.id()));
        if (!FormDialogs.showForm(this, form.panel, "Steps using '"
                + dev.nquangit.corestra.ui.component.ChooserPopup.clip(rule.name(), 40) + "'")) return;
        controller.updateActiveFlowRules(rules().withExcludedSteps(rule.id(), form.excluded()));
    }

    private void duplicateTarget() {
        int row = targetTable.getSelectedRowCount() == 1 ? targetTable.getSelectedRow() : -1;
        List<TargetRule> targets = rules().targetRules();
        if (row < 0 || row >= targets.size()) return;
        TargetRule source = targets.get(row);
        TargetRule copy = new TargetRule(UUID.randomUUID().toString(),
                Duplicates.copyName(source.name(), targets.stream().map(TargetRule::name).toList()), source.enabled(),
                source.match(), source.connectTo(), source.pathFromUrl(), source.hostMode(), source.host(),
                source.sniMode(), source.sni());
        saveTargets(Duplicates.insertAfter(targets, row, copy));
    }

    private void moveTarget(int delta) {
        int row = targetTable.getSelectedRowCount() == 1 ? targetTable.getSelectedRow() : -1;
        List<TargetRule> next = new ArrayList<>(rules().targetRules());
        int destination = row + delta;
        if (row < 0 || destination < 0 || destination >= next.size()) return;
        TargetRule moved = next.remove(row);
        next.add(destination, moved);
        saveTargets(next);
        targetTable.setRowSelectionInterval(destination, destination);
    }

    private void removeTargets() {
        Set<Integer> rows = new LinkedHashSet<>();
        Arrays.stream(targetTable.getSelectedRows()).forEach(rows::add);
        if (rows.isEmpty()) return;
        List<TargetRule> kept = new ArrayList<>();
        for (int i = 0; i < rules().targetRules().size(); i++)
            if (!rows.contains(i)) kept.add(rules().targetRules().get(i));
        saveTargets(kept);
    }

    private void toggleTarget(int row) {
        List<TargetRule> next = new ArrayList<>(rules().targetRules());
        if (row < 0 || row >= next.size()) return;
        next.set(row, next.get(row).withEnabled(Boolean.TRUE.equals(targetModel.getValueAt(row, 0))));
        saveTargets(next);
    }

    private void saveTargets(List<TargetRule> targets) {
        controller.updateActiveFlowRules(rules().withTargetRules(targets));
    }

    private static String targetMatch(TargetRule rule) {
        if (rule.match().isBlank() || "*".equals(rule.match())) return "Any";
        return rule.match().startsWith("re:") ? "Regex: " + rule.match().substring(3) : rule.match();
    }

    private static String targetConnect(TargetRule rule) {
        return rule.connectTo().isBlank() ? "Captured origin" : rule.connectTo();
    }

    private static String targetHost(TargetRule rule) {
        return switch (rule.hostMode()) {
            case FOLLOW_CONNECT -> "Follow connect";
            case KEEP -> "Keep original";
            case CUSTOM -> rule.host();
        };
    }

    private static String targetSni(TargetRule rule) {
        return switch (rule.sniMode()) {
            case DEFAULT -> "Burp default";
            case FOLLOW_HOST -> "Same as Host";
            case CUSTOM -> rule.sni();
        };
    }

    /** Checklist of the flow's steps; unchecked = excluded. */
    static final class ExcludeForm {
        final JPanel panel = new JPanel(new BorderLayout(0, 6));
        final Map<String, JCheckBox> boxes = new LinkedHashMap<>();

        ExcludeForm(FlowDefinition flow, String ruleName, Set<String> excluded) {
            panel.add(new WrappedText("Rule '" + ruleName + "' applies to the checked steps; unchecked steps skip it.", 480),
                    BorderLayout.NORTH);
            JPanel list = new JPanel();
            list.setLayout(new BoxLayout(list, BoxLayout.Y_AXIS));
            for (int i = 0; i < flow.steps().size(); i++) {
                FlowStep step = flow.steps().get(i);
                JCheckBox box = new JCheckBox((i + 1) + ". " + FlowLabels.stepLabel(flow, step.id()), !excluded.contains(step.id()));
                boxes.put(step.id(), box);
                list.add(box);
            }
            if (flow.steps().isEmpty()) list.add(new JLabel("This flow has no steps yet."));
            JScrollPane scroll = new JScrollPane(list);
            scroll.setPreferredSize(new Dimension(480, Math.min(260, 12 + flow.steps().size() * 24)));
            panel.add(scroll, BorderLayout.CENTER);
        }

        List<String> excluded() {
            return boxes.entrySet().stream().filter(entry -> !entry.getValue().isSelected()).map(Map.Entry::getKey).toList();
        }
    }

    // -------------------------------------------------------------------------
    // Default variables
    // -------------------------------------------------------------------------

    private void addVariable() {
        if (controller.activeFlow() == null) return;
        LinkedHashMap<String, String> next = new LinkedHashMap<>(rules().defaultVariables());
        String key = "variable";
        for (int n = 2; next.containsKey(key); n++) key = "variable" + n;
        next.put(key, "");
        saveVariables(next);
        int row = variablesModel.getRowCount() - 1;
        if (row >= 0) {
            variablesTable.setRowSelectionInterval(row, row);
            variablesTable.editCellAt(row, 0);
        }
    }

    private void removeVariables() {
        int[] rows = variablesTable.getSelectedRows();
        if (rows.length == 0) return;
        LinkedHashMap<String, String> next = new LinkedHashMap<>(rules().defaultVariables());
        for (int row : rows) next.remove(cell(variablesModel, row, 0));
        saveVariables(next);
    }

    /** Saves the table as typed; blank keys are dropped, a repeated key keeps its first value. */
    void saveVariablesFromTable() {
        LinkedHashMap<String, String> next = new LinkedHashMap<>();
        boolean duplicate = false;
        for (int row = 0; row < variablesModel.getRowCount(); row++) {
            String key = cell(variablesModel, row, 0);
            if (key.isEmpty()) continue;
            if (next.containsKey(key)) { duplicate = true; continue; }
            next.put(key, Objects.toString(variablesModel.getValueAt(row, 1), ""));
        }
        if (duplicate) Toast.show(this, "Duplicate key ignored");
        saveVariables(next);
    }

    private void saveVariables(Map<String, String> variables) {
        FlowRuleSet current = rules();
        FlowRuleSet next = current.withDefaultVariables(variables);
        if (!next.equals(current)) controller.updateActiveFlowRules(next);
        else refresh();
    }

    // -------------------------------------------------------------------------
    // Builders
    // -------------------------------------------------------------------------

    private static String cell(DefaultTableModel model, int row, int column) {
        return Objects.toString(model.getValueAt(row, column), "").strip();
    }

    private static DefaultTableModel ruleModel(String[] columns) {
        return new DefaultTableModel(columns, 0) {
            @Override public boolean isCellEditable(int row, int column) { return column == 0; }
            @Override public Class<?> getColumnClass(int column) { return column == 0 ? Boolean.class : Object.class; }
        };
    }

    private static JTable table(DefaultTableModel model) {
        JTable table = new JTable(model);
        table.setSelectionMode(ListSelectionModel.MULTIPLE_INTERVAL_SELECTION);
        table.setFillsViewportHeight(true);
        table.getTableHeader().setReorderingAllowed(false);
        table.setPreferredScrollableViewportSize(new Dimension(0, 80));
        table.putClientProperty("terminateEditOnFocusLost", Boolean.TRUE);
        return table;
    }

    /** A header bar, a muted one-line help and the table. */
    private static JComponent page(TableHeaderBar bar, String help, JComponent table) {
        JPanel top = new JPanel(new BorderLayout(0, 2));
        top.setOpaque(false);
        top.add(bar, BorderLayout.NORTH);
        WrappedText text = new WrappedText(help, 640) {
            @Override public java.awt.Color getForeground() { return dev.nquangit.corestra.ui.component.UiPalette.muted(); }
        };
        top.add(text, BorderLayout.CENTER);
        JPanel page = new JPanel(new BorderLayout(0, 4));
        page.setBorder(BorderFactory.createEmptyBorder(4, 8, 6, 8));
        page.add(top, BorderLayout.NORTH);
        page.add(table, BorderLayout.CENTER);
        return page;
    }

    private void saveFlowSwitches() {
        FlowDefinition active = controller.activeFlow();
        if (refreshing || active == null) return;
        dev.nquangit.corestra.flow.FlowTriggerConfig old = active.triggerConfig();
        controller.updateFlow(new FlowDefinition(active.id(), active.name(), active.description(), flowEnabledBox.isSelected(),
                active.steps(), active.rules(), active.aggregation(), new dev.nquangit.corestra.flow.FlowTriggerConfig(
                old.prerequisiteStepIds(), old.prerequisiteFlowIds(), old.recoveryFlowId(), sessionHandlingBox.isSelected(),
                old.followUpHooks())));
    }
}
