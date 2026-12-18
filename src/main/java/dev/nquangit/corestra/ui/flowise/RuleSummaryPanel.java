package dev.nquangit.corestra.ui.flowise;

import dev.nquangit.corestra.ui.component.MessageDialogs;
import dev.nquangit.corestra.ui.component.EmptyHint;

import dev.nquangit.corestra.flow.FlowDefinition;
import dev.nquangit.corestra.flow.FlowStep;
import dev.nquangit.corestra.flow.rule.ExtractRule;
import dev.nquangit.corestra.flow.rule.InjectRule;
import dev.nquangit.corestra.http.inject.InjectionSuggestionService;
import dev.nquangit.corestra.intel.SuggestionConfidence;
import dev.nquangit.corestra.intel.flow.CorrelationApplier;
import dev.nquangit.corestra.intel.flow.CorrelationSuggestion;
import dev.nquangit.corestra.intel.flow.ValueCorrelationService;

import dev.nquangit.corestra.ui.component.FormDialogs;
import dev.nquangit.corestra.ui.component.MenuGroup;
import dev.nquangit.corestra.ui.component.RowActions;
import dev.nquangit.corestra.ui.component.StyledButton;
import dev.nquangit.corestra.ui.component.TableHeaderBar;
import dev.nquangit.corestra.ui.component.WrappedText;
import dev.nquangit.corestra.ui.access.AccessUiController;

import javax.swing.BorderFactory;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTable;
import javax.swing.ListSelectionModel;
import javax.swing.SwingConstants;
import javax.swing.table.DefaultTableModel;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * Displays the extract and inject rules for the currently selected {@link FlowStep}.
 *
 * <p>Each rule type is shown in its own table; a right-click menu adds, edits and removes rules.
 * Double-clicking a row (or Enter) opens the {@link RuleEditorDialog} for that rule. Rules are persisted
 * via the {@link FlowWorkspaceController} on every add, edit, or remove action.</p>
 *
 * <p>This class is not thread-safe. All mutations must occur on the Swing Event Dispatch Thread.</p>
 */
public final class RuleSummaryPanel extends JPanel {

    /** One column holding the rule itself; {@link RuleRowRenderer} draws it as a two-line row. */
    private static final String[] RULE_COLUMN = {"Rule"};

    private final FlowWorkspaceController controller;
    private final Supplier<Optional<dev.nquangit.corestra.http.extract.RegexSelection>> regexSelectionSupplier;
    private final AccessUiController accessController;
    private final Supplier<Optional<burp.api.montoya.http.message.responses.HttpResponse>> responseSupplier;

    final RuleTransfer transfer;
    private final WrappedText sharedNote = new WrappedText("", 640);
    private java.util.function.BooleanSupplier beforeBulkEdit = () -> true;
    private final DefaultTableModel extractModel;
    private final DefaultTableModel injectModel;
    private final JTable extractTable;
    private final JTable injectTable;
    final RuleDetailStrip extractDetail = new RuleDetailStrip();
    final RuleDetailStrip injectDetail = new RuleDetailStrip();
    private String shownStepId;

    /**
     * Creates a rule summary panel wired to the supplied controller.
     *
     * @param controller the workspace controller that owns flow and step state
     * @throws NullPointerException if {@code controller} is {@code null}
     */
    public RuleSummaryPanel(FlowWorkspaceController controller) {
        this(controller, Optional::empty, null);
    }

    /**
     * Creates a rule panel with access to the current native response-editor selection.
     *
     * @param controller workspace controller
     * @param regexSelectionSupplier response selection supplier
     */
    public RuleSummaryPanel(
            FlowWorkspaceController controller,
            Supplier<Optional<dev.nquangit.corestra.http.extract.RegexSelection>> regexSelectionSupplier) {
        this(controller, regexSelectionSupplier, null);
    }

    /** Creates a rule panel with Access Testing variable/profile integration. */
    public RuleSummaryPanel(
            FlowWorkspaceController controller,
            Supplier<Optional<dev.nquangit.corestra.http.extract.RegexSelection>> regexSelectionSupplier,
            AccessUiController accessController) {
        this(controller, regexSelectionSupplier, accessController, Optional::empty);
    }

    /** Creates a rule panel using the currently displayed response for optional extraction discovery. */
    public RuleSummaryPanel(FlowWorkspaceController controller,
            Supplier<Optional<dev.nquangit.corestra.http.extract.RegexSelection>> regexSelectionSupplier,
            AccessUiController accessController,
            Supplier<Optional<burp.api.montoya.http.message.responses.HttpResponse>> responseSupplier) {
        super(new BorderLayout());
        this.controller = Objects.requireNonNull(controller, "controller");
        this.regexSelectionSupplier = Objects.requireNonNull(regexSelectionSupplier, "regexSelectionSupplier");
        this.accessController = accessController;
        this.responseSupplier = Objects.requireNonNull(responseSupplier, "responseSupplier");
        this.transfer = new RuleTransfer(controller);

        extractModel = readOnlyModel(RULE_COLUMN);
        injectModel  = readOnlyModel(RULE_COLUMN);
        extractTable = buildTable(extractModel);
        injectTable  = buildTable(injectModel);
        installToggle(extractTable, true);
        installToggle(injectTable, false);
        extractTable.getSelectionModel().addListSelectionListener(event -> { if (!event.getValueIsAdjusting()) showDetail(true); });
        injectTable.getSelectionModel().addListSelectionListener(event -> { if (!event.getValueIsAdjusting()) showDetail(false); });
        extractDetail.afterToggle = injectDetail::applyCollapsed;
        injectDetail.afterToggle = extractDetail::applyCollapsed;

        RowActions extractRows = RowActions.on(extractTable).add("Add extract rule", this::addExtractRule).edit(this::editSelectedExtractRule)
                .copy("Copy placeholder", row -> extractRuleAt(row).map(ExtractRule::targetVariableName)
                        .filter(name -> !name.isBlank()).map(name -> "{{" + name + "}}").orElse(null))
                .copyValue("Copy selector", row -> extractRuleAt(row).map(ExtractRule::sourceSelector).orElse(""))
                .item("Enable / disable", () -> toggleSelected(true))
                .item("Copy rule(s) to clipboard", dev.nquangit.corestra.actions.HotkeyAction.COPY_RULES, () -> copySelectedRules(true)).group(MenuGroup.CLIPBOARD)
                .add("Paste rules", dev.nquangit.corestra.actions.HotkeyAction.PASTE_RULES, () -> pasteRules(true)).group(MenuGroup.CLIPBOARD)
                .item("Copy rule(s) to steps…", () -> copySelectedToSteps(true)).group(MenuGroup.CLIPBOARD)
                .item("Duplicate", () -> duplicateSelected(extractTable, true))
                .add("Auto-extract from response…", this::suggestExtractRules).group(MenuGroup.SUGGEST)
                .remove(this::removeSelectedExtractRule)
                .clearAll("extract rules", this::clearAllExtractRules).install();
        RowActions injectRows = RowActions.on(injectTable).add("Add inject rule", this::addInjectRule).edit(this::editSelectedInjectRule)
                .item("Enable / disable", () -> toggleSelected(false))
                .item("Copy rule(s) to clipboard", dev.nquangit.corestra.actions.HotkeyAction.COPY_RULES, () -> copySelectedRules(false)).group(MenuGroup.CLIPBOARD)
                .add("Paste rules", dev.nquangit.corestra.actions.HotkeyAction.PASTE_RULES, () -> pasteRules(false)).group(MenuGroup.CLIPBOARD)
                .item("Copy rule(s) to steps…", () -> copySelectedToSteps(false)).group(MenuGroup.CLIPBOARD)
                .item("Duplicate", () -> duplicateSelected(injectTable, false))
                .add("Suggest from earlier steps…", this::suggestInjectRules).group(MenuGroup.SUGGEST)
                .remove(this::removeSelectedInjectRule)
                .clearAll("inject rules", this::clearAllInjectRules).install();

        JPanel extractSection = buildSection(extractRows.headerBar("Extract rules"), true, extractTable, this::addExtractRule, this::suggestExtractRules,
                "No extract rules.", extractDetail);
        JPanel injectSection = buildSection(injectRows.headerBar("Inject rules"), false, injectTable, this::addInjectRule, this::suggestInjectRules,
                "No inject rules.", injectDetail);

        // Equal preferred widths → resetToPreferredSizes() places divider at available/2.
        // resizeWeight(0.5) keeps it 50/50 when the outer layout redistributes space.
        Dimension equalPref = new Dimension(100, 100);
        extractSection.setPreferredSize(equalPref);
        injectSection.setPreferredSize(equalPref);

        JSplitPane splitPane = new JSplitPane(
                JSplitPane.HORIZONTAL_SPLIT, extractSection, injectSection);
        splitPane.setResizeWeight(0.5);
        splitPane.setDividerSize(4);
        splitPane.setBorder(BorderFactory.createEmptyBorder());

        add(splitPane, BorderLayout.CENTER);
        sharedNote.setName("sharedRulesNote");
        sharedNote.setBorder(BorderFactory.createEmptyBorder(2, 8, 4, 8));
        add(sharedNote, BorderLayout.SOUTH);

        controller.addFlowChangeListener(this::refresh);
        refresh();
    }

    // -------------------------------------------------------------------------
    // Internal builders
    // -------------------------------------------------------------------------

    private Optional<ExtractRule> extractRuleAt(int row) {
        return row >= 0 && row < extractModel.getRowCount() && extractModel.getValueAt(row, 0) instanceof ExtractRule rule
                ? Optional.of(rule) : Optional.empty();
    }

    // ---- Highlight view links (kept together and self-contained) ----------------------------------------------

    /** Receives the ids of the rules selected in both tables whenever the selection settles. */
    public void addRuleSelectionListener(java.util.function.Consumer<java.util.Set<String>> listener) {
        javax.swing.event.ListSelectionListener fire = event -> {
            if (event.getValueIsAdjusting()) return;
            java.util.Set<String> ids = new java.util.LinkedHashSet<>();
            for (JTable table : new JTable[] {extractTable, injectTable}) {
                for (int row : table.getSelectedRows()) {
                    String id = ruleIdAt(table, row);
                    if (id != null) ids.add(id);
                }
            }
            listener.accept(ids);
        };
        extractTable.getSelectionModel().addListSelectionListener(fire);
        injectTable.getSelectionModel().addListSelectionListener(fire);
    }

    /** Receives the id of the rule row under the mouse, or null when the mouse leaves the rows. */
    public void addRuleHoverListener(java.util.function.Consumer<String> listener) {
        for (JTable table : new JTable[] {extractTable, injectTable}) {
            java.awt.event.MouseAdapter hover = new java.awt.event.MouseAdapter() {
                @Override public void mouseMoved(java.awt.event.MouseEvent event) {
                    listener.accept(ruleIdAt(table, table.rowAtPoint(event.getPoint())));
                }

                @Override public void mouseExited(java.awt.event.MouseEvent event) {
                    listener.accept(null);
                }
            };
            table.addMouseMotionListener(hover);
            table.addMouseListener(hover);
        }
    }

    /** Selects and reveals the step rule with this id; false when it is not a row here (e.g. a shared flow rule). */
    public boolean selectRule(String ruleId) {
        for (JTable table : new JTable[] {extractTable, injectTable}) {
            for (int row = 0; row < table.getRowCount(); row++) {
                if (Objects.equals(ruleId, ruleIdAt(table, row))) {
                    (table == extractTable ? injectTable : extractTable).clearSelection();
                    table.setRowSelectionInterval(row, row);
                    table.scrollRectToVisible(table.getCellRect(row, 0, true));
                    table.requestFocusInWindow();
                    return true;
                }
            }
        }
        return false;
    }

    private static String ruleIdAt(JTable table, int row) {
        if (row < 0 || row >= table.getRowCount()) return null;
        Object value = table.getValueAt(row, 0);
        return value instanceof ExtractRule extract ? extract.id() : value instanceof InjectRule inject ? inject.id() : null;
    }

    private static DefaultTableModel readOnlyModel(String[] columns) {
        return new DefaultTableModel(columns, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };
    }

    private static JTable buildTable(DefaultTableModel model) {
        JTable table = new JTable(model);
        RuleRowRenderer renderer = new RuleRowRenderer();
        table.setDefaultRenderer(Object.class, renderer);
        table.setSelectionMode(ListSelectionModel.MULTIPLE_INTERVAL_SELECTION);
        table.setFillsViewportHeight(true);
        table.setTableHeader(null);
        table.setShowGrid(false);
        table.setIntercellSpacing(new Dimension(0, 1));
        table.setRowHeight(renderer.rowHeight(table));
        table.setPreferredScrollableViewportSize(new java.awt.Dimension(0, 80));
        return table;
    }

    /** Clicking the leading check box toggles that rule; Space toggles the selected rules. */
    private void installToggle(JTable table, boolean extract) {
        table.addMouseListener(new java.awt.event.MouseAdapter() {
            @Override public void mousePressed(java.awt.event.MouseEvent event) {
                int row = table.rowAtPoint(event.getPoint());
                if (row < 0 || !javax.swing.SwingUtilities.isLeftMouseButton(event) || event.getClickCount() != 1
                        || event.getX() > RuleRowRenderer.CHECK_WIDTH) return;
                toggle(extract, new int[]{row});
                event.consume();
            }
        });
        table.getInputMap(JComponent.WHEN_FOCUSED).put(javax.swing.KeyStroke.getKeyStroke("SPACE"), "corestra.toggleRule");
        table.getActionMap().put("corestra.toggleRule", new javax.swing.AbstractAction() {
            @Override public void actionPerformed(java.awt.event.ActionEvent event) {
                toggleSelected(extract);
            }
        });
    }

    void toggleSelected(boolean extract) {
        toggle(extract, (extract ? extractTable : injectTable).getSelectedRows());
    }

    /** Flips the enabled flag of {@code rows} (all to the opposite of the first) through the same immutable save as the editor. */
    void toggle(boolean extract, int[] rows) {
        FlowStep step = controller.selectedStep();
        List<?> rules = step == null ? List.of() : extract ? step.extractRules() : step.injectRules();
        if (rows.length == 0 || rows[0] >= rules.size()) return;
        boolean enable = !(extract ? step.extractRules().get(rows[0]).enabled() : step.injectRules().get(rows[0]).enabled());
        if (extract) {
            List<ExtractRule> next = new ArrayList<>(step.extractRules());
            for (int row : rows) if (row < next.size()) next.set(row, next.get(row).copyAs(next.get(row).id(), next.get(row).name(), enable));
            saveStep(withExtractRules(step, next));
        } else {
            List<InjectRule> next = new ArrayList<>(step.injectRules());
            for (int row : rows) if (row < next.size()) next.set(row, next.get(row).copyAs(next.get(row).id(), next.get(row).name(), enable));
            saveStep(withInjectRules(step, next));
        }
    }

    private void showDetail(boolean extract) {
        JTable table = extract ? extractTable : injectTable;
        RuleDetailStrip strip = extract ? extractDetail : injectDetail;
        int count = table.getSelectedRowCount();
        Object rule = count == 1 && table.getSelectedRow() < table.getRowCount() ? table.getValueAt(table.getSelectedRow(), 0) : null;
        if (rule instanceof ExtractRule extractRule) strip.show(RuleRowText.details(extractRule));
        else if (rule instanceof InjectRule injectRule) strip.show(RuleRowText.details(injectRule));
        else strip.showHint(count > 1 ? count + " rules selected." : "Select a rule to see all of its fields.");
    }

    private static JPanel buildSection(TableHeaderBar header, boolean extract, JTable table, Runnable onAdd, Runnable onSuggest,
                                       String emptyHint, RuleDetailStrip detail) {
        JPanel section = new JPanel(new BorderLayout(0, 2));
        section.setBorder(BorderFactory.createEmptyBorder(2, 6, 4, 6));
        header.setToolTipText("Right-click or ⋯ to add, edit, copy or remove; double-click or Enter edits; Delete removes; "
                + "Ctrl+Alt+C copies the selected rules, Ctrl+V pastes rules");
        StyledButton suggestBtn = StyledButton.neutral(extract ? "Auto extract" : "Suggest");
        suggestBtn.setToolTipText(extract ? "Analyze the displayed response and choose fields to extract; no request is sent"
                : "Suggest extract/inject rules by matching values captured from earlier steps, and by extractor names");
        suggestBtn.addActionListener(event -> onSuggest.run());
        header.addTrailing(suggestBtn);
        section.add(header, BorderLayout.NORTH);
        section.add(EmptyHint.wrap(table, emptyHint,
                EmptyHint.action(extract ? "+ Add extract rule" : "+ Add inject rule", onAdd),
                EmptyHint.action(extract ? "Auto extract" : "Suggest", onSuggest)), BorderLayout.CENTER);
        section.add(detail, BorderLayout.SOUTH);
        return section;
    }

    // -------------------------------------------------------------------------
    // Refresh
    // -------------------------------------------------------------------------

    private void refresh() {
        FlowStep step = controller.selectedStep();
        // Saves (toggle, edit) rebuild the rows: keep the selection while the same step is shown.
        boolean sameStep = step != null && step.id().equals(shownStepId);
        int[] extractSelection = sameStep ? extractTable.getSelectedRows() : new int[0];
        int[] injectSelection = sameStep ? injectTable.getSelectedRows() : new int[0];
        shownStepId = step == null ? null : step.id();
        extractModel.setRowCount(0);
        injectModel.setRowCount(0);

        String note = step == null || controller.activeFlow() == null ? "" : sharedRulesNote(controller.activeFlow(), step);
        sharedNote.setText(note);
        sharedNote.setVisible(!note.isEmpty());
        if (step != null) {
            step.extractRules().forEach(rule -> extractModel.addRow(new Object[]{rule}));
            step.injectRules().forEach(rule -> injectModel.addRow(new Object[]{rule}));
        }
        reselect(extractTable, extractSelection);
        reselect(injectTable, injectSelection);
        showDetail(true);
        showDetail(false);
    }

    private static void reselect(JTable table, int[] rows) {
        for (int row : rows) if (row < table.getRowCount()) table.addRowSelectionInterval(row, row);
    }

    /** Read-only summary of the Flow settings rules that apply to {@code step}; empty when none do. */
    static String sharedRulesNote(FlowDefinition flow, FlowStep step) {
        FlowStep effective = dev.nquangit.corestra.flow.FlowStepEffective.of(flow, step);
        List<String> inject = effective.injectRules().stream().filter(rule -> !step.injectRules().contains(rule))
                .map(rule -> rule.name() + " (" + RuleRowText.targetText(rule) + ")")
                .toList();
        List<String> extract = effective.extractRules().stream().filter(rule -> !step.extractRules().contains(rule))
                .map(rule -> rule.name() + " → " + rule.targetVariableName()).toList();
        if (inject.isEmpty() && extract.isEmpty()) return "";
        return "⚙ Flow settings also apply — "
                + (inject.isEmpty() ? "" : "inject: " + String.join(", ", inject))
                + (inject.isEmpty() || extract.isEmpty() ? "" : " · ")
                + (extract.isEmpty() ? "" : "extract: " + String.join(", ", extract));
    }

    /** How an inject rule's value reads in rule tables. */
    static String valueText(InjectRule rule) {
        if (rule.target() == InjectRule.Target.REQUEST_AWS_SIGV4)
            return dev.nquangit.corestra.ui.component.AwsSigV4Form.displaySummary(rule.staticValue());
        if (rule.target() == InjectRule.Target.REQUEST_REMOVE_HEADER) return "(removes header)";
        if (rule.valueSourceType() == InjectRule.ValueSourceType.INTERACTIVE) return "Interactive input";
        return rule.valueSourceType() != InjectRule.ValueSourceType.VARIABLE
                ? "\"" + rule.staticValue() + "\"" : "$" + rule.valueSourceKey();
    }

    // -------------------------------------------------------------------------
    // Copy / paste
    // -------------------------------------------------------------------------
    /** Hook run before paste and "Copy rules to steps…"; returning false aborts (Manual Testing saves its editor first). */
    public void setBeforeBulkEdit(java.util.function.BooleanSupplier hook) {
        beforeBulkEdit = Objects.requireNonNull(hook, "hook");
    }

    private <T> List<T> selected(JTable table, List<T> rules) {
        return java.util.Arrays.stream(table.getSelectedRows()).filter(row -> row < rules.size()).mapToObj(rules::get).toList();
    }

    void copySelectedRules(boolean extract) {
        FlowStep step = controller.selectedStep();
        if (step == null) return;
        transfer.copy(this, extract ? selected(extractTable, step.extractRules()) : List.of(),
                extract ? List.of() : selected(injectTable, step.injectRules()));
    }

    void pasteRules(boolean extract) {
        FlowStep step = controller.selectedStep();
        if (step == null || !beforeBulkEdit.getAsBoolean()) return;
        transfer.paste(this, step.id(), extract, !extract);
    }

    private void copySelectedToSteps(boolean extract) {
        FlowStep step = controller.selectedStep();
        if (step == null || !beforeBulkEdit.getAsBoolean()) return;
        step = controller.selectedStep();
        transfer.openCopyToSteps(this, step, extract ? selected(extractTable, step.extractRules()) : List.of(),
                extract ? List.of() : selected(injectTable, step.injectRules()));
    }

    /** Selects the given rows of the extract (or inject) table; for tests. */
    void selectRows(boolean extract, int first, int last) {
        (extract ? extractTable : injectTable).setRowSelectionInterval(first, last);
    }
    // -------------------------------------------------------------------------
    // Extract rule actions
    // -------------------------------------------------------------------------

    private void addExtractRule() {
        FlowStep step = controller.selectedStep();
        if (step == null) return;

        RuleEditorDialog.openForExtract(this, controller, step, null, regexSelectionSupplier.get(), responseSupplier, saved -> {
            FlowStep updated = withExtractRules(step, appendRule(step.extractRules(), saved));
            saveStep(updated);
        });
    }

    private void editSelectedExtractRule() {
        FlowStep step = controller.selectedStep();
        int row = extractTable.getSelectedRowCount() == 1 ? extractTable.getSelectedRow() : -1;
        if (step == null || row < 0) return;

        ExtractRule rule = step.extractRules().get(row);
        RuleEditorDialog.openForExtract(this, controller, step, rule, regexSelectionSupplier.get(), responseSupplier, saved -> {
            List<ExtractRule> updated = replaceAt(step.extractRules(), row, saved);
            saveStep(withExtractRules(step, updated));
        });
    }

    void clearAllExtractRules() {
        FlowStep step = controller.selectedStep();
        if (step == null || step.extractRules().isEmpty()) return;
        saveStep(withExtractRules(step, List.of()));
    }

    private void duplicateSelected(JTable table, boolean extract) {
        FlowStep step = controller.selectedStep();
        int row = table.getSelectedRow();
        if (step == null || row < 0 || row >= (extract ? step.extractRules() : step.injectRules()).size()) return;
        saveStep(extract
                ? withExtractRules(step, RuleDuplicates.extract(step.extractRules(), row))
                : withInjectRules(step, RuleDuplicates.inject(step.injectRules(), row)));
        if (row + 1 < table.getRowCount()) table.setRowSelectionInterval(row + 1, row + 1);
    }

    private void removeSelectedExtractRule() {
        FlowStep step = controller.selectedStep();
        if (step == null || extractTable.getSelectedRowCount() == 0) return;

        List<ExtractRule> updated = removeRows(step.extractRules(), extractTable.getSelectedRows());
        saveStep(withExtractRules(step, updated));
    }

    // -------------------------------------------------------------------------
    // Inject rule actions
    // -------------------------------------------------------------------------

    private void addInjectRule() {
        FlowStep step = controller.selectedStep();
        if (step == null) return;

        RuleEditorDialog.openForInject(this, controller, step, null, accessController, saved -> {
            FlowStep updated = withInjectRules(step, appendRule(step.injectRules(), saved));
            saveStep(updated);
        });
    }

    private void editSelectedInjectRule() {
        FlowStep step = controller.selectedStep();
        int row = injectTable.getSelectedRowCount() == 1 ? injectTable.getSelectedRow() : -1;
        if (step == null || row < 0) return;

        InjectRule rule = step.injectRules().get(row);
        RuleEditorDialog.openForInject(this, controller, step, rule, accessController, saved -> {
            List<InjectRule> updated = replaceAt(step.injectRules(), row, saved);
            saveStep(withInjectRules(step, updated));
        });
    }

    void clearAllInjectRules() {
        FlowStep step = controller.selectedStep();
        if (step == null || step.injectRules().isEmpty()) return;
        saveStep(withInjectRules(step, List.of()));
    }

    private void removeSelectedInjectRule() {
        FlowStep step = controller.selectedStep();
        if (step == null || injectTable.getSelectedRowCount() == 0) return;

        List<InjectRule> updated = removeRows(step.injectRules(), injectTable.getSelectedRows());
        saveStep(withInjectRules(step, updated));
    }

    private void suggestInjectRules() {
        FlowDefinition flow = controller.activeFlow();
        FlowStep step = controller.selectedStep();
        if (flow == null || step == null) return;
        // Read profiles on the EDT; the worker only sees this immutable copy.
        java.util.Map<String, String> stored = new InjectionVariableCatalog(accessController).storedValues();
        // Analysis parses captured responses of every earlier step; keep it off the EDT.
        new javax.swing.SwingWorker<List<SuggestionEntry>, Void>() {
            @Override
            protected List<SuggestionEntry> doInBackground() {
                return suggestionEntries(flow, step, stored);
            }

            @Override
            protected void done() {
                try {
                    showSuggestions(flow.id(), step.id(), get());
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                } catch (java.util.concurrent.ExecutionException exception) {
                    MessageDialogs.showMessageDialog(RuleSummaryPanel.this,
                            "Suggestion analysis failed: " + exception.getCause().getMessage(),
                            "Injection suggestions", JOptionPane.ERROR_MESSAGE);
                }
            }
        }.execute();
    }

    private void showSuggestions(String flowId, String stepId, List<SuggestionEntry> entries) {
        if (entries.isEmpty()) {
            MessageDialogs.showMessageDialog(this,
                    "No new correlations were found. Suggestions need an earlier enabled step whose captured "
                            + "response (or extractor) produces a value that this request sends literally, "
                            + "or a request field named like an earlier extractor variable or a stored "
                            + "credentials/auth/data key (or holding its stored value).",
                    "Injection suggestions", JOptionPane.INFORMATION_MESSAGE);
            return;
        }

        // Checkbox rows (click to toggle), like Auto extract: no Ctrl-click multi-selection.
        boolean[] checked = new boolean[entries.size()];
        for (int i = 0; i < entries.size(); i++) checked[i] = entries.get(i).preselected();
        JList<SuggestionEntry> list = new JList<>(entries.toArray(SuggestionEntry[]::new));
        list.setSelectionMode(javax.swing.ListSelectionModel.SINGLE_SELECTION);
        list.setCellRenderer((values, value, index, selected, focus) -> {
            // Measure at the visible width: rows measured wider than shown were cut off (long tokens).
            int width = values.getParent() instanceof javax.swing.JViewport viewport && viewport.getWidth() > 0
                    ? viewport.getWidth() : 700;
            javax.swing.JCheckBox box = new javax.swing.JCheckBox();
            box.setSelected(checked[index]);
            box.setOpaque(false);
            WrappedText label = new WrappedText(value.label(), Math.max(100, width - box.getPreferredSize().width - 8));
            label.setOpaque(false);
            label.setForeground(values.getForeground());
            JPanel boxColumn = new JPanel(new BorderLayout());
            boxColumn.setOpaque(false);
            boxColumn.add(box, BorderLayout.NORTH);
            JPanel row = new JPanel(new BorderLayout(4, 0));
            row.setBorder(BorderFactory.createEmptyBorder(3, 2, 3, 4));
            row.setToolTipText(value.tooltip());
            row.setBackground(values.getBackground());
            row.add(boxColumn, BorderLayout.WEST);
            row.add(label, BorderLayout.CENTER);
            return row;
        });
        list.addMouseListener(new java.awt.event.MouseAdapter() {
            @Override public void mousePressed(java.awt.event.MouseEvent event) {
                int index = list.locationToIndex(event.getPoint());
                java.awt.Rectangle cell = index < 0 ? null : list.getCellBounds(index, index);
                if (cell == null || !cell.contains(event.getPoint())) return;
                checked[index] = !checked[index];
                list.repaint(cell);
            }
        });
        JPanel content = new JPanel(new BorderLayout(0, 6));
        JLabel hint = new JLabel("Tick the correlations to apply. New extractors are added to their producer step.");
        hint.setToolTipText("Matched by value against earlier steps' captured responses and by name. "
                + "LOW items (values that also appear in an earlier request) are not pre-selected.");
        content.add(hint, BorderLayout.NORTH);
        JScrollPane scroll = new JScrollPane(list, JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED,
                JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        scroll.setPreferredSize(new Dimension(720, Math.min(420, 40 + entries.size() * 48)));
        scroll.getViewport().addComponentListener(new java.awt.event.ComponentAdapter() {
            @Override public void componentResized(java.awt.event.ComponentEvent e) {
                list.setFixedCellHeight(10); // JList caches row heights; toggling forces a re-measure at the new width
                list.setFixedCellHeight(-1);
            }
        });
        content.add(scroll, BorderLayout.CENTER);
        List<SuggestionEntry> chosen = new ArrayList<>();
        if (!FormDialogs.showForm(this, content, "Review injection suggestions")) return;
        for (int i = 0; i < entries.size(); i++) if (checked[i]) chosen.add(entries.get(i));
        if (chosen.isEmpty()) return;

        // Apply to the flow as it is now: the user may have edited it while the analysis ran.
        FlowDefinition flow = controller.activeFlow();
        FlowStep step = flow == null ? null : flow.steps().stream()
                .filter(candidate -> candidate.id().equals(stepId)).findFirst().orElse(null);
        if (flow == null || step == null || !flow.id().equals(flowId)) {
            MessageDialogs.showMessageDialog(this, "The flow or step changed; run Suggest again.",
                    "Injection suggestions", JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        List<InjectRule> byName = new ArrayList<>(step.injectRules());
        List<CorrelationSuggestion> byValue = new ArrayList<>();
        for (SuggestionEntry entry : chosen) {
            if (entry.byName() != null) byName.add(entry.byName().rule());
            if (entry.byValue() != null) byValue.add(entry.byValue());
        }
        FlowStep withNameRules = step.withInjectRules(byName);
        List<FlowStep> steps = new ArrayList<>(flow.steps());
        steps.replaceAll(candidate -> candidate.id().equals(step.id()) ? withNameRules : candidate);
        FlowDefinition base = new FlowDefinition(flow.id(), flow.name(), flow.description(), flow.enabled(),
                steps, flow.rules(), flow.aggregation(), flow.triggerConfig());
        try {
            FlowDefinition updated = new CorrelationApplier().apply(base, step.id(), byValue);
            controller.updateFlow(updated);
            updated.steps().stream().filter(candidate -> candidate.id().equals(step.id())).findFirst()
                    .ifPresent(controller::setSelectedStep);
        } catch (IllegalArgumentException exception) {
            MessageDialogs.showMessageDialog(this, exception.getMessage(), "Injection suggestions",
                    JOptionPane.ERROR_MESSAGE);
        }
    }

    /**
     * Combines value-based correlations with name-based suggestions; a name match wins when both
     * target the same request slot, so no slot is injected twice.
     */
    static List<SuggestionEntry> suggestionEntries(FlowDefinition flow, FlowStep step) {
        return suggestionEntries(flow, step, java.util.Map.of());
    }

    static List<SuggestionEntry> suggestionEntries(FlowDefinition flow, FlowStep step,
                                                   java.util.Map<String, String> storedValues) {
        List<SuggestionEntry> entries = new ArrayList<>();
        java.util.Set<String> slots = new java.util.HashSet<>();
        for (InjectionSuggestionService.Suggestion suggestion
                : new InjectionSuggestionService().suggest(flow, step, storedValues)) {
            if (!slots.add(slot(suggestion.rule()))) continue;
            boolean stored = storedValues.containsKey(suggestion.rule().valueSourceKey());
            entries.add(new SuggestionEntry((stored ? "[STORED] " : "[NAME] ") + suggestion.displayLabel(),
                    stored ? "Request field " + (suggestion.sourceRuleName().startsWith("value") ? "value equals" : "name equals the last segment of")
                            + " stored variable {{" + suggestion.rule().valueSourceKey() + "}}"
                            : "Request field name equals an earlier extractor variable",
                    true, suggestion, null));
        }
        for (CorrelationSuggestion suggestion : new ValueCorrelationService().suggest(flow, step)) {
            if (!slots.add(slot(suggestion.injectRule()))) continue;
            entries.add(new SuggestionEntry(suggestion.displayLabel(), suggestion.reason(),
                    suggestion.confidence() != SuggestionConfidence.LOW, null, suggestion));
        }
        return entries;
    }

    private static String slot(InjectRule rule) {
        String selector = rule.target() == InjectRule.Target.REQUEST_HEADER
                ? rule.targetSelector().toLowerCase(java.util.Locale.ROOT)
                : rule.targetSelector();
        return rule.target() + "\u0000" + selector;
    }

    /** One reviewable suggestion row: either a name-based rule or a value correlation. */
    record SuggestionEntry(
            String label,
            String tooltip,
            boolean preselected,
            InjectionSuggestionService.Suggestion byName,
            CorrelationSuggestion byValue) {
    }

    // -------------------------------------------------------------------------
    // Helpers
    // -------------------------------------------------------------------------

    private void saveStep(FlowStep updatedStep) {
        FlowDefinition active = controller.activeFlow();
        if (active == null) return;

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

    private static FlowStep withExtractRules(FlowStep step, List<ExtractRule> rules) {
        return step.withExtractRules(rules);
    }

    private static FlowStep withInjectRules(FlowStep step, List<InjectRule> rules) {
        return step.withInjectRules(rules);
    }

    private static <T> List<T> appendRule(List<T> existing, T added) {
        List<T> result = new ArrayList<>(existing);
        result.add(added);
        return result;
    }

    private static <T> List<T> replaceAt(List<T> existing, int index, T replacement) {
        List<T> result = new ArrayList<>(existing);
        result.set(index, replacement);
        return result;
    }

    private static <T> List<T> removeRows(List<T> existing, int[] rows) {
        java.util.Set<Integer> drop = java.util.Arrays.stream(rows).boxed().collect(java.util.stream.Collectors.toSet());
        List<T> result = new ArrayList<>();
        for (int i = 0; i < existing.size(); i++) if (!drop.contains(i)) result.add(existing.get(i));
        return result;
    }
    private void suggestExtractRules() {
        FlowDefinition flow = controller.activeFlow(); FlowStep step = controller.selectedStep();
        if (flow == null || step == null) return;
        var snapshot = responseSupplier.get();
        if (snapshot.isEmpty()) {
            MessageDialogs.showMessageDialog(this, "No response is displayed for this request. Capture or run it first.", "Auto extract", JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        var message = snapshot.get();
        ResponseExtractionDialog.open(this, () -> ResponseExtractionDialog.snapshot(message).orElseThrow(), step.extractRules(), selected -> {
            FlowDefinition current = controller.flows().stream().filter(f -> f.id().equals(flow.id())).findFirst()
                    .orElseThrow(() -> new IllegalArgumentException("The source flow no longer exists"));
            FlowStep currentStep = current.steps().stream().filter(s -> s.id().equals(step.id())).findFirst()
                    .orElseThrow(() -> new IllegalArgumentException("The source request no longer exists"));
            var rules = new dev.nquangit.corestra.http.extract.ResponseExtractionSuggestionService().merge(currentStep.extractRules(), selected);
            FlowStep updated = currentStep.withExtractRules(rules);
            controller.updateFlow(new FlowDefinition(current.id(), current.name(), current.description(), current.enabled(),
                    current.steps().stream().map(s -> s.id().equals(updated.id()) ? updated : s).toList(), current.rules(), current.aggregation(), current.triggerConfig()));
        });
    }
}
