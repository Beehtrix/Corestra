package dev.nquangit.corestra.actions;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Corestra's Burp hotkeys, in Burp's settings format ({@code Ctrl+Alt+F}); blank disables one.
 * Stored in Burp user preferences, so they apply to every project.
 *
 * <p>Defaults use Ctrl+Alt, which Burp's default hotkeys leave free (Burp uses Ctrl+key and
 * Ctrl+Shift+key).</p>
 */
public record CorestraHotkeys(String addToFlow, String sendToManual, String sessionHeader, String selectSession,
                              String totpCodes, String insertVariable) {
    private static final Set<String> MODIFIERS = Set.of("Ctrl", "Alt", "Shift", "Meta", "Cmd");

    /** Normalizes every combo. */
    public CorestraHotkeys {
        addToFlow = normalize(addToFlow);
        sendToManual = normalize(sendToManual);
        sessionHeader = normalize(sessionHeader);
        selectSession = normalize(selectSession);
        totpCodes = normalize(totpCodes);
        insertVariable = normalize(insertVariable);
    }

    /** Hotkeys that disable every action. */
    public static CorestraHotkeys none() {
        return new CorestraHotkeys("", "", "", "", "", "");
    }

    /**
     * Ctrl+Alt+F (Flowise), Ctrl+Alt+J (Manual Testing; Ctrl+Alt+M is often taken by other Windows apps),
     * Ctrl+Alt+H (session Header), Ctrl+Alt+S (Select session), Ctrl+Alt+O (One-time codes; Ctrl+Alt+T opens a
     * terminal on many Linux desktops), Ctrl+Alt+V (insert Variable).
     */
    public static CorestraHotkeys defaults() {
        return new CorestraHotkeys(HotkeyAction.ADD_TO_FLOW.defaultCombo(), HotkeyAction.SEND_TO_MANUAL.defaultCombo(),
                HotkeyAction.SESSION_HEADER.defaultCombo(), HotkeyAction.SELECT_SESSION.defaultCombo(),
                HotkeyAction.COPY_CREDENTIAL.defaultCombo(), HotkeyAction.INSERT_VARIABLE.defaultCombo());
    }

    /** Returns the six Burp/global actions from the active registry. */
    public static CorestraHotkeys current() {
        return new CorestraHotkeys(Hotkeys.combo(HotkeyAction.ADD_TO_FLOW),
                Hotkeys.combo(HotkeyAction.SEND_TO_MANUAL), Hotkeys.combo(HotkeyAction.SESSION_HEADER),
                Hotkeys.combo(HotkeyAction.SELECT_SESSION), Hotkeys.combo(HotkeyAction.COPY_CREDENTIAL),
                Hotkeys.combo(HotkeyAction.INSERT_VARIABLE));
    }

    /** Menu-label suffix showing a hotkey, or empty when it is disabled. */
    public static String suffix(String hotkey) {
        return hotkey == null || hotkey.isBlank() ? "" : "   " + hotkey;
    }

    /**
     * Returns {@code combo} in canonical form ({@code Ctrl+Alt+F}); blank returns empty.
     *
     * @throws IllegalArgumentException unless it is modifiers (at least one of Ctrl/Alt/Meta/Cmd)
     *         followed by one letter, digit or F1-F24
     */
    public static String normalize(String combo) {
        if (combo == null || combo.isBlank()) {
            return "";
        }
        String[] parts = combo.split("\\+", -1);
        List<String> tokens = new ArrayList<>();
        for (String part : parts) {
            String token = part.strip();
            tokens.add(token.isEmpty() ? token
                    : token.substring(0, 1).toUpperCase(Locale.ROOT) + token.substring(1).toLowerCase(Locale.ROOT));
        }
        String key = tokens.removeLast().toUpperCase(Locale.ROOT);
        if (!key.matches("[A-Z0-9]|F([1-9]|1[0-9]|2[0-4])")) {
            throw new IllegalArgumentException("Hotkey '" + combo.strip() + "' must end with a letter, digit or F1-F24");
        }
        if (!MODIFIERS.containsAll(tokens) || new LinkedHashSet<>(tokens).size() != tokens.size()
                || tokens.stream().noneMatch(token -> !token.equals("Shift"))) {
            throw new IllegalArgumentException("Hotkey '" + combo.strip()
                    + "' needs Ctrl, Alt, Meta or Cmd (optionally Shift), e.g. Ctrl+Alt+F");
        }
        return String.join("+", tokens) + "+" + key;
    }
}
