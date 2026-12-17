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
}
