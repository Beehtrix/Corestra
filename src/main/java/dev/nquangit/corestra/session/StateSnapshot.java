package dev.nquangit.corestra.session;

import java.util.List;

/**
 * The editable view of a Session profile's state ({@link SessionManager#stateSnapshot}).
 *
 * @param entries stored values in display order
 * @param expiresAt expiry, 0 = never
 * @param updatedAt last update; pass it back to {@link SessionManager#replaceState} to detect concurrent changes
 */
public record StateSnapshot(List<StateEntry> entries, long expiresAt, long updatedAt) {
    public StateSnapshot {
        entries = List.copyOf(entries);
    }
}
