package dev.nquangit.corestra.persistence;

import com.fasterxml.jackson.databind.ObjectMapper;
import dev.nquangit.corestra.flow.FlowGroup;
import dev.nquangit.corestra.http.transform.TransformGroup;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProjectSettingsFlowGroupsTest {
    private final ObjectMapper mapper = new ObjectMapper();

    @Test
    void flowGroupsRoundTripAndSurviveExistingWithers() throws Exception {
        List<FlowGroup> groups = List.of(new FlowGroup("g1", "Login", 3, true, List.of("f1", "f2")));
        ProjectSettings settings = ProjectSettings.defaults().withFlowGroups(groups);

        ProjectSettings changed = settings.withSendMode(HttpSendMode.PROXY_PIPELINE)
                .withProxyHost("proxy.test").withProxyPort(9090)
                .withSessionSelection(settings.sessionSelection()).withRetry(settings.retry())
                .withTransformGroups(List.of(new TransformGroup("jwt", List.of("sha256"))));
        ProjectSettings restored = mapper.readValue(mapper.writeValueAsString(changed), ProjectSettings.class);

        assertEquals(changed, restored);
        assertEquals(groups, restored.flowGroups());
    }

    @Test
    void oldJsonDefaultsFlowGroupsToEmpty() throws Exception {
        ProjectSettings settings = mapper.readValue(
                "{\"sendMode\":\"STANDARD\",\"proxyHost\":\"127.0.0.1\",\"proxyPort\":8080}",
                ProjectSettings.class);

        assertTrue(settings.flowGroups().isEmpty());
    }

    @Test
    void manualFlowGroupsRoundTripSeparatelyAndSurviveEveryWither() throws Exception {
        List<FlowGroup> flowise = List.of(new FlowGroup("g1", "Login", 3, true, List.of("f1")));
        List<FlowGroup> manual = List.of(new FlowGroup("m1", "IDOR", 5, false, List.of("m-a", "m-b")));
        ProjectSettings settings = ProjectSettings.defaults().withFlowGroups(flowise).withManualFlowGroups(manual);

        ProjectSettings changed = settings.withSendMode(HttpSendMode.PROXY_PIPELINE)
                .withProxyHost("proxy.test").withProxyPort(9090)
                .withSessionSelection(settings.sessionSelection()).withRetry(settings.retry())
                .withTransformGroups(List.of()).withFlowGroups(flowise).withOrganizerLog(false);
        ProjectSettings restored = mapper.readValue(mapper.writeValueAsString(changed), ProjectSettings.class);

        assertEquals(changed, restored);
        assertEquals(manual, restored.manualFlowGroups());
        assertEquals(flowise, restored.flowGroups());
        assertTrue(!settings.equals(settings.withManualFlowGroups(List.of())));
    }

    @Test
    void documentsWithoutManualFlowGroupsLoadEmpty() throws Exception {
        ProjectSettings settings = mapper.readValue(
                "{\"sendMode\":\"STANDARD\",\"proxyHost\":\"127.0.0.1\",\"proxyPort\":8080,"
                        + "\"flowGroups\":[{\"id\":\"g\",\"name\":\"A\",\"color\":1,\"collapsed\":false,\"flowIds\":[\"f\"]}],"
                        + "\"manualFlowGroups\":null}",
                ProjectSettings.class);

        assertTrue(settings.manualFlowGroups().isEmpty());
        assertEquals(1, settings.flowGroups().size());
    }
}
