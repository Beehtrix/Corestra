package dev.nquangit.corestra.flow.execution;

import burp.api.montoya.http.message.requests.HttpRequest;
import dev.nquangit.corestra.flow.FlowStep;
import dev.nquangit.corestra.flow.rule.ExtractRule;
import dev.nquangit.corestra.integration.ManualTestMessages;
import dev.nquangit.corestra.integration.TransportOptions;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static dev.nquangit.corestra.flow.FlowSettingsFixtures.*;
import static org.junit.jupiter.api.Assertions.*;

/** The Flow Log and request-side extractors see what the transport actually sent (e.g. session-injected headers). */
class SentRequestRecordingTest {

    @Test
    void recordAndRequestExtractorsUseTheRequestTheTransportSent() {
        FlowEngine engine = TestFlowEngineFactory.withHttpClient(request -> {
            // A decorator (session injection, Burp session rules) changes the request on its way out.
            HttpRequest actual = request.withAddedHeaders(List.of(ManualTestMessages.header("Authorization", "Bearer live")));
            TransportOptions.recordSent(actual);
            return ManualTestMessages.response("ok");
        });
        ExtractRule auth = new ExtractRule("a", "Sent auth", true, ExtractRule.SourceSide.REQUEST,
                ExtractRule.ExtractorType.HEADER, "Authorization", "sentAuth", List.of());
        FlowStep step = step("one").withExtractRules(List.of(auth));

        ExecutionResult result = engine.execute(flow(null, step), ExecutionContext.start("run", "flow", Map.of(), 1L));

        assertTrue(result.success(), result.failureMessage());
        assertTrue(result.stepRecords().getFirst().renderedRequest().contains("Authorization: Bearer live"),
                result.stepRecords().getFirst().renderedRequest());
        assertEquals("Bearer live", result.stepRecords().getFirst().extractedVariables().get("sentAuth"));
    }

    @Test
    void recordingOutsideACaptureIsANoOp() {
        TransportOptions.recordSent(ManualTestMessages.request(ManualTestMessages.service("a.test", 443, true), "GET", "/",
                List.of(), ""));
        assertNull(TransportOptions.capturingSent(() -> "x").request());
    }
}
