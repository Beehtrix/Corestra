package dev.nquangit.corestra.ui.flowise.highlight;

import dev.nquangit.corestra.flow.rule.ExtractRule;
import dev.nquangit.corestra.flow.rule.InjectRule;
import dev.nquangit.corestra.http.extract.HttpMessageSnapshot;
import dev.nquangit.corestra.ui.flowise.highlight.HighlightText.Display;
import dev.nquangit.corestra.ui.flowise.highlight.HighlightText.Placed;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static dev.nquangit.corestra.ui.flowise.highlight.RuleHighlighterTest.ex;
import static dev.nquangit.corestra.ui.flowise.highlight.RuleHighlighterTest.inj;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HighlightTextTest {

    private static String covered(Display display, Placed placed) {
        return display.text().substring(placed.start(), placed.end());
    }

    private static Placed of(Display display, String variable) {
        List<Placed> found = display.placed().stream().filter(p -> variable.equals(p.span().variable())).toList();
        assertEquals(1, found.size(), variable + ": " + found);
        return found.getFirst();
    }

    @Test
    void prettyPrintsJsonAndMapsEveryCharacterExactly() {
        String json = "{\"a\":{\"b\":[1,2,{}],\"s\":\"x{,}\\\"y\"},\"e\":[],\"n\":null}";
        int[] map = new int[json.length() + 1];
        String pretty = HighlightText.pretty(json, map);
        assertEquals("""
                {
                  "a": {
                    "b": [
                      1,
                      2,
                      {}
                    ],
                    "s": "x{,}\\"y"
                  },
                  "e": [],
                  "n": null
                }""", pretty);
        for (int i = 0; i < json.length(); i++) {
            if (!Character.isWhitespace(json.charAt(i))) assertEquals(json.charAt(i), pretty.charAt(map[i]), "char " + i);
        }
        assertEquals(pretty.length(), map[json.length()]);
    }

    @Test
    void spansFollowThePrettyPrintedBody() {
        HttpMessageSnapshot response = new HttpMessageSnapshot("HTTP/1.1 200 OK", List.of("Content-Type: application/json"),
                "{\"access_token\":\"eyJ.a.b\",\"user\":{\"id\":42,\"roles\":[\"admin\"]}}");
        var result = RuleHighlighter.highlight(response, List.of(
                ex("access_token", ExtractRule.ExtractorType.JSON_PATH, "access_token"),
                ex("id", ExtractRule.ExtractorType.JSON_PATH, "user.id"),
                ex("roles", ExtractRule.ExtractorType.JSON_PATH, "user.roles"),
                ex("ctype", ExtractRule.ExtractorType.HEADER, "Content-Type")), List.of(), Map.of());
        Display display = HighlightText.build(result, true);
        assertTrue(display.pretty());
        assertTrue(display.text().contains("\n  \"user\": {\n    \"id\": 42,"), display.text());
        assertEquals("eyJ.a.b", covered(display, of(display, "access_token")));
        assertEquals("42", covered(display, of(display, "id")));
        assertEquals("[\n      \"admin\"\n    ]", covered(display, of(display, "roles")));
        assertEquals("application/json", covered(display, of(display, "ctype")));

        Display raw = HighlightText.build(result, false);
        assertFalse(raw.pretty());
        assertEquals(result.text(), raw.text());
    }

    @Test
    void phantomHeaderIsItsOwnUnnumberedLineAndInlinePhantomsStayInline() {
        HttpMessageSnapshot request = new HttpMessageSnapshot("GET /cb?state=s HTTP/1.1",
                List.of("Host: app", "Authorization: Bearer x"), "");
        var result = RuleHighlighter.highlight(request, List.of(), List.of(
                inj("auth", InjectRule.Target.REQUEST_HEADER, "Authorization"),
                inj("tenant", InjectRule.Target.REQUEST_HEADER, "X-Tenant"),
                inj("code", InjectRule.Target.REQUEST_QUERY_PARAMETER, "code")), Map.of("auth", "Bearer y"));
        Display display = HighlightText.build(result, true);
        assertEquals("GET /cb?state=s&code={{code}} HTTP/1.1\nHost: app\nAuthorization: Bearer x\nX-Tenant: {{tenant}}\n\n",
                display.text());
        assertEquals("Bearer x", covered(display, of(display, "auth")));
        Placed tenant = of(display, "tenant");
        assertTrue(tenant.phantom());
        assertEquals("X-Tenant: {{tenant}}", covered(display, tenant));
        assertEquals("&code={{code}}", covered(display, of(display, "code")));
        assertArrayEquals(new int[] {1, 2, 3, 0, 4, 5}, display.lineNumbers(), Arrays.toString(display.lineNumbers()));
    }

    @Test
    void createdJsonFieldIsAnIndentedPhantomLineBeforeTheClosingBrace() {
        HttpMessageSnapshot request = new HttpMessageSnapshot("POST /api HTTP/1.1", List.of("Content-Type: application/json"),
                "{\"order\":{\"id\":9}}");
        var result = RuleHighlighter.highlight(request, List.of(), List.of(
                inj("orderId", InjectRule.Target.REQUEST_JSON_PATH, "order.id"),
                inj("tenant", InjectRule.Target.REQUEST_JSON_PATH, "order.tenant")), Map.of("orderId", "1", "tenant", "t"));
        Display display = HighlightText.build(result, true);
        String body = display.text().substring(display.text().indexOf("\n\n") + 2);
        assertEquals("{\n  \"order\": {\n    \"id\": 9\n    \"tenant\": {{tenant}}\n  }\n}", body);
        assertEquals("9", covered(display, of(display, "orderId")));
        assertEquals("\"tenant\": {{tenant}}", covered(display, of(display, "tenant")));
        int[] numbers = display.lineNumbers();
        assertEquals(0, numbers[numbers.length - 3], Arrays.toString(numbers));
    }

    @Test
    void searchFindsEveryCaseInsensitiveMatch() {
        assertEquals(List.of(List.of(0, 3), List.of(8, 11)),
                HighlightText.find("abc-xyz-ABC", "abc").stream().map(r -> List.of(r[0], r[1])).toList());
        assertTrue(HighlightText.find("abc", "").isEmpty());
    }
}
