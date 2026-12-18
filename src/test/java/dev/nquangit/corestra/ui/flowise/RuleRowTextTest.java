package dev.nquangit.corestra.ui.flowise;

import dev.nquangit.corestra.flow.rule.ExtractRule;
import dev.nquangit.corestra.flow.rule.ExtractRule.ExtractorType;
import dev.nquangit.corestra.flow.rule.ExtractRule.RegexSource;
import dev.nquangit.corestra.flow.rule.ExtractRule.SourceSide;
import dev.nquangit.corestra.flow.rule.InjectRule;
import dev.nquangit.corestra.flow.rule.InjectRule.Target;
import dev.nquangit.corestra.flow.rule.InjectRule.ValueSourceType;
import dev.nquangit.corestra.flow.rule.InjectRule.WriteStrategy;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RuleRowTextTest {

    static ExtractRule extract(String name, SourceSide side, ExtractorType type, String selector, String variable,
                               List<String> transforms, RegexSource source, Integer group) {
        return new ExtractRule("e-" + name, name, true, side, type, selector, variable, transforms, source, group, null);
    }

    static InjectRule inject(String name, Target target, String selector, ValueSourceType source, String key,
                             String value, WriteStrategy strategy, List<String> transforms) {
        return new InjectRule("i-" + name, name, true, target, selector, source, key, value, strategy, transforms, null);
    }

    @Test void extractTitlesSayWhatIsSavedFromWhere() {
        assertEquals("AccessToken ← JSON pointer:/AccessToken", RuleRowText.title(extract("tok", SourceSide.RESPONSE,
                ExtractorType.JSON_PATH, "pointer:/AccessToken", "AccessToken", List.of(), null, null)));
        assertEquals("csrf ← Regex name=\"csrf\" value=\"([^\"]+)\"", RuleRowText.title(extract("c", SourceSide.RESPONSE,
                ExtractorType.REGEX, "name=\"csrf\" value=\"([^\"]+)\"", "csrf", List.of(), RegexSource.BODY, 1)));
        assertEquals("sid ← Header Set-Cookie", RuleRowText.title(extract("s", SourceSide.RESPONSE,
                ExtractorType.HEADER, "Set-Cookie", "sid", List.of(), null, null)));
        assertEquals("code ← Status code", RuleRowText.title(extract("st", SourceSide.RESPONSE,
                ExtractorType.STATUS_CODE, "", "code", List.of(), null, null)));
    }

    @Test void extractSubtitleListsNameSideRegexInputAndTransforms() {
        assertEquals("Get csrf · Response · Body / group 1 · urlDecode → trim", RuleRowText.subtitle(extract("Get csrf",
                SourceSide.RESPONSE, ExtractorType.REGEX, "x(.+)", "csrf", List.of("urlDecode", "trim"), RegexSource.BODY, 1)));
        assertEquals("tok · Request", RuleRowText.subtitle(extract("tok", SourceSide.REQUEST,
                ExtractorType.HEADER, "Authorization", "t", List.of(), null, null)));
    }

    @Test void injectTitlesUseReadableTargetsAndValues() {
        assertEquals("Query RefreshToken = {{auth.RefreshToken}}", RuleRowText.title(inject("r", Target.REQUEST_QUERY_PARAMETER,
                "RefreshToken", ValueSourceType.VARIABLE, "auth.RefreshToken", "", WriteStrategy.OVERWRITE, List.of())));
        assertEquals("Header Host = apis.example.com", RuleRowText.title(inject("h", Target.REQUEST_HEADER,
                "Host", ValueSourceType.STATIC, "", "apis.example.com", WriteStrategy.OVERWRITE, List.of())));
        assertEquals("Regex prep → \"\"", RuleRowText.title(inject("p", Target.REQUEST_REGEX_REPLACEMENT,
                "prep", ValueSourceType.STATIC, "", "", WriteStrategy.OVERWRITE, List.of())));
        assertEquals("Remove header X-Foo", RuleRowText.title(inject("x", Target.REQUEST_REMOVE_HEADER,
                "X-Foo", ValueSourceType.STATIC, "", "", WriteStrategy.OVERWRITE, List.of())));
        assertEquals("AWS SigV4", RuleRowText.title(inject("sig", Target.REQUEST_AWS_SIGV4,
                "", ValueSourceType.STATIC, "", "region=eu-west-1\nservice=s3", WriteStrategy.OVERWRITE, List.of())));
        assertEquals("Body = a ⏎ b", RuleRowText.title(inject("b", Target.REQUEST_RAW_BODY_REPLACE,
                "", ValueSourceType.STATIC, "", "a\nb", WriteStrategy.OVERWRITE, List.of())));
    }

    @Test void injectSubtitleShowsSourceTransformsAndOnlyANonDefaultStrategy() {
        assertEquals("Set UA · Static value", RuleRowText.subtitle(inject("Set UA", Target.REQUEST_HEADER,
                "User-Agent", ValueSourceType.STATIC, "", "x", WriteStrategy.OVERWRITE, List.of())));
        assertEquals("tok · Variable · base64Encode · Skip if present", RuleRowText.subtitle(inject("tok", Target.REQUEST_HEADER,
                "X-T", ValueSourceType.VARIABLE, "t", "", WriteStrategy.SKIP_IF_PRESENT, List.of("base64Encode"))));
        assertEquals("sig", RuleRowText.subtitle(inject("sig", Target.REQUEST_AWS_SIGV4,
                "", ValueSourceType.STATIC, "", "region=x", WriteStrategy.OVERWRITE, List.of())));
    }

    @Test void detailsListEveryFieldUntruncated() {
        String extract = RuleRowText.details(extract("Get csrf", SourceSide.RESPONSE, ExtractorType.REGEX, "x(.+)", "csrf",
                List.of(), RegexSource.HEADERS, 1)).toString();
        assertTrue(extract.contains("Response · Regex · Start line + headers / group 1"), extract);
        assertTrue(extract.contains("{{csrf}}") && extract.contains("x(.+)") && extract.contains("none"), extract);
        String inject = RuleRowText.details(inject("tok", Target.REQUEST_HEADER, "Authorization", ValueSourceType.TEMPLATE, "",
                "Bearer {{auth.token}}", WriteStrategy.APPEND, List.of())).toString();
        assertTrue(inject.contains("Header Authorization") && inject.contains("Template: Bearer {{auth.token}}")
                && inject.contains("Append"), inject);
    }

    @Test void flowSettingsNoteUsesReadableTargets() {
        assertEquals("Header Host", RuleRowText.targetText(inject("h", Target.REQUEST_HEADER, "Host",
                ValueSourceType.STATIC, "", "x", WriteStrategy.OVERWRITE, List.of())));
    }

    @Test void extractLinesReadAsOneSentenceForEveryType() {
        assertEquals("code ← header Location · urlDecode", RuleRowText.line(extract("c", SourceSide.RESPONSE, ExtractorType.HEADER,
                "Location", "code", List.of("urlDecode"), null, null)));
        assertEquals("sid ← cookie session", RuleRowText.line(extract("s", SourceSide.RESPONSE, ExtractorType.COOKIE,
                "session", "sid", List.of(), null, null)));
        assertEquals("token ← json $.data.token · trim → base64Decode", RuleRowText.line(extract("t", SourceSide.RESPONSE,
                ExtractorType.JSON_PATH, "$.data.token", "token", List.of("trim", "base64Decode"), null, null)));
        assertEquals("csrf ← /name=\"csrf\" value=\"(.+?)\"/", RuleRowText.line(extract("r", SourceSide.RESPONSE, ExtractorType.REGEX,
                "name=\"csrf\" value=\"(.+?)\"", "csrf", List.of(), RegexSource.BODY, 1)));
        assertEquals("loc ← /Location: (.+)/ in headers", RuleRowText.line(extract("h", SourceSide.RESPONSE, ExtractorType.REGEX,
                "Location: (.+)", "loc", List.of(), RegexSource.HEADERS, 1)));
        assertEquals("all ← request /x/ in message", RuleRowText.line(extract("m", SourceSide.REQUEST, ExtractorType.REGEX,
                "x", "all", List.of(), RegexSource.FULL_MESSAGE, null)));
        assertEquals("body ← body text", RuleRowText.line(extract("b", SourceSide.RESPONSE, ExtractorType.BODY_TEXT, "", "body", List.of(), null, null)));
        assertEquals("raw ← body (raw)", RuleRowText.line(extract("b", SourceSide.RESPONSE, ExtractorType.BODY_RAW, "", "raw", List.of(), null, null)));
        assertEquals("b64 ← body (raw) · base64Encode", RuleRowText.line(extract("b", SourceSide.RESPONSE, ExtractorType.BODY_BASE64, "", "b64", List.of(), null, null)));
        assertEquals("code ← status", RuleRowText.line(extract("s", SourceSide.RESPONSE, ExtractorType.STATUS_CODE, "", "code", List.of(), null, null)));
        assertEquals("ua ← request header User-Agent", RuleRowText.line(extract("u", SourceSide.REQUEST, ExtractorType.HEADER,
                "User-Agent", "ua", List.of(), null, null)));
    }

    @Test void injectLinesReadAsOneSentenceForEveryTarget() {
        assertEquals("Header Authorization = Bearer {{token}}", RuleRowText.line(inject("a", Target.REQUEST_HEADER, "Authorization",
                ValueSourceType.TEMPLATE, "", "Bearer {{token}}", WriteStrategy.OVERWRITE, List.of())));
        assertEquals("Cookie sid = {{sid}}", RuleRowText.line(inject("c", Target.REQUEST_COOKIE, "sid", ValueSourceType.VARIABLE,
                "sid", "", WriteStrategy.OVERWRITE, List.of())));
        assertEquals("Query code = {{code}} · urlEncode", RuleRowText.line(inject("q", Target.REQUEST_QUERY_PARAMETER, "code",
                ValueSourceType.VARIABLE, "code", "", WriteStrategy.OVERWRITE, List.of("urlEncode"))));
        assertEquals("Form csrf = {{csrf}}", RuleRowText.line(inject("f", Target.REQUEST_FORM_FIELD, "csrf", ValueSourceType.VARIABLE,
                "csrf", "", WriteStrategy.OVERWRITE, List.of())));
        assertEquals("JSON $.user.id = 42", RuleRowText.line(inject("j", Target.REQUEST_JSON_PATH, "$.user.id", ValueSourceType.STATIC,
                "", "42", WriteStrategy.OVERWRITE, List.of())));
        assertEquals("Regex id=(\\d+) → {{id}}", RuleRowText.line(inject("r", Target.REQUEST_REGEX_REPLACEMENT, "id=(\\d+)",
                ValueSourceType.VARIABLE, "id", "", WriteStrategy.OVERWRITE, List.of())));
        assertEquals("Full regex Host: .+ → Host: x", RuleRowText.line(inject("r", Target.REQUEST_FULL_REGEX_REPLACEMENT, "Host: .+",
                ValueSourceType.STATIC, "", "Host: x", WriteStrategy.OVERWRITE, List.of())));
        assertEquals("Append body = &a=1", RuleRowText.line(inject("ab", Target.REQUEST_RAW_BODY_APPEND, "", ValueSourceType.STATIC,
                "", "&a=1", WriteStrategy.OVERWRITE, List.of())));
        assertEquals("Body = {{payload}}", RuleRowText.line(inject("b", Target.REQUEST_RAW_BODY_REPLACE, "", ValueSourceType.VARIABLE,
                "payload", "", WriteStrategy.OVERWRITE, List.of())));
        assertEquals("Remove header X-Debug", RuleRowText.line(inject("x", Target.REQUEST_REMOVE_HEADER, "X-Debug", ValueSourceType.STATIC,
                "", "", WriteStrategy.OVERWRITE, List.of())));
        assertEquals("AWS SigV4 · s3 us-east-1", RuleRowText.line(inject("sig", Target.REQUEST_AWS_SIGV4, "", ValueSourceType.STATIC, "",
                "accessKey=AKIA\nsecretKey=hidden\nregion=us-east-1\nservice=s3", WriteStrategy.OVERWRITE, List.of())));
        assertEquals("Header X = (ask when sending)", RuleRowText.line(inject("i", Target.REQUEST_HEADER, "X", ValueSourceType.INTERACTIVE,
                "", "", WriteStrategy.OVERWRITE, List.of())));
        assertEquals("Header Accept = a/b · Append", RuleRowText.line(inject("ap", Target.REQUEST_HEADER, "Accept", ValueSourceType.STATIC,
                "", "a/b", WriteStrategy.APPEND, List.of())));
    }

    @Test void tooltipsListEveryFieldOnItsOwnLineAndSigV4NeverShowsTheSecretInTheRow() {
        String tip = RuleRowText.tooltip(extract("Get csrf", SourceSide.RESPONSE, ExtractorType.REGEX, "x(.+)", "csrf", List.of(), RegexSource.BODY, 1));
        assertTrue(tip.startsWith("Rule: Get csrf\n"), tip);
        assertTrue(tip.contains("\nSaves to: {{csrf}}"), tip);
        assertTrue(!RuleRowText.line(inject("sig", Target.REQUEST_AWS_SIGV4, "", ValueSourceType.STATIC, "",
                "accessKey=AKIA\nsecretKey=hidden\nregion=r\nservice=s", WriteStrategy.OVERWRITE, List.of())).contains("hidden"));
    }

    @Test void missingVariablesIgnoreEarlierExtractsDefaultsAndRunContextScopes() {
        var producer = dev.nquangit.corestra.ui.flowise.FlowisePerformanceTest.flow("a").steps().getFirst()
                .withExtractRules(List.of(extract("t", SourceSide.RESPONSE, ExtractorType.HEADER, "X", "token", List.of(), null, null)));
        var use = inject("u", Target.REQUEST_HEADER, "Authorization", ValueSourceType.TEMPLATE, "",
                "{{token}} {{csrf}} {{fallback}} {{credentials.user}} {{totp:auth.secret}}", WriteStrategy.OVERWRITE, List.of());
        var consumer = dev.nquangit.corestra.ui.flowise.FlowisePerformanceTest.flow("b").steps().getFirst().withInjectRules(List.of(use));
        var flow = new dev.nquangit.corestra.flow.FlowDefinition("f", "F", "", true, List.of(producer, consumer),
                dev.nquangit.corestra.flow.FlowRuleSet.empty().withDefaultVariables(java.util.Map.of("fallback", "x")), null, null);
        assertEquals(List.of("csrf"), RuleRowText.missingVariables(flow, consumer, use));
        assertEquals(List.of("token", "csrf"), RuleRowText.missingVariables(flow, producer, use), "nothing runs before the first step");
        var off = flow.steps().getFirst().withEnabled(false);
        var disabled = new dev.nquangit.corestra.flow.FlowDefinition("f", "F", "", true, List.of(off, consumer), flow.rules(), null, null);
        assertEquals(List.of("token", "csrf"), RuleRowText.missingVariables(disabled, consumer, use), "a disabled step produces nothing");
    }
}
