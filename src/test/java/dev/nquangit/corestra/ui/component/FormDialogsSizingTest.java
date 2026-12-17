package dev.nquangit.corestra.ui.component;

import org.junit.jupiter.api.Test;

import java.awt.Dimension;
import java.awt.Rectangle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FormDialogsSizingTest {
    private static final Rectangle SCREEN = new Rectangle(0, 0, 1280, 720);

    @Test void untouchedDialogFollowsContentHeightAndOnlyGrowsWidth() {
        Rectangle current = new Rectangle(100, 100, 600, 500);
        Dimension auto = new Dimension(600, 500);
        assertEquals(new Rectangle(100, 100, 600, 300),
                FormDialogs.fittedBounds(current, auto, new Dimension(400, 300), SCREEN));
        assertEquals(new Rectangle(100, 100, 700, 550),
                FormDialogs.fittedBounds(current, auto, new Dimension(700, 550), SCREEN));
    }

    @Test void userResizedDialogNeverShrinksAndGrowsOnlyWhenContentNeedsMore() {
        Rectangle enlarged = new Rectangle(100, 50, 900, 650);
        Dimension auto = new Dimension(600, 400);
        assertEquals(enlarged, FormDialogs.fittedBounds(enlarged, auto, new Dimension(500, 300), SCREEN));
        assertEquals(enlarged, FormDialogs.fittedBounds(enlarged, null, new Dimension(500, 300), SCREEN));
        Rectangle shrunk = new Rectangle(100, 100, 500, 300);
        assertEquals(new Rectangle(100, 100, 500, 420),
                FormDialogs.fittedBounds(shrunk, auto, new Dimension(450, 420), SCREEN));
    }

    @Test void smallWindowManagerNudgesAreNotUserResizes() {
        assertFalse(FormDialogs.userResized(new Dimension(602, 497), new Dimension(600, 500)));
        assertTrue(FormDialogs.userResized(new Dimension(604, 500), new Dimension(600, 500)));
        assertTrue(FormDialogs.userResized(new Dimension(600, 500), null));
    }

    @Test void boundsStayOnTheScreen() {
        Rectangle nearEdge = new Rectangle(1000, 600, 400, 200);
        assertEquals(new Rectangle(680, 0, 600, 720),
                FormDialogs.fittedBounds(nearEdge, new Dimension(400, 200), new Dimension(600, 900), SCREEN));
        assertEquals(new Rectangle(1000, 600, 600, 900),
                FormDialogs.fittedBounds(nearEdge, new Dimension(400, 200), new Dimension(600, 900), null));
    }

    @Test void rememberedSizesParseAndClampToTheScreen() {
        assertEquals(new Dimension(900, 640), FormDialogs.parseSize("900x640"));
        assertEquals("900x640", FormDialogs.formatSize(new Dimension(900, 640)));
        assertNull(FormDialogs.parseSize("900"));
        assertNull(FormDialogs.parseSize("0x10"));
        assertNull(FormDialogs.parseSize("axb"));
        assertNull(FormDialogs.parseSize(null));
        assertEquals(new Dimension(1280, 720), FormDialogs.clampSize(new Dimension(2560, 1440), SCREEN));
        assertEquals(new Dimension(240, 140), FormDialogs.clampSize(new Dimension(10, 10), SCREEN));
    }
}
