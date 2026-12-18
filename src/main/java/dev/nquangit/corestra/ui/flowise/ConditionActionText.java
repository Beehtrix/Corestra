package dev.nquangit.corestra.ui.flowise;

import dev.nquangit.corestra.flow.control.ConditionMatchPolicy;
import dev.nquangit.corestra.flow.control.ConditionValueSource;
import dev.nquangit.corestra.flow.control.StepAction;
import dev.nquangit.corestra.flow.control.StepActionExecutionRecord;
import dev.nquangit.corestra.flow.control.StepActionStatus;
import dev.nquangit.corestra.flow.control.StepCondition;
import dev.nquangit.corestra.flow.control.StepConditionActionRule;
import dev.nquangit.corestra.flow.control.StepConditionOperator;
import dev.nquangit.corestra.flow.execution.ExecutionResult;
import dev.nquangit.corestra.flow.execution.FlowEngine;

import java.util.List;
import java.util.Locale;
import java.util.function.Function;

/**
 * Plain-text sentences for If/Then (condition &amp; action) rules, e.g. {@code If status = 401 → Sleep 2s, Retry step (max 2)}
 * (no Swing).
 */
final class ConditionActionText {
    /** Last-run result of one rule: how often it fired, or why it did not. */
    enum Outcome { FIRED, FAILED, NOT_MATCHED }

    /** The last-run pill: {@code text} plus its kind. */
    record LastRun(Outcome outcome, String text) {
    }

    private ConditionActionText() {
    }

    /** {@code If <conditions> → <actions>}; disabled conditions and actions are left out. */
    static String line(StepConditionActionRule rule, Function<String, String> flowName) {
        return "If " + conditions(rule) + " → " + actions(rule, flowName);
    }

    /** The enabled conditions joined by "and" (All) or "or" (Any); "always" when there is none. */
    static String conditions(StepConditionActionRule rule) {
        List<String> parts = rule.conditions().stream().filter(StepCondition::enabled).map(ConditionActionText::condition).toList();
        if (parts.isEmpty()) return "always";
        return String.join(rule.matchPolicy() == ConditionMatchPolicy.ANY ? " or " : " and ", parts);
    }

    /** The enabled actions in order, e.g. {@code Sleep 2s, Retry step (max 2)}; "do nothing" when there is none. */
    static String actions(StepConditionActionRule rule, Function<String, String> flowName) {
        List<String> parts = rule.actions().stream().filter(StepAction::enabled).map(action -> action(action, flowName)).toList();
        return parts.isEmpty() ? "do nothing" : String.join(", ", parts);
    }

    static String condition(StepCondition condition) {
        String text = switch (condition.source()) {
            case EXECUTION_FAILURE -> condition.operator() == StepConditionOperator.EQUALS && condition.expectedValueSource() == ConditionValueSource.STATIC
                    ? ("false".equalsIgnoreCase(condition.expectedValue().strip()) ? "execution succeeded" : "execution failed")
                    : compare("failed", condition);
            case FAILURE_TYPE -> compare("failure", condition, true);
            case ERROR_MESSAGE -> compare("error", condition);
            case RESPONSE_STATUS -> switch (condition.operator()) {
                case NOT_EXISTS -> "no response";
                case EXISTS -> "response received";
                default -> compare("status", condition);
            };
            case RESPONSE_HEADER -> compare("header " + condition.selector(), condition);
            case RESPONSE_BODY -> compare("body", condition);
            case RESPONSE_JSON_PATH -> compare("json " + condition.selector(), condition);
            case RESPONSE_FORM_FIELD -> compare("form " + condition.selector(), condition);
            case REQUEST_HEADER -> compare("request header " + condition.selector(), condition);
            case REQUEST_BODY -> compare("request body", condition);
            case REQUEST_JSON_PATH -> compare("request json " + condition.selector(), condition);
            case REQUEST_FORM_FIELD -> compare("request form " + condition.selector(), condition);
            case VARIABLE -> compare("var " + condition.selector(), condition);
            case RESPONSE_FULL_MESSAGE -> compare("response", condition);
            case REQUEST_FULL_MESSAGE -> compare("request", condition);
        };
        return (condition.negate() ? "not " : "") + text.replaceAll("\\R", " ⏎ ");
    }

    static String action(StepAction action, Function<String, String> flowName) {
        return switch (action.type()) {
            case BREAK_FLOW -> "Stop flow";
            case SLEEP -> "Sleep " + action.parameters().getOrDefault("seconds", "1") + "s";
            case RETRY_CURRENT_STEP -> "Retry step (max " + retries(action) + ")";
            case RETRY_FLOW_FROM_START -> "Restart flow (max " + retries(action) + ")";
            case TRIGGER_FLOW -> {
                String id = action.parameters().getOrDefault("flowId", "");
                String name = id.isBlank() ? null : flowName.apply(id);
                yield name == null ? "Run flow (missing)" : "Run flow \"" + name + "\"";
            }
        };
    }

    /**
     * What the rule did in {@code result} for step {@code stepId}: {@code fired ×N}, {@code action failed}, or
     * {@code not matched} when the step ran without firing it; null when the step did not run in that result.
     */
    static LastRun lastRun(StepConditionActionRule rule, String stepId, ExecutionResult result) {
        if (result == null || result.stepRecords().stream().noneMatch(record -> record.stepId().equals(stepId))) return null;
        List<StepActionExecutionRecord> records = result.actionRecords().stream()
                .filter(record -> record.stepId().equals(stepId) && record.ruleId().equals(rule.id())).toList();
        if (records.stream().anyMatch(record -> record.status() == StepActionStatus.FAILED))
            return new LastRun(Outcome.FAILED, "action failed");
        // One firing records each of its actions: count the firings by the first action seen.
        String first = records.isEmpty() ? null : records.getFirst().actionId();
        long fired = records.stream().filter(record -> record.actionId().equals(first)).count();
        return fired == 0 ? new LastRun(Outcome.NOT_MATCHED, "not matched") : new LastRun(Outcome.FIRED, "fired ×" + fired);
    }

    private static String retries(StepAction action) {
        return action.parameters().getOrDefault("maxAttempts", Integer.toString(FlowEngine.DEFAULT_RETRY_LIMIT));
    }

    private static String compare(String subject, StepCondition condition) {
        return compare(subject, condition, false);
    }

    private static String compare(String subject, StepCondition condition, boolean lowerValue) {
        String value = condition.expectedValueSource() == ConditionValueSource.VARIABLE
                ? "{{" + condition.expectedValue().strip() + "}}"
                : lowerValue ? condition.expectedValue().strip().toLowerCase(Locale.ROOT) : condition.expectedValue();
        return switch (condition.operator()) {
            case EXISTS -> subject + " exists";
            case NOT_EXISTS -> subject + " missing";
            case EQUALS -> subject + " = " + value;
            case NOT_EQUALS -> subject + " ≠ " + value;
            case CONTAINS -> subject + " contains " + value;
            case NOT_CONTAINS -> subject + " does not contain " + value;
            case MATCHES_REGEX -> subject + " matches /" + value + "/";
            case IN -> subject + " in " + String.join(", ", List.of(value.split("\\s*,\\s*")));
            case NUMERIC_GT -> subject + " > " + value;
            case NUMERIC_GTE -> subject + " ≥ " + value;
            case NUMERIC_LT -> subject + " < " + value;
            case NUMERIC_LTE -> subject + " ≤ " + value;
        };
    }

    /** Short hint for a step row: {@code ⑂ If status = 401} (the first enabled rule; "+N" when there are more). */
    static String stepHint(List<StepConditionActionRule> rules) {
        List<StepConditionActionRule> enabled = rules.stream().filter(StepConditionActionRule::enabled).toList();
        if (enabled.isEmpty()) return "";
        return "⑂ If " + conditions(enabled.getFirst()) + (enabled.size() > 1 ? " +" + (enabled.size() - 1) : "");
    }

    static boolean hasEnabled(List<StepConditionActionRule> rules) {
        return rules.stream().anyMatch(StepConditionActionRule::enabled);
    }
}
