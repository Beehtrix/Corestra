package dev.nquangit.corestra.ui.manual;

import org.junit.jupiter.api.Test;

import java.awt.Canvas;
import java.awt.Font;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import static org.junit.jupiter.api.Assertions.*;

class ManualVariablesViewTest {
    @Test void sourceComesFromThePrefixAndRowsAreOrderedBySourceThenKey() {
        assertEquals(ManualVariablesView.Source.CREDENTIALS, ManualVariablesView.Source.of("credentials.username"));
        assertEquals(ManualVariablesView.Source.AUTH, ManualVariablesView.Source.of("auth.AccessToken"));
        assertEquals(ManualVariablesView.Source.DATA, ManualVariablesView.Source.of("data.id"));
        assertEquals(ManualVariablesView.Source.VARIABLE, ManualVariablesView.Source.of("csrf"));
        Map<String, String> values = new TreeMap<>(Map.of("csrf", "1", "auth.token", "2", "credentials.user", "3", "data.id", "4"));
        List<String> keys = new ArrayList<>();
        values.entrySet().stream().sorted(ManualVariablesView.ORDER).forEach(e -> keys.add(e.getKey()));
        assertEquals(List.of("credentials.user", "auth.token", "data.id", "csrf"), keys);
    }

    @Test void decodesJwtPayloadAndPrettyJsonOnly() {
        String jwt = "eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiJhbGljZSIsImV4cCI6MTc5NzQ3OTAwMH0.sig";
        assertTrue(ManualVariablesView.decode(jwt).contains("\"sub\" : \"alice\""));
        assertTrue(ManualVariablesView.decode("Bearer " + jwt).startsWith("JWT payload"));
        assertTrue(ManualVariablesView.decode("{\"a\":1}").startsWith("JSON:"));
        assertNull(ManualVariablesView.decode("plain value"));
        assertNull(ManualVariablesView.decode("{not json"));
        String text = ManualVariablesView.inspect("auth.token", "x", "old");
        assertTrue(text.startsWith("Auth state · changed by the last run (was: old)"));
    }

    @Test void keyColumnFitsTheLongestKeyWithinLimits() {
        var metrics = new Canvas().getFontMetrics(new Font(Font.DIALOG, Font.PLAIN, 12));
        int shortKeys = ManualVariablesView.keyColumnWidth(metrics, List.of("a"), 1000);
        assertEquals(140, shortKeys);
        int longKey = ManualVariablesView.keyColumnWidth(metrics, List.of("credentials.a.very.long.variable.name.for.testing"), 1000);
        assertTrue(longKey > 140 && longKey <= 450);
        assertEquals(270, ManualVariablesView.keyColumnWidth(metrics, List.of("x".repeat(400)), 600), "capped at 45%");
    }
}
