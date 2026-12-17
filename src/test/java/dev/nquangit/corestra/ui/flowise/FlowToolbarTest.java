package dev.nquangit.corestra.ui.flowise;

import dev.nquangit.corestra.flow.FlowDefinition;
import dev.nquangit.corestra.flow.FlowStep;
import dev.nquangit.corestra.flow.execution.ExecutionContext;
import dev.nquangit.corestra.flow.execution.ExecutionResult;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FlowToolbarTest {
    private static FlowDefinition flow() {
        FlowDefinition base = FlowisePerformanceTest.flow("A");
        FlowStep first = base.steps().getFirst();
        List<FlowStep> steps = List.of(first, StepListPanel.copyOf(first, "s2"), StepListPanel.copyOf(first, "s3"));
        return new FlowDefinition(base.id(), base.name(), "", true, steps, base.rules(),
                new dev.nquangit.corestra.flow.AggregationPlan(true, dev.nquangit.corestra.flow.AggregationPlan.Mode.values()[0], "s3", List.of(), false),
                base.triggerConfig());
    }

    @Test void runFromHereKeepsTheTailAndTheFlowIdentityWithoutAggregation() {
        FlowDefinition tail = FlowToolbar.fromStep(flow(), "s2");
        assertEquals(List.of("s2", "s3"), tail.steps().stream().map(FlowStep::id).toList());
        assertEquals("A", tail.id());
        assertFalse(tail.aggregation().enabled());
        assertTrue(FlowToolbar.fromStep(flow(), "gone").steps().isEmpty());
    }

    @Test void carryOverAddsTheLastRunValuesOfTheSameFlowOverTheRunContext() {
        ExecutionContext context = ExecutionContext.start("run", "A", Map.of(), 0L).withVariable("csrf", "fresh").withVariable("user", "bob");
        ExecutionResult last = ExecutionResult.success("A", "A", List.of(), List.of(), context, "");
        Map<String, String> merged = FlowToolbar.carryOver(last, "A", Map.of("user", "alice", "env.host", "x"));
        assertEquals("fresh", merged.get("csrf"));
        assertEquals("bob", merged.get("user"), "extracted values win over Run Context values");
        assertEquals("x", merged.get("env.host"));
        assertEquals(Map.of("user", "alice"), FlowToolbar.carryOver(last, "other", Map.of("user", "alice")));
        assertEquals(Map.of(), FlowToolbar.carryOver(null, "A", Map.of()));
    }
}
