package dev.nquangit.corestra.ui.session;

import dev.nquangit.corestra.session.SessionToolSources;
import dev.nquangit.corestra.ui.component.WrappedText;

import javax.swing.BorderFactory;
import javax.swing.BoxLayout;
import javax.swing.ButtonGroup;
import javax.swing.JCheckBox;
import javax.swing.JPanel;
import javax.swing.JRadioButton;
import javax.swing.UIManager;
import java.awt.Color;
import java.awt.Component;
import java.awt.FlowLayout;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Scope tab "Requests from": which live-traffic sources (Burp tools, other extensions) a Session profile applies to. */
final class SessionToolSourcesPanel extends JPanel {
    static final String HINT = "\"Other\" = Target, Sequencer, Organizer, Burp AI, Recorded login replayer."
            + " Corestra's own requests (Flowise, Manual Testing, Access runs) are never filtered by this.";
    static final String EXTENSIONS_WARNING = "Requests from every other extension that match this scope get this session,"
            + " including tools such as Autorize that send another user's session on purpose."
            + " Burp does not say which extension sent a request: keep the conditions below narrow (for example the X-Corestra-User header).";
    static final String NOTHING_ERROR = "No source selected: this profile matches no request.";

    private final JRadioButton allBurpTools = new JRadioButton("All Burp tools");
    private final JRadioButton only = new JRadioButton("Only:");
    private final Map<String, JCheckBox> tools = new LinkedHashMap<>();
    private final JCheckBox extensions = new JCheckBox("Also requests sent by other extensions");
    private final WrappedText hint = new WrappedText(HINT);
    private final Runnable onChange;
    private boolean loading;

    SessionToolSourcesPanel(Runnable onChange) {
        this.onChange = onChange;
        setLayout(new BoxLayout(this, BoxLayout.Y_AXIS));
        javax.swing.JComponent title = dev.nquangit.corestra.ui.component.Section.header("Requests from", null);
        title.setAlignmentX(Component.LEFT_ALIGNMENT);
        add(title);
        ButtonGroup group = new ButtonGroup();
        group.add(allBurpTools);
        group.add(only);
        JPanel burp = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        burp.add(allBurpTools);
        burp.add(only);
        for (String tool : SessionToolSources.CHOICES) {
            JCheckBox box = new JCheckBox(label(tool));
            if ("OTHER".equals(tool)) box.setToolTipText("Target, Sequencer, Organizer, Burp AI, Recorded login replayer and any other Burp tool");
            tools.put(tool, box);
            burp.add(box);
        }
        allBurpTools.setToolTipText("Every Burp tool. Other extensions are a separate choice below.");
        extensions.setToolTipText("Requests that other Burp extensions send (Burp reports them as Extensions).");
        JPanel ext = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        ext.add(extensions);
        for (JPanel row : List.of(burp, ext)) row.setAlignmentX(Component.LEFT_ALIGNMENT);
        hint.setAlignmentX(Component.LEFT_ALIGNMENT);
        hint.setBorder(BorderFactory.createEmptyBorder(2, 8, 2, 4));
        add(burp);
        add(ext);
        add(hint);
        allBurpTools.addActionListener(event -> changed());
        only.addActionListener(event -> changed());
        extensions.addActionListener(event -> changed());
        tools.values().forEach(box -> box.addActionListener(event -> changed()));
        setSources(SessionToolSources.DEFAULT);
    }

    void setSources(SessionToolSources sources) {
        loading = true;
        try {
            allBurpTools.setSelected(sources.allBurpTools());
            only.setSelected(!sources.allBurpTools());
            tools.forEach((tool, box) -> box.setSelected(sources.allBurpTools() || sources.burpTools().contains(tool)));
            extensions.setSelected(sources.extensions());
            refresh();
        } finally {
            loading = false;
        }
    }

    SessionToolSources sources() {
        List<String> ticked = new ArrayList<>();
        if (only.isSelected()) tools.forEach((tool, box) -> { if (box.isSelected()) ticked.add(tool); });
        return new SessionToolSources(allBurpTools.isSelected(), ticked, extensions.isSelected());
    }

    private void changed() {
        if (loading) return;
        if (allBurpTools.isSelected()) tools.values().forEach(box -> box.setSelected(true));
        refresh();
        onChange.run();
    }

    private void refresh() {
        tools.values().forEach(box -> box.setEnabled(only.isSelected()));
        SessionToolSources sources = sources();
        Color normal = UIManager.getColor("Label.foreground");
        if (sources.matchesNothing()) {
            hint.setText(NOTHING_ERROR);
            hint.setForeground(dev.nquangit.corestra.ui.component.UiPalette.Tone.BAD.foreground());
        } else if (sources.extensions()) {
            hint.setText(EXTENSIONS_WARNING);
            hint.setForeground(dev.nquangit.corestra.ui.component.UiPalette.Tone.WARN.foreground());
        } else {
            hint.setText(HINT);
            if (normal != null) hint.setForeground(normal);
        }
        revalidate();
    }

    private static String label(String tool) {
        return tool.charAt(0) + tool.substring(1).toLowerCase(java.util.Locale.ROOT);
    }
}
