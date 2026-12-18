package dev.nquangit.corestra.ui.flowise.highlight;

import burp.api.montoya.core.ByteArray;
import burp.api.montoya.http.message.requests.HttpRequest;
import burp.api.montoya.persistence.Persistence;
import burp.api.montoya.persistence.PersistedObject;
import burp.api.montoya.ui.editor.HttpRequestEditor;
import burp.api.montoya.ui.editor.HttpResponseEditor;
import dev.nquangit.corestra.flow.FlowDefinition;
import dev.nquangit.corestra.flow.FlowStep;
import dev.nquangit.corestra.flow.StoredRequestTemplate;
import dev.nquangit.corestra.flow.rule.InjectRule;
import dev.nquangit.corestra.persistence.FlowRepository;
import dev.nquangit.corestra.persistence.FlowSerializer;
import dev.nquangit.corestra.persistence.PersistenceMigrationService;
import dev.nquangit.corestra.ui.flowise.FlowWorkspaceController;
import org.junit.jupiter.api.Test;

import javax.swing.JLabel;
import javax.swing.SwingUtilities;
import java.awt.Font;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;

import static dev.nquangit.corestra.ui.flowise.highlight.RuleHighlighterTest.inj;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HighlightPaneTest {
    private static final StoredRequestTemplate TEMPLATE =
            new StoredRequestTemplate("GET", "https", "app", 443, "/", List.of(), "");

    @Test
    void computesOffTheEdtAndRemembersOnOffPerFlow() throws Exception {
        FlowStep step = new FlowStep("s1", "one", true, "", TEMPLATE, List.of(),
                List.of(inj("tenant", InjectRule.Target.REQUEST_HEADER, "X-Tenant")), List.of(), FlowStep.StepErrorStrategy.FAIL_FLOW);
        FlowDefinition first = new FlowDefinition("f1", "First", "", true, List.of(step), null, null, null);
        FlowDefinition second = new FlowDefinition("f2", "Second", "", true, List.of(), null, null, null);
        AtomicReference<HighlightPane> pane = new AtomicReference<>();
        AtomicReference<FlowWorkspaceController> controller = new AtomicReference<>();
        SwingUtilities.invokeAndWait(() -> {
            controller.set(new FlowWorkspaceController(new FlowRepository(persistence(), new FlowSerializer(),
                    new PersistenceMigrationService())));
            controller.get().addFlow(first);
            controller.get().addFlow(second);
            controller.get().setActiveFlow(first);
            controller.get().setSelectedStep(step);
            HighlightPane created = new HighlightPane(controller.get(), requestEditor("GET / HTTP/1.1\r\nHost: app\r\n\r\n"),
                    proxy(HttpResponseEditor.class, Map.of()), () -> new Font(Font.MONOSPACED, Font.PLAIN, 12));
            created.requestCard(new JLabel("burp request editor"));
            created.responseCard(new JLabel("burp response editor"));
            created.setOn(true);
            pane.set(created);
        });

        String text = "";
        for (int attempt = 0; attempt < 100 && text.isEmpty(); attempt++) {
            Thread.sleep(50);
            AtomicReference<String> shown = new AtomicReference<>();
            SwingUtilities.invokeAndWait(() -> shown.set(pane.get().requestView().textPane().getText()));
            text = shown.get();
        }
        assertEquals("GET / HTTP/1.1\nHost: app\nX-Tenant: {{tenant}}\n\n", text);

        SwingUtilities.invokeAndWait(() -> {
            controller.get().setActiveFlow(second);
            pane.get().refresh();
            assertFalse(pane.get().isOn(), "a flow never switched on starts off");
            controller.get().setActiveFlow(first);
            pane.get().refresh();
            assertTrue(pane.get().isOn(), "the first flow keeps Highlight on");
        });
    }

    private static HttpRequestEditor requestEditor(String raw) {
        ByteArray bytes = proxy(ByteArray.class, Map.of("getBytes", raw.getBytes(StandardCharsets.UTF_8)));
        HttpRequest request = proxy(HttpRequest.class, Map.of("toByteArray", bytes));
        return proxy(HttpRequestEditor.class, Map.of("getRequest", request));
    }

    @SuppressWarnings("unchecked")
    private static <T> T proxy(Class<T> type, Map<String, Object> answers) {
        return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] {type}, (self, method, args) -> switch (method.getName()) {
            case "hashCode" -> System.identityHashCode(self);
            case "equals" -> self == args[0];
            case "toString" -> type.getSimpleName();
            default -> answers.get(method.getName());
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
        return proxy(Persistence.class, Map.of("extensionData", data));
    }
}
