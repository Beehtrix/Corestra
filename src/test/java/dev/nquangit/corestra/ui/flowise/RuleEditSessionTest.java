package dev.nquangit.corestra.ui.flowise;

import dev.nquangit.corestra.flow.FlowDefinition;
import dev.nquangit.corestra.flow.FlowStep;
import dev.nquangit.corestra.flow.rule.ExtractRule;
import dev.nquangit.corestra.flow.rule.InjectRule;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RuleEditSessionTest {

    private static final ExtractRule A = RuleRowTextTest.extract("A", ExtractRule.SourceSide.RESPONSE,
            ExtractRule.ExtractorType.HEADER, "X-A", "a", List.of(), null, null);
    private static final ExtractRule B = RuleRowTextTest.extract("B", ExtractRule.SourceSide.RESPONSE,
            ExtractRule.ExtractorType.HEADER, "X-B", "b", List.of(), null, null);

    @Test
    void saveReplacesTheRuleByIdWhereverItIsNow() {
        RuleEditSession session = new RuleEditSession("f", "s", B.id(), true);
        // While editing, another rule was inserted before B.
        ExtractRule inserted = RuleRowTextTest.extract("Z", ExtractRule.SourceSide.RESPONSE,
                ExtractRule.ExtractorType.HEADER, "X-Z", "z", List.of(), null, null);
        FlowDefinition flow = flow(step("s", List.of(inserted, A, B)));
        ExtractRule edited = B.copyAs(B.id(), "B2", true);

        RuleEditSession.Outcome outcome = session.save(List.of(flow), edited);

        assertTrue(outcome.saved());
        assertEquals(List.of("Z", "A", "B2"), outcome.step().extractRules().stream().map(ExtractRule::name).toList());
        assertEquals(outcome.step(), outcome.flow().steps().getFirst());
    }

    @Test
    void newRuleIsAppendedAndInjectRulesWorkTheSame() {
        FlowDefinition flow = flow(step("s", List.of(A)));
        assertEquals(List.of("A", "B"), new RuleEditSession("f", "s", null, true).save(List.of(flow), B)
                .step().extractRules().stream().map(ExtractRule::name).toList());
        InjectRule inject = RuleRowTextTest.inject("H", InjectRule.Target.REQUEST_HEADER, "X-H",
                InjectRule.ValueSourceType.STATIC, "", "v", InjectRule.WriteStrategy.OVERWRITE, List.of());
        assertEquals(List.of(inject), new RuleEditSession("f", "s", null, false).save(List.of(flow), inject).step().injectRules());
    }

    @Test
    void deletedRuleOrStepIsReportedInsteadOfSaved() {
        RuleEditSession session = new RuleEditSession("f", "s", B.id(), true);
        assertEquals(RuleEditSession.Problem.RULE_GONE, session.save(List.of(flow(step("s", List.of(A)))), B).problem());
        assertEquals(RuleEditSession.Problem.STEP_GONE, session.save(List.of(flow(step("other", List.of(B)))), B).problem());
        assertEquals(RuleEditSession.Problem.STEP_GONE, session.save(List.of(), B).problem());
    }

    @Test
    void saveAsNewAppendsAFreshCopyToTheStepOrTheShownStepWhenItIsGone() {
        RuleEditSession session = new RuleEditSession("f", "s", B.id(), true);
        FlowStep shown = step("other", List.of(B));
        FlowDefinition flow = flow(step("s", List.of(A)), shown);

        RuleEditSession.Outcome same = session.saveAsNew(List.of(flow), flow, shown, B);
        assertEquals("s", same.step().id());
        assertEquals("B", same.step().extractRules().get(1).name());
        assertNotEquals(B.id(), same.step().extractRules().get(1).id());

        FlowDefinition withoutStep = flow(shown);
        RuleEditSession.Outcome fallback = session.saveAsNew(List.of(withoutStep), withoutStep, shown, B);
        assertEquals("other", fallback.step().id());
        assertEquals(2, fallback.step().extractRules().size(), "a copy, even next to the original id");

        assertFalse(session.saveAsNew(List.of(withoutStep), null, null, B).saved());
    }

    @Test
    void leftByComparesFlowAndStep() {
        RuleEditSession session = new RuleEditSession("f", "s", null, true);
        assertFalse(session.leftBy("f", "s"));
        assertTrue(session.leftBy("f", "t"));
        assertTrue(session.leftBy("g", "s"));
        assertTrue(session.leftBy("f", null));
    }

    private static FlowStep step(String id, List<ExtractRule> extract) {
        return new FlowStep(id, "Step " + id, true, "",
                new dev.nquangit.corestra.flow.StoredRequestTemplate("GET", "https", "h", 443, "/", List.of(), ""),
                extract, List.of(), List.of(), FlowStep.StepErrorStrategy.FAIL_FLOW);
    }

    private static FlowDefinition flow(FlowStep... steps) {
        return new FlowDefinition("f", "Flow", "", true, List.of(steps), null, null, null);
    }
}
