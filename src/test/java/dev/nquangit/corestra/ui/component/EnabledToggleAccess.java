package dev.nquangit.corestra.ui.component;

import java.awt.Component;
import java.util.function.BiPredicate;

/** Test seam: swaps {@link EnabledToggle}'s confirmation dialog (headless tests). */
public final class EnabledToggleAccess {
    private static final BiPredicate<Component, String> DEFAULT = EnabledToggle.confirm;

    private EnabledToggleAccess() {
    }

    public static void confirm(BiPredicate<Component, String> answer) {
        EnabledToggle.confirm = answer;
    }

    public static void restoreConfirm() {
        EnabledToggle.confirm = DEFAULT;
    }
}
