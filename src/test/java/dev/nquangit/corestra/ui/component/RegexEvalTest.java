package dev.nquangit.corestra.ui.component;

import org.junit.jupiter.api.Test;

import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RegexEvalTest {
    @Test
    void compileReportsSyntaxErrorsWithoutThrowing() {
        RegexEval.Compiled bad = RegexEval.compile("(log|sign");
        assertFalse(bad.ok());
        assertTrue(bad.error().contains("position"), bad.error());
        assertEquals("Empty pattern", RegexEval.compile("").error());
        assertNull(RegexEval.compile("(?i)logout").error());
    }

    @Test
    void findAndMatchesModes() {
        Pattern p = RegexEval.compile("(?i)(log|sign)[-_]?(out|off)").pattern();
        RegexEval.Result find = RegexEval.test(p, "/api/Log-Out?x=1", RegexEval.Mode.FIND);
        assertTrue(find.matched());
        assertEquals(5, find.start());
        assertEquals(12, find.end());
        assertFalse(RegexEval.test(p, "/api/logout", RegexEval.Mode.MATCHES).matched());
        assertTrue(RegexEval.test(p, "signoff", RegexEval.Mode.MATCHES).matched());
        assertFalse(RegexEval.test(p, "/orders", RegexEval.Mode.FIND).matched());
        assertFalse(RegexEval.test(null, "x", RegexEval.Mode.FIND).matched());
    }

    @Test
    void catastrophicPatternsTimeOutInsteadOfHanging() {
        Pattern p = RegexEval.compile("(a+)+\\1!").pattern(); // backreference: no JDK memoization
        RegexEval.Result r = RegexEval.test(p, "a".repeat(30), RegexEval.Mode.FIND);
        assertTrue(r.timedOut());
        assertFalse(r.matched());
    }
}
