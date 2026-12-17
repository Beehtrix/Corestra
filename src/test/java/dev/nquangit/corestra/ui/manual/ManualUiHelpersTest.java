package dev.nquangit.corestra.ui.manual;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ManualUiHelpersTest {
    @Test
    void extraOriginsAcceptOnlyExactHttpOrigins() {
        assertNull(ManualTestingPanel.originError("https://sso.test"));
        assertNull(ManualTestingPanel.originError("http://api.test:8080"));
        assertNull(ManualTestingPanel.originError("https://sso.test/"));
        assertNotNull(ManualTestingPanel.originError("sso.test"));
        assertNotNull(ManualTestingPanel.originError("ftp://sso.test"));
        assertNotNull(ManualTestingPanel.originError("https://sso.test/login"));
        assertNotNull(ManualTestingPanel.originError("https://sso.test?a=1"));
        assertNotNull(ManualTestingPanel.originError("https://"));
    }

    @Test
    void toolbarDropsLabelsOnlyWhenTheChipsWouldBeSqueezed() {
        assertFalse(ManualTestingPanel.compactToolbar(1200, 600, 120));
        assertTrue(ManualTestingPanel.compactToolbar(800, 600, 120));
        assertFalse(ManualTestingPanel.compactToolbar(0, 600, 120), "not laid out yet");
    }

    @Test
    void breakpointHelpShowsTheFirstSentence() {
        assertEquals("Values are sent exactly as shown.",
                ManualSwapDialog.Help.firstSentence("Values are sent exactly as shown. Edited cells are highlighted."));
        assertEquals("One sentence only.", ManualSwapDialog.Help.firstSentence("One sentence only."));
    }
}
