package burp;

import javax.swing.DefaultListCellRenderer;
import javax.swing.JComboBox;
import javax.swing.JList;
import javax.swing.JTable;
import javax.swing.JTextArea;
import java.awt.Component;
import java.awt.Container;
import java.awt.Font;

/** Does what Burp's theme customizer does to a tree (seen with javap on burpsuite.jar); lives in package burp like it. */
public final class FakeBurpTheme {
    public static final class Renderer extends DefaultListCellRenderer {
    }

    private FakeBurpTheme() {
    }

    public static void apply(Component component) {
        if (component instanceof JList<?> list) {
            list.setFocusable(false);
            list.setCellRenderer(new Renderer());
        } else if (component instanceof JComboBox<?> combo) {
            combo.setFocusable(false);
            combo.setRenderer(new Renderer());
        } else if (component instanceof JTable table) {
            table.setRowHeight(18);
        } else if (component instanceof JTextArea area) {
            area.setFont(new Font(Font.DIALOG, Font.PLAIN, 12));
        }
        if (component instanceof Container container) {
            for (Component child : container.getComponents()) apply(child);
        }
    }
}
