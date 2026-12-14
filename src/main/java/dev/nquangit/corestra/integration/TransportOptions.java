package dev.nquangit.corestra.integration;

import java.util.function.Supplier;

/**
 * Per-send transport options set by the step executor for the duration of one synchronous send. A
 * thread-local scope avoids threading a new parameter through every {@link HttpClient} decorator;
 * every decorator sends on the calling thread.
 */
public final class TransportOptions {
    private static final ThreadLocal<String> SNI = new ThreadLocal<>();

    private TransportOptions() { }

    /** Runs {@code send} with a custom TLS SNI, or plainly when {@code sni} is null. */
    public static <T> T withSni(String sni, Supplier<T> send) {
        if (sni == null) return send.get();
        String previous = SNI.get();
        SNI.set(sni);
        try { return send.get(); }
        finally { if (previous == null) SNI.remove(); else SNI.set(previous); }
    }

    /** Returns the custom SNI of the current send, or null. */
    public static String sni() {
        return SNI.get();
    }
}
