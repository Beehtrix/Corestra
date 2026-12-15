package dev.nquangit.corestra.flow;

/**
 * How a step's sent request is copied to Burp Organizer as run evidence. A step's own mode wins over
 * its flow's ({@link FlowRuleSet#organizerLog()}); {@code null} on a step means "same as the flow".
 */
public enum OrganizerLogMode {
    /** Request and full response. */
    FULL("Full"),
    /** Request and response headers; the response body is left out (large images, downloads). */
    NO_RESPONSE_BODY("Omit response body"),
    /** Nothing is copied; Burp's Logger still shows the request. */
    OFF("Off");

    private final String label;

    OrganizerLogMode(String label) { this.label = label; }

    /** Returns the UI label. */
    public String label() { return label; }

    /** Returns the step's mode, or the flow's when the step has none. */
    public static OrganizerLogMode effective(FlowDefinition flow, FlowStep step) {
        if (step != null && step.organizerLog() != null) return step.organizerLog();
        return flow == null ? FULL : flow.rules().organizerLog();
    }
}
