package dev.nquangit.corestra.session;

import com.fasterxml.jackson.annotation.JsonAutoDetect;
import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/** Which live-traffic sources (Burp tool types) a Session profile applies to. */
@JsonAutoDetect(fieldVisibility = JsonAutoDetect.Visibility.ANY)
public record SessionToolSources(
        @JsonProperty("allBurpTools") boolean allBurpTools,
        @JsonProperty("burpTools") List<String> burpTools,
        @JsonProperty("extensions") boolean extensions) {
    /**
     * Values allowed in {@link #burpTools()}, in display order. {@code OTHER} covers every Burp tool type not
     * otherwise listed here and not {@code EXTENSIONS}.
     */
    public static final List<String> CHOICES = List.of("PROXY", "REPEATER", "INTRUDER", "SCANNER", "OTHER");
    /** Legacy behaviour: every Burp tool, not other extensions. */
    public static final SessionToolSources DEFAULT = new SessionToolSources(true, List.of(), false);

    /** Creates an immutable, normalized source selection. */
    @JsonCreator
    public SessionToolSources {
        List<String> normalized = Objects.requireNonNullElse(burpTools, List.<String>of()).stream()
                .map(value -> value == null ? "" : value.strip().toUpperCase(Locale.ROOT))
                .filter(value -> !value.isBlank())
                .distinct()
                .toList();
        normalized.stream().filter(value -> !CHOICES.contains(value)).findFirst()
                .ifPresent(value -> { throw new IllegalArgumentException("Unsupported tool source: " + value); });
        burpTools = normalized.stream().sorted(Comparator.comparingInt(CHOICES::indexOf)).toList();
    }

    /** Returns whether this source selection permits the supplied tool type. */
    public boolean allows(String toolTypeName) {
        String tool = toolTypeName == null ? "" : toolTypeName.strip().toUpperCase(Locale.ROOT);
        if (tool.isBlank()) return true;
        if ("EXTENSIONS".equals(tool)) return extensions;
        if (allBurpTools) return true;
        if (CHOICES.contains(tool) && !"OTHER".equals(tool)) return burpTools.contains(tool);
        return burpTools.contains("OTHER");
    }

    /** Returns true when no source at all is selected. */
    public boolean matchesNothing() {
        return !allBurpTools && burpTools.isEmpty() && !extensions;
    }

    /** Returns human-readable text for a Matches summary. */
    public String describe() {
        List<String> items;
        if (allBurpTools) {
            items = extensions ? List.of("any Burp tool", "any extension") : List.of("any Burp tool");
        } else {
            var selected = new ArrayList<String>();
            burpTools.forEach(tool -> selected.add(switch (tool) {
                case "OTHER" -> "other Burp tools";
                default -> tool.charAt(0) + tool.substring(1).toLowerCase(Locale.ROOT);
            }));
            if (extensions) selected.add("any extension");
            items = selected;
        }
        if (items.isEmpty()) return "no source";
        if (items.size() == 1) return items.getFirst();
        return String.join(", ", items.subList(0, items.size() - 1)) + " or " + items.getLast();
    }
}
