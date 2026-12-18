package dev.nquangit.corestra.ui.component;

import java.awt.Rectangle;
import java.util.List;

/** Headless pop-out windows for tests in other packages. */
public final class PopOutTestWindows {
    private PopOutTestWindows() { }

    /** A window whose shell does nothing; closing runs the dock callback as usual. */
    public static PopOutWindow headless() {
        return new PopOutWindow(PopOutWindowTest.FakeShell::new, null, null, null,
                () -> new Rectangle(0, 0, 1280, 720), List::of);
    }

    /** The title the window shows (or will show when opened). */
    public static String title(PopOutWindow window) {
        return window.title();
    }
}
