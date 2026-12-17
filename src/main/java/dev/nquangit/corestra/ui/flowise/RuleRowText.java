package dev.nquangit.corestra.ui.flowise;

import dev.nquangit.corestra.flow.rule.ExtractRule;
import dev.nquangit.corestra.flow.rule.InjectRule;
import dev.nquangit.corestra.ui.component.AwsSigV4Form;
import dev.nquangit.corestra.ui.component.EnumLabels;

import java.util.ArrayList;
import java.util.List;

/** Plain-text summaries of extract/inject rules for the two-line rule rows and their detail strip (no Swing). */
final class RuleRowText {
    /** One label/value line of the detail strip. */
    record Field(String label, String value) {
    }

    private RuleRowText() {
    }

    /** Line 1: what the rule does, e.g. {@code token ← JSON $.token}. */
    static String title(ExtractRule rule) {
        String variable = rule.targetVariableName().isBlank() ? "(no variable)" : rule.targetVariableName();
        String selector = rule.extractorType().usesSourceSelector() ? " " + rule.sourceSelector() : "";
        return oneLine(variable + " ← " + shortType(rule.extractorType()) + selector);
    }

    /** Line 2: name · side · regex input · transforms. */
    static String subtitle(ExtractRule rule) {
        List<String> parts = new ArrayList<>();
        parts.add(rule.name());
        parts.add(EnumLabels.label(rule.sourceSide()));
        if (rule.extractorType() == ExtractRule.ExtractorType.REGEX) parts.add(regexInput(rule));
        if (!rule.transformChain().isEmpty()) parts.add(String.join(" → ", rule.transformChain()));
        return oneLine(join(parts));
    }

    /** Line 1: where the value goes, e.g. {@code Header Host = example.com}. */
    static String title(InjectRule rule) {
        InjectRule.Target target = rule.target();
        if (target == InjectRule.Target.REQUEST_AWS_SIGV4) return "AWS SigV4";
        if (target == InjectRule.Target.REQUEST_REMOVE_HEADER) return oneLine("Remove header " + rule.targetSelector());
        String selector = target.usesTargetSelector() ? " " + rule.targetSelector() : "";
        String arrow = target == InjectRule.Target.REQUEST_REGEX_REPLACEMENT
                || target == InjectRule.Target.REQUEST_FULL_REGEX_REPLACEMENT ? " → " : " = ";
        return oneLine(shortTarget(target) + selector + arrow + shortValue(rule));
    }

    /** Line 2: name · value source · transforms · strategy (when not the default overwrite). */
    static String subtitle(InjectRule rule) {
        List<String> parts = new ArrayList<>();
        parts.add(rule.name());
        if (rule.target() != InjectRule.Target.REQUEST_AWS_SIGV4 && rule.target() != InjectRule.Target.REQUEST_REMOVE_HEADER)
            parts.add(EnumLabels.label(rule.valueSourceType()));
        if (!rule.transformChain().isEmpty()) parts.add(String.join(" → ", rule.transformChain()));
        if (rule.target().usesWriteStrategy() && rule.writeStrategy() != InjectRule.WriteStrategy.OVERWRITE)
            parts.add(EnumLabels.label(rule.writeStrategy()));
        return oneLine(join(parts));
    }

    /** Every field of an extract rule, untruncated. */
    static List<Field> details(ExtractRule rule) {
        List<Field> fields = new ArrayList<>();
        fields.add(new Field("Rule", rule.name() + (rule.enabled() ? "" : " (disabled)")));
        String from = EnumLabels.label(rule.sourceSide()) + " · " + EnumLabels.label(rule.extractorType());
        if (rule.extractorType() == ExtractRule.ExtractorType.REGEX) from += " · " + regexInput(rule);
        fields.add(new Field("From", from));
        if (rule.extractorType().usesSourceSelector()) fields.add(new Field("Selector", rule.sourceSelector()));
        fields.add(new Field("Transforms", transforms(rule.transformChain())));
        fields.add(new Field("Saves to", "{{" + rule.targetVariableName() + "}}"));
        return fields;
    }

    /** Every field of an inject rule, untruncated. */
    static List<Field> details(InjectRule rule) {
        List<Field> fields = new ArrayList<>();
        fields.add(new Field("Rule", rule.name() + (rule.enabled() ? "" : " (disabled)")));
        fields.add(new Field("Target", EnumLabels.label(rule.target())
                + (rule.target().usesTargetSelector() ? " " + rule.targetSelector() : "")));
        if (rule.target() == InjectRule.Target.REQUEST_AWS_SIGV4) {
            fields.add(new Field("Signing", AwsSigV4Form.displaySummary(rule.staticValue())));
        } else if (rule.target() != InjectRule.Target.REQUEST_REMOVE_HEADER) {
            fields.add(new Field("Value", EnumLabels.label(rule.valueSourceType()) + ": " + fullValue(rule)));
        }
        fields.add(new Field("Transforms", transforms(rule.transformChain())));
        if (rule.target().usesWriteStrategy()) fields.add(new Field("Strategy", EnumLabels.label(rule.writeStrategy())));
        return fields;
    }

    /** "Header Host" style label for an inject target with its selector (Flow settings note). */
    static String targetText(InjectRule rule) {
        return rule.target() == InjectRule.Target.REQUEST_AWS_SIGV4 ? "AWS SigV4"
                : shortTarget(rule.target()) + (rule.target().usesTargetSelector() ? " " + rule.targetSelector() : "");
    }

    private static String shortType(ExtractRule.ExtractorType type) {
        return switch (type) {
            case HEADER -> "Header";
            case COOKIE -> "Cookie";
            case JSON_PATH -> "JSON";
            case REGEX -> "Regex";
            case BODY_TEXT -> "Body text";
            case BODY_RAW -> "Body (raw)";
            case BODY_BASE64 -> "Body (Base64)";
            case STATUS_CODE -> "Status code";
        };
    }

    private static String shortTarget(InjectRule.Target target) {
        return switch (target) {
            case REQUEST_HEADER -> "Header";
            case REQUEST_COOKIE -> "Cookie";
            case REQUEST_QUERY_PARAMETER -> "Query";
            case REQUEST_FORM_FIELD -> "Form";
            case REQUEST_JSON_PATH -> "JSON";
            case REQUEST_REGEX_REPLACEMENT -> "Regex";
            case REQUEST_FULL_REGEX_REPLACEMENT -> "Full regex";
            case REQUEST_RAW_BODY_APPEND -> "Append body";
            case REQUEST_RAW_BODY_REPLACE -> "Body";
            case REQUEST_AWS_SIGV4 -> "AWS SigV4";
            case REQUEST_REMOVE_HEADER -> "Remove header";
        };
    }

    private static String shortValue(InjectRule rule) {
        return switch (rule.valueSourceType()) {
            case VARIABLE -> "{{" + rule.valueSourceKey() + "}}";
            case INTERACTIVE -> "(ask when sending)";
            default -> rule.staticValue().isEmpty() ? "\"\"" : rule.staticValue();
        };
    }

    private static String fullValue(InjectRule rule) {
        return rule.valueSourceType() == InjectRule.ValueSourceType.INTERACTIVE ? "asked when the request is sent" : shortValue(rule);
    }

    private static String regexInput(ExtractRule rule) {
        return EnumLabels.label(rule.regexSource()) + " / group "
                + (rule.regexGroupIndex() == null ? "legacy" : rule.regexGroupIndex());
    }

    private static String transforms(List<String> chain) {
        return chain.isEmpty() ? "none" : String.join(" → ", chain);
    }

    private static String join(List<String> parts) {
        return String.join(" · ", parts.stream().filter(part -> part != null && !part.isBlank()).toList());
    }

    private static String oneLine(String text) {
        return text.replaceAll("\\R", " ⏎ ");
    }
}
