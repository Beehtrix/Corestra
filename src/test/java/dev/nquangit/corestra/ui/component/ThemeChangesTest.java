package dev.nquangit.corestra.ui.component;

import org.junit.jupiter.api.Test;

import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ThemeChangesTest {
    @Test void runsAfterALookAndFeelChangeOnlyWhileDisplayable() throws Exception {
        AtomicInteger runs = new AtomicInteger();
        JPanel parent = new JPanel(), panel = new JPanel();
        SwingUtilities.invokeAndWait(() -> {
            ThemeChanges.onChange(panel, runs::incrementAndGet);
            parent.add(panel);
            parent.addNotify(); // displayable without a window
        });
        var laf = UIManager.getLookAndFeel();
        SwingUtilities.invokeAndWait(() -> {
            try { UIManager.setLookAndFeel(laf.getClass().getName()); } catch (Exception e) { throw new RuntimeException(e); }
        });
        SwingUtilities.invokeAndWait(() -> { });
        assertEquals(1, runs.get());
        SwingUtilities.invokeAndWait(() -> {
            parent.removeNotify();
            try { UIManager.setLookAndFeel(laf.getClass().getName()); } catch (Exception e) { throw new RuntimeException(e); }
        });
        SwingUtilities.invokeAndWait(() -> { });
        assertEquals(1, runs.get());
    }
}
