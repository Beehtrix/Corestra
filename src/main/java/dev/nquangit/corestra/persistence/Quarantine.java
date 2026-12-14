package dev.nquangit.corestra.persistence;

import burp.api.montoya.persistence.PersistedObject;
import dev.nquangit.corestra.diagnostics.CorestraLog;

/** Moves an unreadable stored document aside so Corestra can start, without losing it or the reason. */
public final class Quarantine {
    private Quarantine() { }

    /**
     * Copies {@code raw} to {@code quarantineKey}, then deletes {@code primaryKey}. The primary is deleted only after
     * the copy succeeded: otherwise the next save would overwrite the only copy. The log names the key and the cause.
     *
     * @return true when the document was moved aside
     */
    public static boolean move(PersistedObject data, String what, String primaryKey, String quarantineKey, String raw,
            Exception cause) {
        try {
            data.setString(quarantineKey, raw);
        } catch (RuntimeException failed) {
            CorestraLog.error(CorestraLog.Area.STORAGE, what, "Saved data could not be read and could not be copied to '"
                    + quarantineKey + "'; it was left in place", CorestraLog.details("Cause", CorestraLog.describe(cause),
                    "Copy failed", CorestraLog.describe(failed)));
            return false;
        }
        CorestraLog.reportQuarantine(what, quarantineKey, cause);
        if (primaryKey != null) data.deleteString(primaryKey);
        return true;
    }
}
