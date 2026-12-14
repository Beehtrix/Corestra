package dev.nquangit.corestra.flow.execution;

import burp.api.montoya.http.message.requests.HttpRequest;
import dev.nquangit.corestra.flow.FlowDefinition;
import dev.nquangit.corestra.flow.FlowRuleSet;
import dev.nquangit.corestra.flow.FlowStep;
import dev.nquangit.corestra.flow.FlowStepEffective;
import dev.nquangit.corestra.flow.TargetRule;
import dev.nquangit.corestra.flow.TargetRule.HostMode;
import dev.nquangit.corestra.flow.TargetRule.SniMode;
import dev.nquangit.corestra.integration.ManualTestMessages;
import dev.nquangit.corestra.integration.TransportOptions;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static dev.nquangit.corestra.flow.FlowSettingsFixtures.*;
import static org.junit.jupiter.api.Assertions.*;

/** Target rules decide where each step connects, its Host header and SNI (flow level, step level wins). */
class TargetRuleExecutionTest {
    private record Sent(HttpRequest request, String sni) { }

    private static TargetRule target(String id, String match, String connect, boolean pathFromUrl, HostMode hostMode,
                                     String host, SniMode sniMode, String sni) {
        return new TargetRule(id, id, true, match, connect, pathFromUrl, hostMode, host, sniMode, sni);
    }

    @Test
    void flowRuleRetargetsMatchingStepsAndStepRuleUsesAnEarlierExtraction() {
        List<Sent> sent = new ArrayList<>();
        List<String> bodies = new ArrayList<>(List.of("login", "url=https://upload-7f.cdn.test/b/1?sig=a%2Bb end", "put", "done"));
        FlowEngine engine = TestFlowEngineFactory.withHttpClient(request -> {
            sent.add(new Sent(request, TransportOptions.sni()));
            return ManualTestMessages.response(bodies.removeFirst());
        });
        FlowStep login = step("login");
        FlowStep create = step("create").withExtractRules(List.of(bodyRegex("u", "url=(\\S+)", "uploadUrl")));
        FlowStep upload = step("upload").withTargetRule(target("own", "", "{{uploadUrl}}", true,
                HostMode.FOLLOW_CONNECT, "", SniMode.DEFAULT, ""));
        FlowStep checkout = step("checkout");
        FlowRuleSet rules = new FlowRuleSet(List.of(), List.of(), Map.of("prod", List.of("login")), Map.of("edge", "203.0.113.10"),
                List.of(target("prod", "example.test", "https://{{edge}}", false, HostMode.CUSTOM, "shop.example.com",
                        SniMode.FOLLOW_HOST, "")));
        FlowDefinition flow = flow(rules, login, create, upload, checkout);

        ExecutionResult result = engine.execute(flow, ExecutionContext.start("run", "flow", Map.of(), 1L));

        assertTrue(result.success(), result.failureMessage());
        assertEquals("example.test", sent.get(0).request().httpService().host(), "excluded step keeps its origin");
        assertNull(sent.get(0).sni());
        assertNull(result.stepRecords().get(0).target());

        assertEquals("203.0.113.10", sent.get(1).request().httpService().host());
        assertEquals("shop.example.com", sent.get(1).request().headerValue("Host"));
        assertEquals("shop.example.com", sent.get(1).sni());
        assertTrue(result.stepRecords().get(1).target().contains("SNI shop.example.com"), result.stepRecords().get(1).target());

        HttpRequest put = sent.get(2).request();
        assertEquals("upload-7f.cdn.test", put.httpService().host(), "step rule beats the flow rule");
        assertEquals("/b/1?sig=a%2Bb", put.path());
        assertEquals(443, put.httpService().port());
        assertFalse(put.hasHeader("Host") && !"upload-7f.cdn.test".equals(put.headerValue("Host")), "no stale Host line");
        assertNull(sent.get(2).sni());

        assertEquals("203.0.113.10", sent.get(3).request().httpService().host());
        assertNull(TransportOptions.sni(), "SNI scope ends with the send");
    }

    @Test
    void missingVariableStopsTheStepBeforeSending() {
        List<HttpRequest> sent = new ArrayList<>();
        FlowEngine engine = TestFlowEngineFactory.withHttpClient(request -> {
            sent.add(request);
            return ManualTestMessages.response("ok");
        });
        FlowStep upload = step("upload").withTargetRule(target("own", "", "https://{{node}}", false,
                HostMode.FOLLOW_CONNECT, "", SniMode.DEFAULT, ""));

        ExecutionResult result = engine.execute(flow(FlowRuleSet.empty(), upload), ExecutionContext.start("run", "flow", Map.of(), 1L));

        assertFalse(result.success());
        assertTrue(sent.isEmpty(), "never falls back to the template origin");
        String error = result.stepRecords().getFirst().errorMessage();
        assertTrue(error.contains("node") && error.contains("not sent"), error);
    }

    @Test
    void validatorCountsTargetVariablesButNotOnesAnEarlierStepExtracts() {
        FlowStep create = step("create").withExtractRules(List.of(bodyRegex("u", "url=(\\S+)", "uploadUrl")));
        FlowStep upload = step("upload").withTargetRule(target("own", "", "{{uploadUrl}}", true,
                HostMode.CUSTOM, "{{vhost}}", SniMode.DEFAULT, ""));
        FlowDefinition flow = flow(FlowRuleSet.empty(), create, upload);

        assertEquals(List.of("vhost"), FlowInputValidator.missingExternalVariables(flow, Map.of(), null));
    }

    @Test
    void disabledOrAbsentStepRuleFallsBackToTheFlowRule() {
        TargetRule flowRule = target("f", "*", "https://prod.test", false, HostMode.FOLLOW_CONNECT, "", SniMode.DEFAULT, "");
        FlowDefinition flow = flow(new FlowRuleSet(List.of(), List.of(), null, null, List.of(flowRule)),
                step("a"), step("b").withTargetRule(flowRule.withId("own").withEnabled(false)));

        assertEquals(flowRule, FlowStepEffective.of(flow, flow.steps().get(0)).targetRule());
        assertEquals(flowRule, FlowStepEffective.of(flow, flow.steps().get(1)).targetRule());
        assertTrue(FlowStepEffective.materialize(flow).rules().targetRules().isEmpty(), "merged into steps");
        assertEquals(flowRule, FlowStepEffective.materialize(flow).steps().get(0).targetRule());
    }
}
