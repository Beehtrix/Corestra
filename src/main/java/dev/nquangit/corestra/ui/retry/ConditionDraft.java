package dev.nquangit.corestra.ui.retry;

import dev.nquangit.corestra.flow.control.StepConditionOperator;
import dev.nquangit.corestra.http.retry.RetryCondition;
import dev.nquangit.corestra.http.retry.RetryConditionSource;

import java.util.Arrays;
import java.util.List;
import java.util.Objects;

/**
 * A retry condition while it is being edited: may be incomplete (no value yet), validated only by
 * {@link #toCondition()}. Changing the source or operator clears fields that no longer apply.
 */
record ConditionDraft(boolean enabled, int group, RetryConditionSource source, String selector,
                      StepConditionOperator operator, String value, boolean caseSensitive, boolean negate) {

    ConditionDraft {
        group = Math.max(1, Math.min(RetryCondition.MAX_GROUP, group));
        source = Objects.requireNonNullElse(source, RetryConditionSource.STATUS);
        operator = Objects.requireNonNullElse(operator, StepConditionOperator.EQUALS);
        selector = selector == null ? "" : selector;
        value = value == null ? "" : value;
    }

    static ConditionDraft of(RetryCondition condition) {
        return new ConditionDraft(condition.enabled(), condition.group(), condition.source(), condition.selector(),
                condition.operator(), condition.value(), condition.caseSensitive(), condition.negate());
    }

    /** A new enabled "status = …" condition with no value yet. */
    static ConditionDraft blank() {
        return new ConditionDraft(true, 1, RetryConditionSource.STATUS, "", StepConditionOperator.EQUALS, "", false, false);
    }

    ConditionDraft withGroup(int newGroup) {
        return new ConditionDraft(enabled, newGroup, source, selector, operator, value, caseSensitive, negate);
    }

    ConditionDraft withEnabled(boolean on) {
        return new ConditionDraft(on, group, source, selector, operator, value, caseSensitive, negate);
    }

    /** Also clears the selector when the new source has none. */
    ConditionDraft withSource(RetryConditionSource newSource) {
        boolean keep = newSource != null && newSource.needsSelector();
        return new ConditionDraft(enabled, group, newSource, keep ? selector : "", operator, value, caseSensitive, negate);
    }

    ConditionDraft withSelector(String newSelector) {
        return new ConditionDraft(enabled, group, source, newSelector, operator, value, caseSensitive, negate);
    }

    /** Also clears the value and Case flag when the new operator does not use them. */
    ConditionDraft withOperator(StepConditionOperator newOperator) {
        StepConditionOperator op = Objects.requireNonNullElse(newOperator, StepConditionOperator.EQUALS);
        return new ConditionDraft(enabled, group, source, selector, op, op.needsValue() ? value : "",
                caseSensitive && RetryCondition.isTextual(op), negate);
    }

    ConditionDraft withValue(String newValue) {
        return new ConditionDraft(enabled, group, source, selector, operator, newValue, caseSensitive, negate);
    }

    ConditionDraft withCaseSensitive(boolean on) {
        return new ConditionDraft(enabled, group, source, selector, operator, value, on, negate);
    }

    ConditionDraft withNegate(boolean on) {
        return new ConditionDraft(enabled, group, source, selector, operator, value, caseSensitive, on);
    }

    /** {@code IN} takes a list of values (edited as chips, stored comma-separated). */
    boolean listValue() {
        return operator == StepConditionOperator.IN;
    }

    List<String> values() {
        return value.isBlank() ? List.of()
                : Arrays.stream(value.split(",")).map(String::strip).filter(part -> !part.isEmpty()).toList();
    }

    ConditionDraft withValues(List<String> values) {
        return withValue(String.join(",", values));
    }

    /** @throws IllegalArgumentException when the condition is incomplete or invalid */
    RetryCondition toCondition() {
        return new RetryCondition(enabled, group, source, selector, operator, value, caseSensitive, negate);
    }

    /** Why {@link #toCondition()} would fail, or {@code null}. */
    String error() {
        try {
            toCondition();
            return null;
        } catch (IllegalArgumentException exception) {
            return exception.getMessage();
        }
    }
}
