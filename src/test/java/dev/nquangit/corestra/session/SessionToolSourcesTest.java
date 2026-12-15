package dev.nquangit.corestra.session;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SessionToolSourcesTest {
    @Test
    void allowsConfiguredBurpAndExtensionSources() {
        assertTrue(SessionToolSources.DEFAULT.allows("PROXY"));
        assertTrue(SessionToolSources.DEFAULT.allows("REPEATER"));
        assertTrue(SessionToolSources.DEFAULT.allows("TARGET"));
        assertFalse(SessionToolSources.DEFAULT.allows("EXTENSIONS"));
        assertTrue(SessionToolSources.DEFAULT.allows(""));

        var proxyOnly = new SessionToolSources(false, List.of("PROXY"), false);
        assertTrue(proxyOnly.allows(" proxy "));
        assertFalse(proxyOnly.allows("REPEATER"));
        assertFalse(proxyOnly.allows("TARGET"));

        var otherOnly = new SessionToolSources(false, List.of("OTHER"), false);
        assertTrue(otherOnly.allows("SEQUENCER"));
        assertFalse(otherOnly.allows("PROXY"));

        var extensionsOnly = new SessionToolSources(false, List.of(), true);
        assertTrue(extensionsOnly.allows("EXTENSIONS"));
        assertFalse(extensionsOnly.allows("PROXY"));
    }

    @Test
    void normalizesAndOrdersBurpTools() {
        assertEquals(List.of("PROXY", "REPEATER", "OTHER"),
                new SessionToolSources(false, List.of(" other ", "repeater", "PROXY", "proxy", " "), false)
                        .burpTools());
        assertEquals(List.of(), new SessionToolSources(false, null, false).burpTools());
    }

    @Test
    void rejectsUnknownBurpToolChoices() {
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> new SessionToolSources(false, List.of("target"), false));
        assertEquals("Unsupported tool source: TARGET", error.getMessage());
    }

    @Test
    void detectsWhenNoSourceIsSelected() {
        assertTrue(new SessionToolSources(false, List.of(), false).matchesNothing());
        assertFalse(SessionToolSources.DEFAULT.matchesNothing());
        assertFalse(new SessionToolSources(false, List.of("PROXY"), false).matchesNothing());
        assertFalse(new SessionToolSources(false, List.of(), true).matchesNothing());
    }

    @Test
    void describesSelectionsForPeople() {
        assertEquals("any Burp tool", SessionToolSources.DEFAULT.describe());
        assertEquals("any Burp tool or any extension",
                new SessionToolSources(true, List.of(), true).describe());
        assertEquals("Proxy or Repeater",
                new SessionToolSources(false, List.of("PROXY", "REPEATER"), false).describe());
        assertEquals("Proxy, other Burp tools or any extension",
                new SessionToolSources(false, List.of("PROXY", "OTHER"), true).describe());
        assertEquals("Intruder", new SessionToolSources(false, List.of("INTRUDER"), false).describe());
        assertEquals("any extension", new SessionToolSources(false, List.of(), true).describe());
        assertEquals("no source", new SessionToolSources(false, List.of(), false).describe());
    }
}
