package dev.nquangit.corestra.ui.log;

import dev.nquangit.corestra.ui.component.StatusPill;
import dev.nquangit.corestra.ui.component.UiPalette;

import javax.swing.JLabel;
import javax.swing.JPanel;
import java.awt.FlowLayout;

/**
 * Tab component of the Log tab: the title plus a red pill with the unseen ERROR+WARN count (hidden at 0).
 * Children have no mouse listeners, so clicks and the tab tooltip still reach the tabbed pane.
 */
public final class LogTabBadge extends JPanel {
    private final JLabel title;
    private final StatusPill pill = new StatusPill("", UiPalette.Tone.BAD);

    public LogTabBadge(String title) {
        super(new FlowLayout(FlowLayout.LEFT, 5, 0));
        setOpaque(false);
        this.title = new JLabel(title);
        add(this.title);
        add(pill);
        pill.setVisible(false);
    }

    /** Shows {@code unseen} (0 hides the pill). Call on the EDT. */
    public void setCount(long unseen) {
        String text = text(unseen);
        pill.setText(text);
        pill.setVisible(!text.isEmpty());
        getAccessibleContext().setAccessibleName(title.getText() + (text.isEmpty() ? "" : ", " + text + " unseen problems"));
        revalidate();
        repaint();
    }

    /** The pill text: empty for none, "99+" above 99. */
    static String text(long unseen) {
        return unseen <= 0 ? "" : unseen > 99 ? "99+" : Long.toString(unseen);
    }

    String pillText() {
        return pill.isVisible() ? pill.getText() : "";
    }
}
