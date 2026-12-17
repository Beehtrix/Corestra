package dev.nquangit.corestra.ui.component;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class DrawerBadgeToneTest {
    @Test void badgeColourFollowsWhatItSays() {
        assertEquals(UiPalette.Tone.BAD, Drawer.badgeTone("1 error"));
        assertEquals(UiPalette.Tone.BAD, Drawer.badgeTone("2 errors"));
        assertEquals(UiPalette.Tone.WARN, Drawer.badgeTone("1 warning"));
        assertEquals(UiPalette.Tone.OK, Drawer.badgeTone("on"));
        assertEquals(UiPalette.Tone.OK, Drawer.badgeTone("OK"));
        assertNull(Drawer.badgeTone("3"));
        assertNull(Drawer.badgeTone("off"));
        assertNull(Drawer.badgeTone(null));
    }
}
