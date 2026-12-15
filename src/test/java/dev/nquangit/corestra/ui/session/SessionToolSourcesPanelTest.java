package dev.nquangit.corestra.ui.session;

import dev.nquangit.corestra.session.SessionToolSources;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SessionToolSourcesPanelTest {
    @Test
    void roundTripsSourcesWithoutReportingLoadsAsEdits() {
        AtomicInteger changes = new AtomicInteger();
        SessionToolSourcesPanel panel = new SessionToolSourcesPanel(changes::incrementAndGet);
        assertEquals(SessionToolSources.DEFAULT, panel.sources());

        SessionToolSources only = new SessionToolSources(false, List.of("REPEATER", "OTHER"), true);
        panel.setSources(only);
        assertEquals(only, panel.sources());

        SessionToolSources allWithExtensions = new SessionToolSources(true, List.of(), true);
        panel.setSources(allWithExtensions);
        assertEquals(allWithExtensions, panel.sources(), "All Burp tools stores no list");
        assertEquals(0, changes.get(), "loading a profile is not an edit");
    }
}
