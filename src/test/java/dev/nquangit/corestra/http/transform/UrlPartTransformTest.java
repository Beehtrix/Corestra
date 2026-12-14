package dev.nquangit.corestra.http.transform;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class UrlPartTransformTest {
    private final ValueTransformService service = new ValueTransformService();

    @Test
    void extractsOriginsAndEffectivePorts() {
        assertTransform("https://A.example.com", " https://A.example.com:443/x ", "urlOrigin");
        assertTransform("http://h", "http://h:80/p", "urlOrigin");
        assertTransform("https://upload.example.com:8443", "https://upload.example.com:8443/x", "urlOrigin");
        assertTransform("http://h:8080", "http://h:8080/p", "urlOrigin");
        assertTransform("80", "http://h/p", "urlPort");
        assertTransform("443", "https://h/p", "urlPort");
        assertTransform("8080", "http://h:8080/p", "urlPort");
    }

    @Test
    void preservesBracketedIpv6Hosts() {
        assertTransform("[2001:db8::1]", "https://[2001:db8::1]/x", "urlHost");
        assertTransform("https://[2001:db8::1]:8443", "https://[2001:db8::1]:8443/x", "urlOrigin");
    }

    @Test
    void keepsRawPathAndQueryAndDropsFragment() {
        assertTransform("/", "https://example.com#top", "urlPath");
        assertTransform("/a%2Fb?q=a%2Bb%20c",
                "https://example.com/a%2Fb?q=a%2Bb%20c#top", "urlPath");
    }

    @Test
    void rejectsValuesThatAreNotAbsoluteHttpUrlsWithoutLeakingThem() {
        for (String input : List.of("not a url", "ftp://x", "/relative")) {
            ValueTransformResult result = service.apply(input, List.of("urlOrigin"));

            assertFalse(result.success());
            assertTrue(result.error().contains("absolute http(s) URL"), result::error);
            assertFalse(result.error().contains(input), result::error);
        }
    }

    private void assertTransform(String expected, String input, String transform) {
        ValueTransformResult result = service.apply(input, List.of(transform));

        assertTrue(result.success(), result::error);
        assertEquals(expected, result.value());
    }
}
