package dev.nquangit.corestra.ui.access;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class TemplatesPanelRawTest {
    @Test
    void rawRequestRoundTripsTheTemplateParts() {
        String raw = TemplatesPanel.rawRequest("POST", "/api/orders/{{data.orderId}}?x=1",
                List.of("Content-Type: application/json", "X-A: b"), "{\"a\":1}\n\nline");

        TemplatesPanel.RawParts parts = TemplatesPanel.parseRaw(raw);

        assertEquals(new TemplatesPanel.RawParts("POST", "/api/orders/{{data.orderId}}?x=1",
                List.of("Content-Type: application/json", "X-A: b"), "{\"a\":1}\n\nline"), parts);
    }

    @Test
    void typedRequestsWithLfLineEndingsAndNoBodyParse() {
        TemplatesPanel.RawParts parts = TemplatesPanel.parseRaw("GET /x HTTP/2\nHost: a\n\nAccept: */*\n");

        assertEquals("GET", parts.method());
        assertEquals(List.of("Host: a"), parts.headerLines(), "headers end at the first blank line");
        assertEquals("Accept: */*\n", parts.body());
        assertEquals(new TemplatesPanel.RawParts("GET", "/", List.of(), ""), TemplatesPanel.parseRaw(
                TemplatesPanel.rawRequest("GET", "/", List.of(), "")));
    }

    @Test
    void aMissingRequestLineIsRefused() {
        assertThrows(IllegalArgumentException.class, () -> TemplatesPanel.parseRaw("\r\n\r\nbody"));
    }
}
