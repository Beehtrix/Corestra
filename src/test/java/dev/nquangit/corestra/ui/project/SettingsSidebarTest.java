package dev.nquangit.corestra.ui.project;

import org.junit.jupiter.api.Test;

import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SettingsSidebarTest {
    @Test
    void searchMatchesPageLabelsAndKeepsAVisiblePageSelected() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            SettingsSidebar sidebar = new SettingsSidebar();
            sidebar.addPage("This project", "Details", "", panel(new JLabel("Owner:")), true);
            sidebar.addPage("This project", "Danger Zone", "", panel(new JButton("Clean Burp Project Data")), false);
            sidebar.addPage("Extension", "Hotkeys", "", panel(new JLabel("Copy rules")), true);
            assertEquals("Details", sidebar.selectedPage());
            assertEquals(List.of("Details", "Danger Zone", "Hotkeys"), sidebar.visiblePages());

            sidebar.filter("burp clean");
            assertEquals(List.of("Danger Zone"), sidebar.visiblePages());
            assertEquals("Danger Zone", sidebar.selectedPage());

            sidebar.filter("COPY");
            assertEquals(List.of("Hotkeys"), sidebar.visiblePages());
            sidebar.filter("nothing matches");
            assertEquals(List.of(), sidebar.visiblePages());
            assertEquals("Hotkeys", sidebar.selectedPage());
            sidebar.filter("");
            assertEquals(3, sidebar.visiblePages().size());
        });
    }

    @Test
    void sectionTitlesAndDescriptionsAreSearchable() {
        String text = SettingsSidebar.searchableText(dev.nquangit.corestra.ui.component.Section.stack(
                dev.nquangit.corestra.ui.component.Section.of("HTTP send mode", "How requests are sent.", new JPanel())));
        assertEquals(true, text.contains("HTTP send mode"), text);
        assertEquals(true, text.contains("How requests are sent."), text);
    }

    private static JPanel panel(java.awt.Component child) {
        JPanel panel = new JPanel();
        panel.add(child);
        return panel;
    }
}
