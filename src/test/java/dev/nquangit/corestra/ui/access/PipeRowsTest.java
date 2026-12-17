package dev.nquangit.corestra.ui.access;

import dev.nquangit.corestra.access.evaluate.IndicatorType;
import dev.nquangit.corestra.access.evaluate.MaskingRule;
import dev.nquangit.corestra.access.evaluate.ResponseIndicator;
import dev.nquangit.corestra.access.evaluate.SensitiveFieldRule;
import dev.nquangit.corestra.access.postcheck.PostCheckAssertion;
import dev.nquangit.corestra.access.postcheck.PostCheckAssertionType;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PipeRowsTest {
    @Test
    void indicatorTextFromTheOldPrinterRoundTripsUnchanged() {
        String text = EvaluationProfileFormModel.indicatorsText(List.of(
                new ResponseIndicator("a", "ok flag", true, IndicatorType.JSON_PATH_EQUALS, "success", "true"),
                new ResponseIndicator("b", "STATUS_CODE_IN", true, IndicatorType.STATUS_CODE_IN, "", "200")));

        PipeRows.Parsed parsed = PipeRows.parse(EvaluationProfilesPanel.INDICATORS, text);

        assertTrue(parsed.ok(), parsed.errors().toString());
        assertEquals(List.of("JSON_PATH_EQUALS", "success", "true", "ok flag"), parsed.rows().get(0));
        assertEquals(text, PipeRows.print(EvaluationProfilesPanel.INDICATORS, parsed.rows()));
    }

    @Test
    void sensitiveAndMaskingTextRoundTripUnchanged() {
        String sensitive = EvaluationProfileFormModel.sensitiveRulesText(List.of(
                new SensitiveFieldRule("s", "SSN", true, "user.ssn"), new SensitiveFieldRule("t", "$.a", true, "$.a")));
        String masking = EvaluationProfileFormModel.maskingRulesText(List.of(
                new MaskingRule("m", "Masked SSN", true, "user.ssn", "\\*+")));

        assertEquals(sensitive, PipeRows.print(EvaluationProfilesPanel.SENSITIVE,
                PipeRows.parse(EvaluationProfilesPanel.SENSITIVE, sensitive).rows()));
        assertEquals(masking, PipeRows.print(EvaluationProfilesPanel.MASKING,
                PipeRows.parse(EvaluationProfilesPanel.MASKING, masking).rows()));
    }

    @Test
    void assertionTextRoundTripsAndStillParses() {
        List<PostCheckAssertion> assertions = List.of(
                new PostCheckAssertion("1", "x", true, PostCheckAssertionType.values()[0], "$.id", "5", false),
                new PostCheckAssertion("2", "y", true, PostCheckAssertionType.values()[0], "a b", "", true));
        String text = MatrixPanel.assertionsText(assertions);

        PipeRows.Parsed parsed = PipeRows.parse(MatrixPanel.ASSERTIONS, text);

        assertTrue(parsed.ok());
        assertEquals("true", parsed.rows().get(1).get(3));
        String printed = PipeRows.print(MatrixPanel.ASSERTIONS, parsed.rows());
        assertEquals(text, printed);
        assertEquals(2, MatrixPanel.parseAssertions(printed, 1).size());
    }

    @Test
    void invalidLinesAreReportedWithTheirPosition() {
        PipeRows.Parsed parsed = PipeRows.parse(EvaluationProfilesPanel.INDICATORS,
                "STATUS_CODE_IN||200|ok\n\nNOPE|x");

        assertFalse(parsed.ok());
        assertEquals(List.of("Line 3: unknown type 'NOPE'"), parsed.errors());
        assertEquals(2, parsed.rows().size(), "rows are kept so the text view can show them");
    }

    @Test
    void cellsThatWouldBreakTheFormatAreRefused() {
        assertEquals("'|' cannot be used in a value",
                PipeRows.cellError(EvaluationProfilesPanel.INDICATORS, 1, "a|b"));
        assertEquals("';' cannot be used in a value", PipeRows.cellError(MatrixPanel.ASSERTIONS, 1, "a;b"));
        assertNull(PipeRows.cellError(MatrixPanel.ASSERTIONS, 1, "$.items[0]"));
        assertEquals(List.of("Row 1 · Expected: '|' cannot be used in a value"), PipeRows.errors(
                EvaluationProfilesPanel.INDICATORS, List.of(List.of("STATUS_CODE_IN", "", "2|0", ""))));
    }

    @Test
    void blankRowsAreDroppedAndShortLinesPadded() {
        PipeRows.Parsed parsed = PipeRows.parse(EvaluationProfilesPanel.SENSITIVE, " user.ssn \n\n");
        assertEquals(List.of(List.of("user.ssn", "")), parsed.rows());
        assertEquals("user.ssn|", PipeRows.print(EvaluationProfilesPanel.SENSITIVE,
                List.of(parsed.rows().get(0), List.of("", ""))));
        assertEquals("", PipeRows.print(EvaluationProfilesPanel.SENSITIVE, List.of()));
    }
}
