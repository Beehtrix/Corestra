package dev.nquangit.corestra.integration;

import burp.api.montoya.http.message.requests.HttpRequest;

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

    private static final ThreadLocal<HttpRequest[]> SENT = new ThreadLocal<>();

    /** A send's result and the request the transport actually put on the wire (null when it did not say). */
    public record Sent<T>(T value, HttpRequest request) { }

    /**
     * Runs {@code send} and captures the request the transport reports via {@link #recordSent}: decorators (session
     * injection) and Burp's own session-handling rules may change it after Corestra rendered it.
     */
    public static <T> Sent<T> capturingSent(Supplier<T> send) {
        HttpRequest[] previous = SENT.get();
        HttpRequest[] slot = new HttpRequest[1];
        SENT.set(slot);
        try {
            T value = send.get();
            return new Sent<>(value, slot[0]);
        } finally {
            if (previous == null) SENT.remove(); else SENT.set(previous);
        }
    }

    /** Called by a transport with the request it sent; ignored when nobody captures on this thread. */
    public static void recordSent(HttpRequest request) {
        HttpRequest[] slot = SENT.get();
        if (slot != null && request != null) slot[0] = request;
    }
}
