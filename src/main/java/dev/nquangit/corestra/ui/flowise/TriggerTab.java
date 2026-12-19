package dev.nquangit.corestra.ui.flowise;

import dev.nquangit.corestra.flow.FlowDefinition;
import dev.nquangit.corestra.flow.FlowStep;
import dev.nquangit.corestra.ui.access.AccessUiController;
import dev.nquangit.corestra.ui.component.Section;
import dev.nquangit.corestra.ui.component.StatusPill;
import dev.nquangit.corestra.ui.component.StyledButton;
import dev.nquangit.corestra.ui.component.UiPalette;
import dev.nquangit.corestra.ui.component.WidthTrackingPanel;
import dev.nquangit.corestra.ui.component.WrappedText;

import javax.swing.BorderFactory;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.FlowLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.util.List;
import java.util.Objects;

/**
 * The Flowise step Trigger view (a rail drawer), summary first: "Auto trigger [On/Off] Edit…" over a card (When / Runs /
 * As / Also, plus WARN pills for problems); Edit… swaps the card for the full {@link TriggerPanel} form (two columns when
 * the drawer is wide; Done returns). Below,
 * "Show results in live response": this step's aggregation check box and the flow's aggregation in one line.
 */
final class TriggerTab extends JPanel {
    private final FlowWorkspaceController controller;
    private final AccessUiController access;
    private final StatusPill state = new StatusPill("Off", UiPalette.Tone.MUTED);
    final StyledButton edit = StyledButton.neutral("Edit…");
    private final CardLayout cards = new CardLayout();
    private final JPanel body = new JPanel(cards);
    private final JPanel card = new JPanel(new GridBagLayout());
    private final JPanel problems = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 2));
    boolean editing;

    TriggerTab(FlowWorkspaceController controller, AccessUiController access) {
        super(new BorderLayout());
        this.controller = Objects.requireNonNull(controller, "controller");
        this.access = access;
        setName("flowTriggerTab");

        JPanel header = new JPanel(new BorderLayout(6, 0));
        Runnable headerBorder = () -> header.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 1, 0, UiPalette.hairline()), BorderFactory.createEmptyBorder(4, 8, 4, 8)));
        headerBorder.run();
        dev.nquangit.corestra.ui.component.ThemeChanges.onChange(header, headerBorder);
        JPanel title = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        title.add(new JLabel("Auto trigger") {
            @Override public java.awt.Font getFont() { // bold even after Burp resets fonts on a theme change
                java.awt.Font font = super.getFont();
                return font == null || font.isBold() ? font : font.deriveFont(java.awt.Font.BOLD);
            }
        });
        state.setName("triggerState");
        title.add(state);
        header.add(title, BorderLayout.WEST);
        edit.setToolTipText("Change when this step starts automatically, what runs and as whom");
        edit.addActionListener(event -> setEditing(!editing));
        header.add(edit, BorderLayout.EAST);
        add(header, BorderLayout.NORTH);

        card.setName("triggerCard");
        card.setOpaque(false);
        problems.setOpaque(false);
        AggregationPanel aggregation = new AggregationPanel(controller, AggregationPanel.Part.STEP);
        JComponent summary = Section.stack(card, problems,
                Section.of("Show results in live response", null, aggregation));
        summary.setBorder(BorderFactory.createEmptyBorder(6, 8, 8, 8));
        WidthTrackingPanel column = new WidthTrackingPanel(new BorderLayout());
        column.add(summary, BorderLayout.NORTH);
        JScrollPane scroll = new JScrollPane(column, JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED, JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        scroll.setBorder(BorderFactory.createEmptyBorder());
        scroll.getVerticalScrollBar().setUnitIncrement(16);
        body.add(scroll, "summary");
        body.add(new TriggerPanel(controller, access), "edit");
        add(body, BorderLayout.CENTER);

        controller.addFlowChangeListener(this::refresh);
        refresh();
    }

    void setEditing(boolean value) {
        editing = value;
        cards.show(body, value ? "edit" : "summary");
        edit.setText(value ? "Done" : "Edit…");
        refresh();
    }

    private void refresh() {
        FlowDefinition flow = controller.activeFlow();
        FlowStep selected = controller.selectedStep();
        FlowStep step = flow == null || selected == null ? null
                : flow.steps().stream().filter(s -> s.id().equals(selected.id())).findFirst().orElse(null);
        edit.setEnabled(step != null);
        boolean on = step != null && step.triggerRule().enabled();
        state.setText(on ? "On" : "Off");
        state.setTone(on ? UiPalette.Tone.OK : UiPalette.Tone.MUTED);
        card.removeAll();
        problems.removeAll();
        if (step == null) {
            addLine(0, "", flow == null ? "No flow selected." : "Select a step to see its trigger.");
        } else {
            List<String[]> lines = TriggerPanel.card(flow, step, actorName(step));
            for (int i = 0; i < lines.size(); i++) addLine(i, lines.get(i)[0], lines.get(i)[1]);
            for (String problem : TriggerPanel.problems(flow, step)) problems.add(new StatusPill(problem, UiPalette.Tone.WARN));
        }
        problems.setVisible(problems.getComponentCount() > 0);
        card.revalidate();
        card.repaint();
    }

    private void addLine(int row, String label, String value) {
        GridBagConstraints at = new GridBagConstraints();
        at.gridx = 0;
        at.gridy = row;
        at.anchor = GridBagConstraints.NORTHWEST;
        at.insets = new Insets(2, 0, 2, 10);
        JLabel name = new JLabel(label);
        dev.nquangit.corestra.ui.component.ThemeChanges.foreground(name, () -> UiPalette.muted());
        card.add(name, at);
        at.gridx = 1;
        at.weightx = 1;
        at.fill = GridBagConstraints.HORIZONTAL;
        at.insets = new Insets(2, 0, 2, 0);
        card.add(new WrappedText(value, 340), at);
    }

    private String actorName(FlowStep step) {
        String id = step.triggerRule().inputBindings().authProfileId();
        if (access == null || id == null || id.isBlank()) return "";
        return access.authProfile(id).map(profile -> profile.name()).orElse("(missing Auth Profile)");
    }

    /** Rail badge: 1 while {@code step}'s auto trigger is enabled, else 0. */
    static int count(FlowStep step) {
        return step != null && step.triggerRule().enabled() ? 1 : 0;
    }
}
