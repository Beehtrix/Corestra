package dev.nquangit.corestra.ui.flowise;

import burp.api.montoya.persistence.Persistence;
import burp.api.montoya.persistence.PersistedObject;
import dev.nquangit.corestra.flow.FlowDefinition;
import dev.nquangit.corestra.flow.FlowStep;
import dev.nquangit.corestra.flow.StoredRequestTemplate;
import dev.nquangit.corestra.flow.rule.ExtractRule;
import dev.nquangit.corestra.flow.rule.InjectRule;
import dev.nquangit.corestra.persistence.FlowRepository;
import dev.nquangit.corestra.persistence.FlowSerializer;
import dev.nquangit.corestra.persistence.PersistenceMigrationService;
import org.junit.jupiter.api.Test;

import javax.swing.SwingUtilities;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RuleSummaryPanelHighlightLinksTest {

    @Test
    void selectRuleReportsSelectionAndUnknownIdsFallThrough() throws Exception {
        FlowWorkspaceController controller = new FlowWorkspaceController(
                new FlowRepository(persistence(), new FlowSerializer(), new PersistenceMigrationService()));
        RuleSummaryPanel panel = new RuleSummaryPanel(controller);
        ExtractRule extract = new ExtractRule("e1", "Token", true, ExtractRule.SourceSide.RESPONSE,
                ExtractRule.ExtractorType.HEADER, "X-Token", "token", List.of());
        InjectRule inject = new InjectRule("i1", "Auth", true, InjectRule.Target.REQUEST_HEADER, "Authorization",
                InjectRule.ValueSourceType.VARIABLE, "token", "", InjectRule.WriteStrategy.OVERWRITE);
        FlowStep step = new FlowStep("s", "Step", true, "",
                new StoredRequestTemplate("GET", "https", "h", 443, "/", List.of(), ""),
                List.of(extract), List.of(inject), List.of(), FlowStep.StepErrorStrategy.FAIL_FLOW);
        FlowDefinition flow = new FlowDefinition("f", "Flow", "", true, List.of(step), null, null, null);
        List<Set<String>> selections = new ArrayList<>();
        SwingUtilities.invokeAndWait(() -> {
            controller.addFlow(flow);
            controller.setActiveFlow(flow);
            controller.setSelectedStep(step);
            panel.addRuleSelectionListener(selections::add);

            assertTrue(panel.selectRule("i1"));
            assertEquals(Set.of("i1"), selections.getLast());
            assertTrue(panel.selectRule("e1"));
            assertEquals(Set.of("e1"), selections.getLast(), "the other table's selection is cleared");
            assertFalse(panel.selectRule("shared-rule"), "a rule without a row (shared flow rule) is not selectable here");
        });
    }

    private static Persistence persistence() {
        Map<String, String> store = new HashMap<>();
        PersistedObject data = (PersistedObject) Proxy.newProxyInstance(PersistedObject.class.getClassLoader(),
                new Class<?>[] {PersistedObject.class}, (self, method, args) -> switch (method.getName()) {
                    case "getString" -> store.get((String) args[0]);
                    case "setString" -> store.put((String) args[0], (String) args[1]);
                    case "deleteString" -> store.remove((String) args[0]);
                    case "stringKeys" -> Set.copyOf(store.keySet());
                    case "hashCode" -> System.identityHashCode(self);
                    case "equals" -> self == args[0];
                    default -> null;
                });
        return (Persistence) Proxy.newProxyInstance(Persistence.class.getClassLoader(), new Class<?>[] {Persistence.class},
                (self, method, args) -> switch (method.getName()) {
                    case "extensionData" -> data;
                    case "hashCode" -> System.identityHashCode(self);
                    case "equals" -> self == args[0];
                    default -> null;
                });
    }
}
