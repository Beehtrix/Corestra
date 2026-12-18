package dev.nquangit.corestra.ui.session;

import dev.nquangit.corestra.ui.component.Tooltips;
import dev.nquangit.corestra.session.SessionAction;
import dev.nquangit.corestra.session.SessionAuthenticationResult;
import dev.nquangit.corestra.ui.component.ChooserPopup;
import dev.nquangit.corestra.ui.component.MenuGroup;

import javax.swing.JMenuItem;
import javax.swing.JPopupMenu;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * The on-demand session action menu shared by Session Handler and the Auth Profiles table. Actions that cannot run
 * stay visible but disabled, with the reason, so the user sees what to configure.
 */
public final class SessionActionMenu {
    private SessionActionMenu() {
    }

    /** Builds the menu; {@code problems} come from {@code SessionManager.actionProblems}. */
    public static JPopupMenu popup(Map<SessionAction, String> problems, Consumer<SessionAction> run) {
        List<MenuGroup.Entry> entries = new ArrayList<>();
        for (SessionAction action : SessionAction.values()) {
            String problem = problems.get(action);
            JMenuItem item = new JMenuItem(problem == null ? action.label()
                    : action.label() + " (" + ChooserPopup.clip(problem, 48) + ")");
            item.setEnabled(problem == null);
            item.setToolTipText(Tooltips.text(problem == null ? tip(action) : problem));
            item.addActionListener(event -> run.accept(action));
            MenuGroup group = action == SessionAction.CLEAR ? MenuGroup.DELETE
                    : action.runsFlow() ? MenuGroup.RUN : MenuGroup.EDIT;
            entries.add(new MenuGroup.Entry(group, item));
        }
        return MenuGroup.popup(entries);
    }

    /** One-line status for a finished action. */
    public static String describe(SessionAction action, SessionAuthenticationResult result) {
        String outcome = switch (result.outcome()) {
            case SUCCEEDED -> "done";
            case SKIPPED -> "not run";
            case FAILED -> "failed";
        };
        String reason = result.reason().isBlank() ? "" : ": " + result.reason();
        String warnings = result.warnings().isEmpty() ? "" : " Warnings: " + String.join("; ", result.warnings());
        return action.label() + " " + outcome + reason + warnings;
    }

    private static String tip(SessionAction action) {
        return switch (action) {
            case LOGIN -> "Run only the login flow.";
            case REFRESH -> "Run only the refresh flow on the current state; a failure does not log in.";
            case VALIDATE -> "Run only the validate flow; a failure is reported and changes nothing.";
            case KEEP_ALIVE -> "Run only the keep-alive flow now, ignoring backoff; it never logs in.";
            case AUTO -> "Run the provider's fallback policy (validate, refresh, login) even if the state is fresh.";
            case EXPIRE_NOW -> "Keep the values but mark them expired: the next matching request authenticates again.";
            case CLEAR -> "Delete the stored values (credentials are kept).";
        };
    }
}
