package dev.nquangit.corestra.ui.flowise.highlight;

import burp.api.montoya.http.message.HttpMessage;
import burp.api.montoya.ui.editor.HttpRequestEditor;
import burp.api.montoya.ui.editor.HttpResponseEditor;
import dev.nquangit.corestra.actions.HotkeyAction;
import dev.nquangit.corestra.actions.Hotkeys;
import dev.nquangit.corestra.diagnostics.CorestraLog;
import dev.nquangit.corestra.flow.FlowDefinition;
import dev.nquangit.corestra.flow.FlowStep;
import dev.nquangit.corestra.http.extract.HttpMessageSnapshot;
import dev.nquangit.corestra.intel.RawHttpMessages;
import dev.nquangit.corestra.ui.component.HotkeyBinder;
import dev.nquangit.corestra.ui.component.SegmentedControl;
import dev.nquangit.corestra.ui.component.Toast;
import dev.nquangit.corestra.ui.flowise.FlowWorkspaceController;
import dev.nquangit.corestra.ui.flowise.RuleSummaryPanel;
import dev.nquangit.corestra.ui.flowise.highlight.HighlightView.Model;
import dev.nquangit.corestra.ui.flowise.highlight.RuleHighlighter.Span;

import javax.swing.AbstractAction;
import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.SwingWorker;
import java.awt.CardLayout;
import java.awt.Component;
import java.awt.Font;
import java.awt.event.ActionEvent;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ExecutionException;
import java.util.function.Supplier;

/**
 * The Flowise "Highlight" mode of the request/response editors: a {@code Editor | ◉ Highlight} switch next to the
 * view combos, a {@link HighlightView} card over each Burp editor, off-EDT computation cached per
 * (flow version, step, message hash), the on/off state remembered per flow, and two-way links to the rule tables.
 * It always shows what the Burp editors show, so it follows Template / Last sent / Saved / Last run.
 */
public final class HighlightPane {
    private static final String EDITOR = "editor";
    private static final String HIGHLIGHT = "highlight";
    private static final String TOGGLE_ACTION = "corestraToggleHighlight";
    private static final int CACHE_SIZE = 12;

    private final FlowWorkspaceController controller;
    private final HttpRequestEditor requestEditor;
    private final HttpResponseEditor responseEditor;
    private final HighlightView requestView;
    private final HighlightView responseView;
    private final JPanel requestCards = new JPanel(new CardLayout());
    private final JPanel responseCards = new JPanel(new CardLayout());
    private final SegmentedControl<Boolean> toggle = new SegmentedControl<>();
    private final Map<String, Boolean> onByFlow = new HashMap<>();
    private final Map<Key, Models> cache = new LinkedHashMap<>(16, 0.75f, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<Key, Models> eldest) { return size() > CACHE_SIZE; }
    };
    private String shownFlowId;
    private Key shownKey;
    private int generation;

    /** Both sides' models. */
    private record Models(Model request, Model response) { }

    /** Cache key: the flow version (by identity: flows are immutable and replaced on every edit), step and messages. */
    private record Key(FlowDefinition flow, String stepId, int requestHash, int requestLength, int responseHash,
                       int responseLength) {
        @Override public boolean equals(Object other) {
            return other instanceof Key key && key.flow == flow && key.stepId.equals(stepId)
                    && key.requestHash == requestHash && key.requestLength == requestLength
                    && key.responseHash == responseHash && key.responseLength == responseLength;
        }

        @Override public int hashCode() {
            return Objects.hash(System.identityHashCode(flow), stepId, requestHash, requestLength, responseHash, responseLength);
        }
    }

    public HighlightPane(FlowWorkspaceController controller, HttpRequestEditor requestEditor,
                         HttpResponseEditor responseEditor, Supplier<Font> editorFont) {
        this.controller = Objects.requireNonNull(controller, "controller");
        this.requestEditor = Objects.requireNonNull(requestEditor, "requestEditor");
        this.responseEditor = Objects.requireNonNull(responseEditor, "responseEditor");
        requestView = new HighlightView("request", editorFont);
        responseView = new HighlightView("response", editorFont);
        toggle.addSegment(false, "Editor", "Burp's editor (Pretty, Hex, search, …)");
        toggle.addSegment(true, "◉ Highlight", "Where extract rules read and inject rules write; same colour = same variable"
                + Hotkeys.hint(HotkeyAction.FLOWISE_HIGHLIGHT));
        toggle.setName("highlightToggle");
        toggle.addChangeListener(on -> {
            FlowDefinition flow = controller.activeFlow();
            if (flow != null) onByFlow.put(flow.id(), on);
            apply(on);
        });
    }

    /** The card holding the Burp request editor and the request highlight view. */
    public JComponent requestCard(Component editor) {
        requestCards.add(editor, EDITOR);
        requestCards.add(requestView, HIGHLIGHT);
        return requestCards;
    }

    /** The card holding the Burp response editor and the response highlight view. */
    public JComponent responseCard(Component editor) {
        responseCards.add(editor, EDITOR);
        responseCards.add(responseView, HIGHLIGHT);
        return responseCards;
    }

    /** The {@code Editor | ◉ Highlight} switch. */
    public JComponent toggle() {
        return toggle;
    }

    /** Whether the highlight view is shown. */
    public boolean isOn() {
        return Boolean.TRUE.equals(toggle.getSelected());
    }

    /** Turns the highlight view on or off (remembered for the active flow). */
    public void setOn(boolean on) {
        toggle.setSelected(on);
    }

    /** Binds the customizable toggle key ({@link HotkeyAction#FLOWISE_HIGHLIGHT}) while focus is inside {@code scope}. */
    public void bindToggleKey(JComponent scope) {
        scope.getActionMap().put(TOGGLE_ACTION, new AbstractAction() {
            @Override public void actionPerformed(ActionEvent event) { setOn(!isOn()); }
        });
        HotkeyBinder.bind(scope, JComponent.WHEN_ANCESTOR_OF_FOCUSED_COMPONENT, HotkeyAction.FLOWISE_HIGHLIGHT, TOGGLE_ACTION);
    }

    /**
     * Links the views and the step's rule tables: selecting rules outlines their spans, hovering a row tints them,
     * clicking a span selects its rule ({@code showRules} brings the tables forward). A shared flow rule has no row
     * there: Flow settings opens and a toast names the rule.
     */
    public void linkRules(RuleSummaryPanel rules, Runnable showRules) {
        rules.addRuleSelectionListener(ids -> {
            requestView.focusRules(ids);
            responseView.focusRules(ids);
        });
        rules.addRuleHoverListener(id -> {
            requestView.hoverRule(id);
            responseView.hoverRule(id);
        });
        java.util.function.Consumer<Span> clicked = span -> {
            if (showRules != null) showRules.run();
            if (!rules.selectRule(span.ruleId())) {
                controller.showFlowSettings(true);
                Toast.info(requestCards, "“" + span.ruleName() + "” is a shared flow rule: edit it in Flow settings.");
            }
        };
        requestView.setOnSpanClicked(clicked);
        responseView.setOnSpanClicked(clicked);
    }

    /** Recomputes for what the editors show now (no-op while off; cached results show at once). */
    public void refresh() {
        FlowDefinition flow = controller.activeFlow();
        String flowId = flow == null ? null : flow.id();
        if (!Objects.equals(flowId, shownFlowId)) { // per-flow on/off, like the workspace view state
            shownFlowId = flowId;
            boolean on = flowId != null && onByFlow.getOrDefault(flowId, false);
            if (on != isOn()) {
                toggle.setSelected(on); // its listener applies and refreshes
                return;
            }
        }
        if (!isOn()) return;
        FlowStep step = controller.selectedStep();
        if (flow == null || step == null || flow.steps().stream().noneMatch(s -> s.id().equals(step.id()))) {
            shownKey = null;
            requestView.show(Model.message(""));
            responseView.show(Model.message(""));
            return;
        }
        byte[] request = bytes(requestEditor.getRequest());
        byte[] response = bytes(responseEditor.getResponse());
        Key key = new Key(flow, step.id(), Arrays.hashCode(request), request.length, Arrays.hashCode(response), response.length);
        if (key.equals(shownKey)) return;
        Models cached = cache.get(key);
        if (cached != null) {
            show(key, cached);
            return;
        }
        int ticket = ++generation;
        new SwingWorker<Models, Void>() {
            @Override protected Models doInBackground() {
                HttpMessageSnapshot requestSnapshot = snapshot(request);
                HttpMessageSnapshot responseSnapshot = snapshot(response);
                var both = RuleHighlighter.forStep(flow, step, requestSnapshot, responseSnapshot);
                Map<String, Integer> palette = HighlightPalette.order(flow);
                return new Models(HighlightView.model(both.request(), palette), HighlightView.model(both.response(), palette));
            }

            @Override protected void done() {
                if (ticket != generation) return; // a newer refresh superseded this one
                try {
                    Models models = get();
                    cache.put(key, models);
                    if (isOn()) show(key, models);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                } catch (ExecutionException failed) {
                    CorestraLog.warn(CorestraLog.Area.FLOWISE, "Highlight", "Could not highlight step '" + step.name() + "'",
                            CorestraLog.describe(failed.getCause()));
                    String message = "Could not highlight this message (see the Log tab).";
                    requestView.show(Model.message(message));
                    responseView.show(Model.message(message));
                    shownKey = null;
                }
            }
        }.execute();
    }

    private void show(Key key, Models models) {
        shownKey = key;
        requestView.show(models.request());
        responseView.show(models.response());
    }

    private void apply(boolean on) {
        String card = on ? HIGHLIGHT : EDITOR;
        ((CardLayout) requestCards.getLayout()).show(requestCards, card);
        ((CardLayout) responseCards.getLayout()).show(responseCards, card);
        shownKey = null;
        if (on) refresh();
    }

    private static byte[] bytes(HttpMessage message) {
        if (message == null) return new byte[0];
        try {
            return message.toByteArray().getBytes();
        } catch (RuntimeException unavailable) {
            return new byte[0];
        }
    }

    private static HttpMessageSnapshot snapshot(byte[] raw) {
        return RawHttpMessages.parse(raw).orElse(new HttpMessageSnapshot("", List.of(), ""));
    }

    // ---------------------------------------------------------------- test access

    HighlightView requestView() { return requestView; }

    HighlightView responseView() { return responseView; }
}
