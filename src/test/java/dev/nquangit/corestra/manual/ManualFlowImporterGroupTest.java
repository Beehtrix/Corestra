package dev.nquangit.corestra.manual;

import dev.nquangit.corestra.flow.*;
import dev.nquangit.corestra.flow.control.*;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

/** Copying a Flowise group: one id map across members, so shared child flows are copied once. */
class ManualFlowImporterGroupTest {
    private static FlowStep step(String id, String triggers) {
        var template = new StoredRequestTemplate("GET", "https", "app.test", 443, "/" + id, List.of("Host: app.test"), "");
        var step = new FlowStep(id, id, true, "", template, List.of(), List.of(), List.of(), FlowStep.StepErrorStrategy.FAIL_FLOW);
        if (triggers == null) return step;
        var action = new StepAction("a-" + id, "Child", true, StepActionType.TRIGGER_FLOW, Map.of("flowId", triggers));
        return step.withConditionActionRules(List.of(new StepConditionActionRule("r-" + id, "r", true,
                ConditionMatchPolicy.ALL, List.of(), List.of(action))));
    }
    private static FlowDefinition flow(String id, String triggers) {
        return new FlowDefinition(id, id, "", true, List.of(step(id + "-s", triggers)), null, null, null);
    }
    private static String trigger(FlowDefinition flow) {
        return flow.steps().getFirst().conditionActionRules().getFirst().actions().getFirst().parameters().get("flowId");
    }

    @Test void sharedChildIsCopiedOnceAndEveryTriggerPointsAtThatCopy() {
        var child = flow("child", null);
        var a = flow("a", "child"); var b = flow("b", "child");
        var catalog = List.of(child, a, b);

        var result = new ManualFlowImporter().copyAll(List.of(a, b), catalog);

        assertEquals(List.of("a (manual)", "b (manual)", "child (manual)"), result.flows().stream().map(FlowDefinition::name).toList());
        String childCopy = result.flows().get(2).id();
        assertEquals(childCopy, trigger(result.flows().get(0)));
        assertEquals(childCopy, trigger(result.flows().get(1)));
        assertEquals(3, result.flows().stream().map(FlowDefinition::id).distinct().count());
        assertTrue(result.flows().stream().noneMatch(f -> Set.of("a", "b", "child").contains(f.id())), "fresh ids");
    }

    @Test void aMemberThatIsAlsoAChildKeepsItsMemberPositionAndIsCopiedOnce() {
        var child = flow("child", null); var a = flow("a", "child");
        var result = new ManualFlowImporter().copyAll(List.of(a, child), List.of(a, child));
        assertEquals(List.of("a (manual)", "child (manual)"), result.flows().stream().map(FlowDefinition::name).toList());
        assertEquals(result.flows().get(1).id(), trigger(result.flows().get(0)));
    }

    @Test void singleCopyStillPutsTheRootFirst() {
        var child = flow("child", null); var a = flow("a", "child");
        var result = new ManualFlowImporter().copy(a, List.of(child, a));
        assertEquals(List.of("a (manual)", "child (manual)"), result.flows().stream().map(FlowDefinition::name).toList());
    }
}
