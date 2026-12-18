package dev.nquangit.corestra.ui.flowise;

import dev.nquangit.corestra.ui.component.Tooltips;
import dev.nquangit.corestra.flow.FlowDefinition;
import dev.nquangit.corestra.flow.FlowStep;
import dev.nquangit.corestra.flow.OrganizerLogMode;

import javax.swing.ButtonGroup;
import javax.swing.JComboBox;
import javax.swing.JMenu;
import javax.swing.JRadioButtonMenuItem;
import java.util.Arrays;

/** Organizer log choices: a step's right-click submenu, its row marker, and the Flow settings selector. */
public final class OrganizerLogControl {
    static final String HINT = "What a run copies to Burp Organizer (Inbox, Notes tagged with the flow) as evidence that "
            + "survives a restart. The request is still sent and still shown in Burp's Logger. Project > Organizer evidence turns it off for the project.";

    private OrganizerLogControl() { }

    /** "Organizer log" submenu for one step: same as flow, or the step's own mode. */
    static JMenu menu(FlowWorkspaceController controller, FlowStep step) {
        JMenu menu = new JMenu("Organizer log");
        menu.setToolTipText(Tooltips.text(HINT));
        FlowDefinition flow = controller.activeFlow();
        ButtonGroup group = new ButtonGroup();
        String inherited = flow == null ? OrganizerLogMode.FULL.label() : flow.rules().organizerLog().label();
        JRadioButtonMenuItem same = new JRadioButtonMenuItem("Same as flow (" + inherited + ")", step.organizerLog() == null);
        same.addActionListener(e -> controller.setStepOrganizerLog(step.id(), null));
        group.add(same);
        menu.add(same);
        for (OrganizerLogMode mode : OrganizerLogMode.values()) {
            JRadioButtonMenuItem item = new JRadioButtonMenuItem(mode.label(), step.organizerLog() == mode);
            item.addActionListener(e -> controller.setStepOrganizerLog(step.id(), mode));
            group.add(item);
            menu.add(item);
        }
        return menu;
    }

    /** Short row marker when the step's effective mode is not Full, or null. */
    static String marker(FlowDefinition flow, FlowStep step) {
        return switch (OrganizerLogMode.effective(flow, step)) {
            case FULL -> null;
            case NO_RESPONSE_BODY -> "Org: no body";
            case OFF -> "Org: off";
        };
    }

    /** Tooltip of the row marker. */
    static String markerTooltip(FlowDefinition flow, FlowStep step) {
        return "Organizer log: " + OrganizerLogMode.effective(flow, step).label()
                + (step.organizerLog() == null ? " (from Flow settings)" : " (this step; right-click to change)");
    }

    /** Selector of the flow-wide mode used by steps without their own. */
    static JComboBox<OrganizerLogMode> flowSelector() {
        JComboBox<OrganizerLogMode> box = new JComboBox<>(OrganizerLogMode.values());
        box.setName("flowOrganizerLog");
        box.setToolTipText(Tooltips.text(HINT));
        javax.swing.ListCellRenderer<? super OrganizerLogMode> base = box.getRenderer();
        box.setRenderer((list, value, index, selected, focus) -> {
            java.awt.Component c = base.getListCellRendererComponent(list, value, index, selected, focus);
            if (value != null && c instanceof javax.swing.JLabel label) label.setText(value.label());
            return c;
        });
        box.setPrototypeDisplayValue(Arrays.stream(OrganizerLogMode.values())
                .max(java.util.Comparator.comparingInt(m -> m.label().length())).orElseThrow());
        return box;
    }
}
