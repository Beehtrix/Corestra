package dev.nquangit.corestra.ui.component;

import org.junit.jupiter.api.Test;

import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import java.awt.Component;
import java.awt.Container;
import java.awt.Rectangle;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EmptyStateCardTest {
    @Test void guidanceIsCentredAndBoundedAtWideAndNarrowWidths() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            JPanel card = EmptyStateCard.create("Start a manual test",
                    "Copy a Flowise flow or group, send requests from Burp (Corestra → Send to Manual Testing), "
                            + "or create an empty flow. Requests are sent only by Run buttons.",
                    new JButton("+ New flow"), new JButton("Copy from Flowise…"));
            for (int width : new int[]{1400, 500}) {
                card.setSize(width, 600);
                layout(card); layout(card); // the guidance height follows its width: second pass
                Component hint = find(card, "emptyStateGuidance");
                assertNotNull(hint);
                Rectangle r = SwingUtilities.convertRectangle(hint.getParent(), hint.getBounds(), card);
                assertTrue(r.width <= EmptyStateCard.MAX_TEXT_WIDTH, "width " + r.width + " at " + width);
                assertTrue(r.width > 0 && r.height > 0, "laid out at " + width);
                assertTrue(Math.abs(r.getCenterX() - width / 2.0) <= 3, "centre " + r.getCenterX() + " at " + width);
            }
        });
    }

    private static void layout(Container c) {
        c.doLayout();
        for (Component child : c.getComponents()) if (child instanceof Container sub) layout(sub);
    }

    private static Component find(Component c, String name) {
        if (name.equals(c.getName())) return c;
        if (c instanceof Container container) for (Component child : container.getComponents()) {
            Component found = find(child, name);
            if (found != null) return found;
        }
        return null;
    }
}
