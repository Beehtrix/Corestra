package dev.nquangit.corestra.flow;

import dev.nquangit.corestra.flow.TargetRule.HostMode;
import dev.nquangit.corestra.flow.TargetRule.SniMode;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class TargetRuleTest {
    private static final StoredRequestTemplate DEV = new StoredRequestTemplate("POST", "https", "api.dev.example.com", 443,
            "/api/cart?x=1", List.of("Accept: */*"), "{}");

    static TargetRule rule(String match, String connect, boolean pathFromUrl, HostMode hostMode, String host,
                           SniMode sniMode, String sni) {
        return new TargetRule("r", "Rule", true, match, connect, pathFromUrl, hostMode, host, sniMode, sni);
    }

    private static String host(StoredRequestTemplate t) {
        return t.headerLines().stream().filter(l -> l.startsWith("Host:")).map(l -> l.substring(5).strip())
                .findFirst().orElse(t.authority());
    }

    @Test
    void regexMatchFeedsGroupsIntoConnectTo() {
        TargetRule rule = rule("re:^(api|auth)\\.dev\\.example\\.com$", "https://$1.example.com", false,
                HostMode.FOLLOW_CONNECT, "", SniMode.DEFAULT, "");
        assertTrue(rule.matches(DEV));
        TargetRule.Resolved resolved = rule.resolve(DEV, Map.of());
        assertEquals("api.example.com", resolved.template().host());
        assertEquals(443, resolved.template().port());
        assertEquals("/api/cart?x=1", resolved.template().pathAndQuery());
        assertEquals("api.example.com", host(resolved.template()));
        assertEquals(List.of("Accept: */*"), resolved.template().headerLines(), "Host follows connect: no explicit line");
        assertNull(resolved.sni());
    }

    @Test
    void globAndHostPortMatching() {
        assertTrue(rule("*.DEV.example.com", "", false, HostMode.KEEP, "", SniMode.DEFAULT, "").matches(DEV));
        assertTrue(rule("api.dev.example.com:443", "", false, HostMode.KEEP, "", SniMode.DEFAULT, "").matches(DEV));
        assertFalse(rule("api.dev.example.com:8443", "", false, HostMode.KEEP, "", SniMode.DEFAULT, "").matches(DEV));
        assertFalse(rule("other.example.com", "", false, HostMode.KEEP, "", SniMode.DEFAULT, "").matches(DEV));
        assertTrue(rule("", "", false, HostMode.KEEP, "", SniMode.DEFAULT, "").matches(DEV));
        assertTrue(rule("*", "", false, HostMode.KEEP, "", SniMode.DEFAULT, "").matches(DEV));
    }

    @Test
    void fullUrlVariableWithPathFromUrl() {
        TargetRule rule = rule("", "{{uploadUrl}}", true, HostMode.FOLLOW_CONNECT, "", SniMode.DEFAULT, "");
        TargetRule.Resolved resolved = rule.resolve(DEV,
                Map.of("uploadUrl", "https://upload-7f3a.cdn.example.com:8443/b/91c2?X-Amz-Signature=ab%2B12#frag"));
        assertEquals("upload-7f3a.cdn.example.com", resolved.template().host());
        assertEquals(8443, resolved.template().port());
        assertEquals("/b/91c2?X-Amz-Signature=ab%2B12", resolved.template().pathAndQuery());
        assertEquals("upload-7f3a.cdn.example.com:8443", host(resolved.template()));
    }

    @Test
    void connectToIpKeepsNameInHostAndSni() {
        TargetRule rule = rule("", "https://{{edgeIp}}", false, HostMode.CUSTOM, "shop.example.com",
                SniMode.FOLLOW_HOST, "");
        TargetRule.Resolved resolved = rule.resolve(DEV, Map.of("edgeIp", "203.0.113.10"));
        assertEquals("203.0.113.10", resolved.template().host());
        assertEquals("Host: shop.example.com", resolved.template().headerLines().getFirst());
        assertEquals("shop.example.com", resolved.sni());
    }

    @Test
    void keepHostAndCustomSniWithPipe() {
        TargetRule rule = rule("", "http://{{node}}:8080", false, HostMode.KEEP, "", SniMode.CUSTOM, "x");
        assertThrows(IllegalArgumentException.class, () -> rule.resolve(DEV, Map.of("node", "n7")),
                "SNI over plain http is refused");
        TargetRule https = rule("", "{{url | urlOrigin}}", false, HostMode.KEEP, "", SniMode.CUSTOM, "{{front}}");
        TargetRule.Resolved resolved = https.resolve(DEV, Map.of("url", "https://n7.eu.example.com/a", "front", "cdn.example.net"));
        assertEquals("n7.eu.example.com", resolved.template().host());
        assertEquals("api.dev.example.com", host(resolved.template()), "Host kept from the template");
        assertEquals("cdn.example.net", resolved.sni());
    }

    @Test
    void blankConnectOnlyChangesHost() {
        TargetRule rule = rule("", "", false, HostMode.CUSTOM, "vhost.internal", SniMode.DEFAULT, "");
        TargetRule.Resolved resolved = rule.resolve(DEV, Map.of());
        assertEquals("api.dev.example.com", resolved.template().host());
        assertEquals("vhost.internal", host(resolved.template()));
    }

    @Test
    void explicitHostLineInTemplateIsReplaced() {
        StoredRequestTemplate withHost = new StoredRequestTemplate("GET", "https", "a.test", 443, "/",
                List.of("Host: a.test", "X: 1"), "");
        TargetRule.Resolved resolved = rule("", "https://b.test", false, HostMode.FOLLOW_CONNECT, "", SniMode.DEFAULT, "")
                .resolve(withHost, Map.of());
        assertEquals(List.of("X: 1"), resolved.template().headerLines());
        TargetRule.Resolved kept = rule("", "https://b.test", false, HostMode.KEEP, "", SniMode.DEFAULT, "")
                .resolve(withHost, Map.of());
        assertEquals(List.of("Host: a.test", "X: 1"), kept.template().headerLines());
    }

    @Test
    void failuresNameTheProblemWithoutEchoingValues() {
        TargetRule missing = rule("", "https://{{node}}", false, HostMode.FOLLOW_CONNECT, "", SniMode.DEFAULT, "");
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class, () -> missing.resolve(DEV, Map.of()));
        assertTrue(error.getMessage().contains("node"), error.getMessage());

        TargetRule crlf = rule("", "", false, HostMode.CUSTOM, "{{h}}", SniMode.DEFAULT, "");
        error = assertThrows(IllegalArgumentException.class, () -> crlf.resolve(DEV, Map.of("h", "a.test\r\nX-Evil: 1")));
        assertFalse(error.getMessage().contains("Evil"), error.getMessage());

        for (String bad : List.of("ftp://x.test", "https://", "https://x.test:70000", "not a url"))
            assertThrows(IllegalArgumentException.class,
                    () -> rule("", bad, false, HostMode.FOLLOW_CONNECT, "", SniMode.DEFAULT, "").resolve(DEV, Map.of()), bad);
        assertThrows(IllegalArgumentException.class, () -> rule("", "", false, HostMode.KEEP, "", SniMode.CUSTOM, "a.test:443")
                .resolve(DEV, Map.of()));
    }

    @Test
    void schemelessConnectUsesTemplateScheme() {
        TargetRule.Resolved resolved = rule("", "prod.example.com:9443", false, HostMode.FOLLOW_CONNECT, "", SniMode.DEFAULT, "")
                .resolve(DEV, Map.of());
        assertEquals("https", resolved.template().scheme());
        assertEquals(9443, resolved.template().port());
    }

    @Test
    void variableKeysAndValidation() {
        TargetRule rule = rule("re:(", "https://{{a}}/{{b | urlHost}}", false, HostMode.CUSTOM, "{{c}}", SniMode.DEFAULT, "{{ignored}}");
        assertEquals(List.of("a", "b", "c"), rule.variableKeys());
        assertNotNull(rule.validate());
        assertFalse(rule.matches(DEV), "invalid regex never matches");
    }
}
