package dev.nquangit.corestra.ui.flowise.highlight;

import dev.nquangit.corestra.flow.FlowDefinition;
import dev.nquangit.corestra.flow.FlowRuleSet;
import dev.nquangit.corestra.flow.FlowStep;
import dev.nquangit.corestra.flow.StoredRequestTemplate;
import dev.nquangit.corestra.flow.rule.ExtractRule;
import dev.nquangit.corestra.flow.rule.InjectRule;
import dev.nquangit.corestra.http.extract.HttpMessageSnapshot;
import dev.nquangit.corestra.ui.flowise.highlight.RuleHighlighter.Kind;
import dev.nquangit.corestra.ui.flowise.highlight.RuleHighlighter.Result;
import dev.nquangit.corestra.ui.flowise.highlight.RuleHighlighter.Span;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RuleHighlighterTest {

    static ExtractRule ex(String var, ExtractRule.ExtractorType type, String selector) {
        return new ExtractRule("e-" + var, var, true, ExtractRule.SourceSide.RESPONSE, type, selector, var, List.of());
    }

    static ExtractRule regex(String var, String pattern, ExtractRule.RegexSource source) {
        return new ExtractRule("e-" + var, var, true, ExtractRule.SourceSide.RESPONSE, ExtractRule.ExtractorType.REGEX,
                pattern, var, List.of(), source, 1);
    }

    static InjectRule inj(String var, InjectRule.Target target, String selector) {
        return new InjectRule("i-" + var, var, true, target, selector, InjectRule.ValueSourceType.VARIABLE, var, "",
                InjectRule.WriteStrategy.OVERWRITE);
    }

    private static String covered(Result result, Span span) {
        return result.text().substring(span.start(), span.end());
    }

    static Span only(Result result, String var) {
        List<Span> spans = result.spans().stream().filter(s -> var.equals(s.variable())).toList();
        assertEquals(1, spans.size(), "spans for " + var + ": " + spans);
        return spans.getFirst();
    }

    @Test
    void responseExtractsPointAtTheValuesTheRuntimeReadsWithoutJsonQuotes() {
        HttpMessageSnapshot response = new HttpMessageSnapshot("HTTP/2 200 OK",
                List.of("Location: https://app.example.com/callback?code=SplxlOB&state=x8K",
                        "Set-Cookie: IDPSESSION=7c1e0b44; Path=/; Secure",
                        "Content-Type: application/json"),
                "{\n  \"access_token\": \"eyJhbGc.x.y\",\n  \"nested\": {\"csrf\": \"f3a9\"},\n  \"n\": 42\n}");
        Result result = RuleHighlighter.highlight(response, List.of(
                regex("code", "code=([^&\\s]+)", ExtractRule.RegexSource.HEADERS),
                ex("IDPSESSION", ExtractRule.ExtractorType.COOKIE, "IDPSESSION"),
                ex("access_token", ExtractRule.ExtractorType.JSON_PATH, "access_token"),
                ex("csrf", ExtractRule.ExtractorType.JSON_PATH, "$..csrf"),
                ex("n", ExtractRule.ExtractorType.JSON_PATH, "n"),
                ex("status", ExtractRule.ExtractorType.STATUS_CODE, ""),
                ex("ctype", ExtractRule.ExtractorType.HEADER, "Content-Type"),
                ex("gone", ExtractRule.ExtractorType.HEADER, "X-Missing")), List.of(), Map.of());

        assertFalse(result.text().contains("\r"), "display text uses LF");
        assertNull(result.notice());
        Span code = only(result, "code");
        assertEquals("SplxlOB", covered(result, code));
        assertEquals("SplxlOB", code.value());
        assertEquals(Kind.EXTRACT, code.kind());
        assertEquals("7c1e0b44", covered(result, only(result, "IDPSESSION")));
        assertEquals("eyJhbGc.x.y", covered(result, only(result, "access_token")));
        assertEquals("eyJhbGc.x.y", only(result, "access_token").value());
        assertEquals("f3a9", covered(result, only(result, "csrf")));
        assertEquals("42", covered(result, only(result, "n")));
        assertEquals("200", covered(result, only(result, "status")));
        assertEquals("application/json", covered(result, only(result, "ctype")));
        assertEquals(Kind.NO_MATCH, only(result, "gone").kind());
        assertEquals(result.text().indexOf('{'), result.bodyStart());
    }

    @Test
    void regexOverBodyAndFullMessageMapsBackToTheRawText() {
        HttpMessageSnapshot response = new HttpMessageSnapshot("HTTP/1.1 200 OK", List.of("Content-Type: text/html"),
                "<form>\r\n<input type=\"hidden\" name=\"_csrf\" value=\"f3a9c2\">\r\n</form>");
        Result result = RuleHighlighter.highlight(response, List.of(
                regex("_csrf", "name=\"_csrf\" value=\"([^\"]+)\"", ExtractRule.RegexSource.BODY),
                regex("full", "OK\\r\\nContent-Type: (\\w+)", ExtractRule.RegexSource.FULL_MESSAGE)), List.of(), Map.of());
        assertEquals("f3a9c2", covered(result, only(result, "_csrf")));
        assertEquals("text", covered(result, only(result, "full")));
    }

    @Test
    void injectsShowTargetLocationsValuesAndMissingVariables() {
        HttpMessageSnapshot request = new HttpMessageSnapshot("POST /oauth/token?state=old&x=1 HTTP/1.1",
                List.of("Host: idp.example", "Authorization: Bearer stale", "Cookie: a=1; IDPSESSION=old",
                        "Content-Type: application/x-www-form-urlencoded"),
                "grant_type=authorization_code&code=OLD&code_verifier=v");
        Result result = RuleHighlighter.highlight(request, List.of(), List.of(
                inj("access_token", InjectRule.Target.REQUEST_HEADER, "Authorization"),
                inj("state", InjectRule.Target.REQUEST_QUERY_PARAMETER, "state"),
                inj("code", InjectRule.Target.REQUEST_FORM_FIELD, "code"),
                inj("IDPSESSION", InjectRule.Target.REQUEST_COOKIE, "IDPSESSION"),
                inj("tenant", InjectRule.Target.REQUEST_HEADER, "X-Tenant"),
                inj("nonce", InjectRule.Target.REQUEST_QUERY_PARAMETER, "nonce"),
                inj("sid", InjectRule.Target.REQUEST_COOKIE, "sid"),
                inj("scope", InjectRule.Target.REQUEST_FORM_FIELD, "scope")),
                Map.of("access_token", "Bearer eyJ", "state", "x8K", "code", "Splx", "IDPSESSION", "7c1e",
                        "nonce", "n", "sid", "s", "scope", "openid"));

        Span bearer = only(result, "access_token");
        assertEquals("Bearer stale", covered(result, bearer));
        assertEquals("Bearer eyJ", bearer.value());
        assertEquals(Kind.INJECT, bearer.kind());
        assertEquals("old", covered(result, only(result, "state")));
        assertEquals("OLD", covered(result, only(result, "code")));
        assertEquals("old", covered(result, only(result, "IDPSESSION")));

        Span tenant = only(result, "tenant"); // header not in the template: its own phantom line after the headers
        assertTrue(tenant.insertion());
        assertTrue(tenant.ownLine());
        assertEquals("X-Tenant: {{tenant}}", tenant.phantom());
        assertEquals(Kind.INJECT_MISSING, tenant.kind());
        assertEquals(result.text().indexOf("\n\n"), tenant.start());

        Span nonce = only(result, "nonce"); // appended to the query, inline
        assertEquals("&nonce={{nonce}}", nonce.phantom());
        assertFalse(nonce.ownLine());
        assertEquals(result.text().indexOf(" HTTP/1.1"), nonce.start());

        Span sid = only(result, "sid"); // appended to the existing Cookie header
        assertEquals("; sid={{sid}}", sid.phantom());
        assertEquals(result.text().indexOf("IDPSESSION=old") + "IDPSESSION=old".length(), sid.start());

        Span scope = only(result, "scope");
        assertEquals("&scope={{scope}}", scope.phantom());
        assertEquals(result.text().length(), scope.start());
    }

    @Test
    void addedQueryCookieAndSigV4WithoutExistingPlaces() {
        HttpMessageSnapshot request = new HttpMessageSnapshot("GET /cb HTTP/1.1", List.of("Host: app"), "");
        InjectRule sigv4 = new InjectRule("i-sig", "sign", true, InjectRule.Target.REQUEST_AWS_SIGV4, "",
                InjectRule.ValueSourceType.STATIC, "", "accessKey=AK\nsecretKey=SK\nregion=us-east-1\nservice=s3",
                InjectRule.WriteStrategy.OVERWRITE);
        Result result = RuleHighlighter.highlight(request, List.of(), List.of(
                inj("code", InjectRule.Target.REQUEST_QUERY_PARAMETER, "code"),
                inj("sid", InjectRule.Target.REQUEST_COOKIE, "sid"), sigv4), Map.of("code", "c", "sid", "s"));
        assertEquals("?code={{code}}", only(result, "code").phantom());
        Span cookie = only(result, "sid");
        assertEquals("Cookie: sid={{sid}}", cookie.phantom());
        assertTrue(cookie.ownLine());
        List<Span> sig = result.spans().stream().filter(s -> "i-sig".equals(s.ruleId())).toList();
        assertEquals(2, sig.size());
        assertTrue(sig.stream().allMatch(s -> s.insertion() && s.ownLine()));
        assertTrue(sig.getFirst().phantom().startsWith("Authorization: AWS4-HMAC-SHA256"));
        assertTrue(sig.get(1).phantom().startsWith("X-Amz-Date: "));
        assertFalse(sig.getFirst().value().contains("SK"), "never shows the signing secret");
    }

    @Test
    void jsonInjectFindsExistingFieldsAndQueriesWithoutQuotes() {
        HttpMessageSnapshot request = new HttpMessageSnapshot("POST /api HTTP/1.1", List.of("Content-Type: application/json"),
                "{\"order\":{\"id\":9912},\"items\":[{\"sku\":\"A\"},{\"sku\":\"B\"}]}");
        Result result = RuleHighlighter.highlight(request, List.of(), List.of(
                inj("orderId", InjectRule.Target.REQUEST_JSON_PATH, "order.id"),
                inj("sku", InjectRule.Target.REQUEST_JSON_PATH, "$.items[*].sku")), Map.of("orderId", "1"));
        assertEquals("9912", covered(result, only(result, "orderId")));
        List<Span> skus = result.spans().stream().filter(s -> "sku".equals(s.variable())).toList();
        assertEquals(List.of("A", "B"), skus.stream().map(s -> covered(result, s)).toList());
        assertEquals(Kind.INJECT_MISSING, skus.getFirst().kind());
    }

    @Test
    void jsonFieldsTheInjectorWouldCreateArePhantomsAfterTheLastMember() {
        String body = "{\"order\":{\"id\":9},\"note\":\"x\"}";
        HttpMessageSnapshot request = new HttpMessageSnapshot("POST /api HTTP/1.1", List.of("Content-Type: application/json"), body);
        Result result = RuleHighlighter.highlight(request, List.of(), List.of(
                inj("tenant", InjectRule.Target.REQUEST_JSON_PATH, "order.tenant"),
                inj("trace", InjectRule.Target.REQUEST_JSON_PATH, "meta.trace.id"),
                inj("none", InjectRule.Target.REQUEST_JSON_PATH, "$..nothing")), Map.of());
        Span tenant = only(result, "tenant");
        assertEquals("\"tenant\": {{tenant}}", tenant.phantom());
        assertTrue(tenant.ownLine());
        assertEquals(result.bodyStart() + body.indexOf("9}") + 1, tenant.start());
        Span trace = only(result, "trace");
        assertEquals("\"meta\": {\"trace\": {\"id\": {{trace}}}}", trace.phantom());
        assertEquals(result.bodyStart() + body.length() - 1, trace.start());
        assertEquals(Kind.NO_MATCH, only(result, "none").kind(), "queries never create");
    }

    @Test
    void formFieldOnNonFormBodyIsNoMatchLikeTheRuntimeSkip() {
        HttpMessageSnapshot request = new HttpMessageSnapshot("POST /api HTTP/1.1",
                List.of("Content-Type: application/json"), "{\"a\":1}");
        Result result = RuleHighlighter.highlight(request, List.of(),
                List.of(inj("code", InjectRule.Target.REQUEST_FORM_FIELD, "code")), Map.of("code", "1"));
        Span span = only(result, "code");
        assertEquals(Kind.NO_MATCH, span.kind());
        assertTrue(span.detail().contains("skipped"), span.detail());
    }

    @Test
    void bodiesOver512KbAreNotHighlightedAndSayWhy() {
        String body = "x".repeat(RuleHighlighter.MAX_BODY + 10);
        HttpMessageSnapshot response = new HttpMessageSnapshot("HTTP/1.1 200 OK", List.of("Content-Type: text/plain"), body);
        Result result = RuleHighlighter.highlight(response, List.of(ex("all", ExtractRule.ExtractorType.BODY_TEXT, "")),
                List.of(), Map.of());
        assertTrue(result.spans().isEmpty());
        assertNotNull(result.notice());
        assertTrue(result.notice().contains("512 KB"), result.notice());
        assertEquals(result.bodyStart() + RuleHighlighter.MAX_BODY, result.text().length());
    }

    @Test
    void forStepUsesEarlierSavedResponsesSharedRulesAndDefaults() {
        StoredRequestTemplate login = new StoredRequestTemplate("POST", "https", "idp", 443, "/login", List.of(), "");
        StoredRequestTemplate api = new StoredRequestTemplate("GET", "https", "api", 443, "/me", List.of("Host: api"), "");
        String saved = Base64.getEncoder().encodeToString(
                "HTTP/1.1 200 OK\r\nContent-Type: application/json\r\n\r\n{\"token\":\"T1\"}".getBytes(StandardCharsets.UTF_8));
        FlowStep first = new FlowStep("s1", "login", true, "", login, List.of(ex("token", ExtractRule.ExtractorType.JSON_PATH, "token")),
                List.of(), List.of(), FlowStep.StepErrorStrategy.FAIL_FLOW).withLastResponseRaw(saved);
        FlowStep second = new FlowStep("s2", "me", true, "", api, List.of(), List.of(), List.of(), FlowStep.StepErrorStrategy.FAIL_FLOW);
        InjectRule shared = inj("token", InjectRule.Target.REQUEST_HEADER, "Authorization");
        FlowDefinition flow = new FlowDefinition("f", "flow", "", true, List.of(first, second),
                new FlowRuleSet(List.of(), List.of(shared)), null, null);

        var both = RuleHighlighter.forStep(flow, second,
                new HttpMessageSnapshot("GET /me HTTP/1.1", List.of("Host: api"), ""),
                new HttpMessageSnapshot("HTTP/1.1 200 OK", List.of(), ""));
        Span token = only(both.request(), "token");
        assertEquals(Kind.INJECT, token.kind());
        assertEquals("T1", token.value());
        assertEquals("Authorization: {{token}}", token.phantom());
        assertTrue(both.response().spans().isEmpty());
    }
}
