package dev.nquangit.corestra.persistence;

import com.fasterxml.jackson.databind.ObjectMapper;
import dev.nquangit.corestra.flow.FlowDefinition;
import dev.nquangit.corestra.flow.FlowRuleSet;
import dev.nquangit.corestra.flow.FlowStepEffective;
import dev.nquangit.corestra.flow.OrganizerLogMode;
import org.junit.jupiter.api.Test;

import java.util.List;

import static dev.nquangit.corestra.flow.FlowSettingsFixtures.*;
import static org.junit.jupiter.api.Assertions.*;

class OrganizerLogPersistenceTest {
    private final FlowSerializer serializer = new FlowSerializer();
    private final ObjectMapper mapper = new ObjectMapper();

    @Test
    void flowAndStepModesRoundTripAndSurviveCopies() {
        FlowDefinition flow = flow(FlowRuleSet.empty().withOrganizerLog(OrganizerLogMode.NO_RESPONSE_BODY),
                step("s").withOrganizerLog(OrganizerLogMode.OFF), step("t"));

        FlowDefinition restored = serializer.deserialize(serializer.serialize(List.of(flow))).getFirst();

        assertEquals(flow, restored);
        assertEquals(OrganizerLogMode.NO_RESPONSE_BODY, restored.rules().organizerLog());
        assertEquals(OrganizerLogMode.OFF, restored.steps().getFirst().organizerLog());
        assertNull(restored.steps().get(1).organizerLog(), "no own mode = same as the flow");
        assertEquals(OrganizerLogMode.OFF, restored.steps().getFirst().withName("renamed").withEnabled(false).organizerLog());
        assertEquals(OrganizerLogMode.NO_RESPONSE_BODY, flow.rules().withDefaultVariables(java.util.Map.of("k", "v"))
                .withSharedRules(List.of(), List.of()).organizerLog());
        assertEquals(OrganizerLogMode.NO_RESPONSE_BODY, FlowStepEffective.materialize(
                flow(flow.rules().withSharedRules(List.of(), List.of(header("ua", "User-Agent", "A"))), step("s")))
                .rules().organizerLog());
    }

    @Test
    void defaultsWriteNothingAndOldDocumentsLoadAsFull() {
        String json = serializer.serialize(List.of(flow(FlowRuleSet.empty(), step("s"))));
        assertFalse(json.contains("organizerLog"), json);
        FlowDefinition restored = serializer.deserialize(json).getFirst();
        assertEquals(OrganizerLogMode.FULL, restored.rules().organizerLog());
        assertEquals(OrganizerLogMode.FULL, OrganizerLogMode.effective(restored, restored.steps().getFirst()));
    }

    @Test
    void projectSwitchIsOnByDefaultAndRoundTrips() throws Exception {
        ProjectSettings old = mapper.readValue("{\"sendMode\":\"STANDARD\",\"proxyHost\":\"127.0.0.1\",\"proxyPort\":8080}",
                ProjectSettings.class);
        assertTrue(old.organizerLog());
        assertTrue(ProjectSettings.defaults().organizerLog());

        ProjectSettings off = ProjectSettings.defaults().withOrganizerLog(false).withSendMode(HttpSendMode.PROXY_PIPELINE)
                .withFlowGroups(List.of()).withRetry(old.retry());
        ProjectSettings restored = mapper.readValue(mapper.writeValueAsString(off), ProjectSettings.class);

        assertFalse(restored.organizerLog());
        assertEquals(off, restored);
    }
}
