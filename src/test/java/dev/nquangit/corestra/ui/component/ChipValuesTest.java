package dev.nquangit.corestra.ui.component;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ChipValuesTest {
    @Test
    void splitsOnCommasAndOptionallyWhitespace() {
        assertEquals(List.of("a", "b", "c"), ChipValues.split(" a, b c\n", true));
        assertEquals(List.of("a", "b c"), ChipValues.split("a;; b c ,", false));
        assertEquals(List.of(), ChipValues.split(null, true));
    }

    @Test
    void normalizesCaseTrimsAndDedupes() {
        assertEquals(List.of("GET", "POST"), ChipValues.normalize(Arrays.asList(" get", "POST", "Get", "", null), ChipValues.Case.UPPER));
        assertEquals(List.of("A", "a"), ChipValues.normalize(List.of("A", "a", "A "), ChipValues.Case.KEEP));
        assertEquals(List.of("x-token"), ChipValues.normalize(List.of("X-Token", "x-token"), ChipValues.Case.LOWER));
    }

    @Test
    void addAppendsParsedChips() {
        assertEquals(List.of("GET", "HEAD", "PUT"), ChipValues.add(List.of("GET"), "head, put get", ChipValues.Case.UPPER, true));
    }

    @Test
    void toggleOrderFollowsOptionsAndKeepsUnknownValues() {
        List<String> options = List.of("GET", "HEAD", "POST");
        assertEquals(List.of("GET", "POST", "*"), ChipValues.ordered(options, List.of("*", "post", "GET"), ChipValues.Case.UPPER));
    }
}
