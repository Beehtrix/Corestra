package dev.nquangit.corestra.access.runner;

import dev.nquangit.corestra.flow.StoredRequestTemplate;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class StoredRequestHttpRequestAdapterTest {
    private final StoredRequestHttpRequestAdapter adapter = new StoredRequestHttpRequestAdapter();

    @Test
    void renderedBodyGetsAFreshContentLengthNotTheCapturedOne() {
        StoredRequestTemplate template = new StoredRequestTemplate("POST", "https", "api.test", 443, "/items",
                List.of("Content-Type: application/json", "Content-Length: 8"), "{\"id\":\"abc-123-xyz\"}");

        assertEquals("POST /items HTTP/1.1\r\nHost: api.test\r\nContent-Type: application/json\r\n"
                + "Content-Length: 20\r\n\r\n{\"id\":\"abc-123-xyz\"}", adapter.rawRequest(template));
    }

    @Test
    void aHostAlreadyInTheTemplateIsKeptAndNotDuplicated() {
        StoredRequestTemplate template = new StoredRequestTemplate("GET", "https", "10.0.0.5", 8443, "/",
                List.of("Host: app.internal", "Accept: */*"), "");

        assertEquals("GET / HTTP/1.1\r\nHost: app.internal\r\nAccept: */*\r\n\r\n", adapter.rawRequest(template));
    }

    @Test
    void anEmptyUnframedRequestGetsNoContentLength() {
        StoredRequestTemplate template = new StoredRequestTemplate("GET", "http", "api.test", 8080, "/a",
                List.of("Accept: */*"), "");

        assertEquals("GET /a HTTP/1.1\r\nHost: api.test:8080\r\nAccept: */*\r\n\r\n", adapter.rawRequest(template));
    }
}
