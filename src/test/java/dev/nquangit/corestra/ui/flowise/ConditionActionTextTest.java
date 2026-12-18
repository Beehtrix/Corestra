package dev.nquangit.corestra.ui.flowise;

import dev.nquangit.corestra.flow.control.ConditionMatchPolicy;
import dev.nquangit.corestra.flow.control.ConditionValueSource;
import dev.nquangit.corestra.flow.control.StepAction;
import dev.nquangit.corestra.flow.control.StepActionExecutionRecord;
import dev.nquangit.corestra.flow.control.StepActionStatus;
import dev.nquangit.corestra.flow.control.StepActionType;
import dev.nquangit.corestra.flow.control.StepCondition;
import dev.nquangit.corestra.flow.control.StepConditionActionRule;
import dev.nquangit.corestra.flow.control.StepConditionOperator;
import dev.nquangit.corestra.flow.control.StepConditionSource;
import dev.nquangit.corestra.flow.execution.ExecutionResult;
import dev.nquangit.corestra.flow.execution.StepExecutionRecord;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class ConditionActionTextTest {
    private static final Function<String, String> FLOWS = id -> id.equals("f2") ? "Refresh token" : null;

    static StepCondition when(StepConditionSource source, String selector, StepConditionOperator operator, String value) {
        return new StepCondition("c-" + source + operator, "c", true, source, selector, operator, ConditionValueSource.STATIC, value, false, false);
    }

    static StepAction then(StepActionType type, Map<String, String> parameters) {
        return new StepAction("a-" + type, type.name(), true, type, parameters);
    }

    static StepConditionActionRule rule(ConditionMatchPolicy policy, List<StepCondition> conditions, List<StepAction> actions) {
        return new StepConditionActionRule("r", "Rule", true, policy, conditions, actions);
    }

    @Test void sentenceJoinsConditionsByPolicyAndListsActionsInOrder() {
        var rule = rule(ConditionMatchPolicy.ALL, List.of(when(StepConditionSource.RESPONSE_STATUS, "", StepConditionOperator.EQUALS, "401")),
                List.of(then(StepActionType.SLEEP, Map.of("seconds", "2")), then(StepActionType.RETRY_CURRENT_STEP, Map.of("maxAttempts", "2"))));
        assertEquals("If status = 401 → Sleep 2s, Retry step (max 2)", ConditionActionText.line(rule, FLOWS));

        var any = rule(ConditionMatchPolicy.ANY, List.of(
                        when(StepConditionSource.RESPONSE_HEADER, "Location", StepConditionOperator.CONTAINS, "/login"),
                        when(StepConditionSource.RESPONSE_JSON_PATH, "$.a", StepConditionOperator.EXISTS, "")),
                List.of(then(StepActionType.RETRY_FLOW_FROM_START, Map.of("maxAttempts", "3")), then(StepActionType.BREAK_FLOW, Map.of())));
        assertEquals("If header Location contains /login or json $.a exists → Restart flow (max 3), Stop flow",
                ConditionActionText.line(any, FLOWS));

        var all = rule(ConditionMatchPolicy.ALL, List.of(
                        when(StepConditionSource.VARIABLE, "token", StepConditionOperator.NOT_EXISTS, ""),
                        when(StepConditionSource.RESPONSE_STATUS, "", StepConditionOperator.IN, "403,429")),
                List.of(then(StepActionType.TRIGGER_FLOW, Map.of("flowId", "f2"))));
        assertEquals("If var token missing and status in 403, 429 → Run flow \"Refresh token\"", ConditionActionText.line(all, FLOWS));
    }

    @Test void readableSourcesOperatorsNegationAndDefaults() {
        assertEquals("no response", ConditionActionText.condition(when(StepConditionSource.RESPONSE_STATUS, "", StepConditionOperator.NOT_EXISTS, "")));
        assertEquals("failure = timeout", ConditionActionText.condition(when(StepConditionSource.FAILURE_TYPE, "", StepConditionOperator.EQUALS, "TIMEOUT")));
        assertEquals("execution failed", ConditionActionText.condition(when(StepConditionSource.EXECUTION_FAILURE, "", StepConditionOperator.EQUALS, "true")));
        assertEquals("status ≥ 500", ConditionActionText.condition(when(StepConditionSource.RESPONSE_STATUS, "", StepConditionOperator.NUMERIC_GTE, "500")));
        assertEquals("body matches /err(or)?/", ConditionActionText.condition(when(StepConditionSource.RESPONSE_BODY, "", StepConditionOperator.MATCHES_REGEX, "err(or)?")));
        assertEquals("request form csrf ≠ x", ConditionActionText.condition(when(StepConditionSource.REQUEST_FORM_FIELD, "csrf", StepConditionOperator.NOT_EQUALS, "x")));
        var negated = new StepCondition("n", "n", true, StepConditionSource.RESPONSE_BODY, "", StepConditionOperator.CONTAINS,
                ConditionValueSource.VARIABLE, "expected", false, true);
        assertEquals("not body contains {{expected}}", ConditionActionText.condition(negated));

        var disabled = new StepCondition("d", "d", false, StepConditionSource.RESPONSE_BODY, "", StepConditionOperator.EXISTS,
                ConditionValueSource.STATIC, "", false, false);
        var offAction = new StepAction("o", "o", false, StepActionType.BREAK_FLOW, Map.of());
        assertEquals("If always → do nothing", ConditionActionText.line(rule(ConditionMatchPolicy.ALL, List.of(disabled), List.of(offAction)), FLOWS));
        assertEquals("Run flow (missing)", ConditionActionText.action(then(StepActionType.TRIGGER_FLOW, Map.of("flowId", "gone")), FLOWS));
        assertEquals("Sleep 1s", ConditionActionText.action(then(StepActionType.SLEEP, Map.of()), FLOWS));
    }

    @Test void lastRunCountsFiringsReportsFailuresAndNotMatched() {
        var rule = rule(ConditionMatchPolicy.ALL, List.of(), List.of(then(StepActionType.SLEEP, Map.of()), then(StepActionType.RETRY_CURRENT_STEP, Map.of())));
        var step = new StepExecutionRecord("s", "", "", 401, true, "", 1, 2, Map.of());
        assertNull(ConditionActionText.lastRun(rule, "s", null));
        assertNull(ConditionActionText.lastRun(rule, "other", ExecutionResult.success("f", "F", List.of(step))));
        assertEquals(new ConditionActionText.LastRun(ConditionActionText.Outcome.NOT_MATCHED, "not matched"),
                ConditionActionText.lastRun(rule, "s", ExecutionResult.success("f", "F", List.of(step))));
        var fired = List.of(record("a-SLEEP", StepActionStatus.COMPLETED), record("a-RETRY_CURRENT_STEP", StepActionStatus.COMPLETED),
                record("a-SLEEP", StepActionStatus.COMPLETED), record("a-RETRY_CURRENT_STEP", StepActionStatus.COMPLETED));
        assertEquals("fired ×2", ConditionActionText.lastRun(rule, "s",
                ExecutionResult.success("f", "F", List.of(step), fired, null, "COMPLETED")).text());
        var failed = List.of(record("a-SLEEP", StepActionStatus.COMPLETED), record("a-RETRY_CURRENT_STEP", StepActionStatus.FAILED));
        assertEquals(ConditionActionText.Outcome.FAILED, ConditionActionText.lastRun(rule, "s",
                ExecutionResult.failure("f", "F", List.of(step), failed, "boom", null)).outcome());
    }

    @Test void stepHintShowsTheFirstEnabledRule() {
        var first = rule(ConditionMatchPolicy.ALL, List.of(when(StepConditionSource.RESPONSE_STATUS, "", StepConditionOperator.EQUALS, "401")), List.of());
        assertEquals("", ConditionActionText.stepHint(List.of()));
        assertEquals("⑂ If status = 401", ConditionActionText.stepHint(List.of(first)));
        assertEquals("⑂ If status = 401 +1", ConditionActionText.stepHint(List.of(first, first.copyAs("r2", "Two", true))));
    }

    private static StepActionExecutionRecord record(String actionId, StepActionStatus status) {
        return new StepActionExecutionRecord("f", "s", "r", actionId, StepActionType.SLEEP, status, "", 1, 2);
    }
}
