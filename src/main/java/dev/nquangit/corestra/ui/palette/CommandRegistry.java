package dev.nquangit.corestra.ui.palette;

import dev.nquangit.corestra.diagnostics.CorestraLog;
import dev.nquangit.corestra.ui.component.ChooserPopup;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Supplier;

/**
 * Commands of the command palette, read from providers each time the palette opens (so names and lists are current).
 * Bootstrap registers one provider per area; a provider that throws is skipped and logged.
 */
public final class CommandRegistry {
    /** Group of commands that do something. Listed first. */
    public static final String ACTIONS = "Actions";
    /** Group of commands that navigate. */
    public static final String GO_TO = "Go to";

    /**
     * One palette row.
     *
     * @param group    section header ({@link #ACTIONS}, {@link #GO_TO}, …)
     * @param label    main text
     * @param detail   muted text (also searched); for an unavailable command, why
     * @param run      runs on the EDT when picked; null = shown muted, not pickable
     * @param children non-empty = a drill-down level instead of {@code run}
     */
    public record Command(String group, String label, String detail, Runnable run, List<Command> children) {
        public Command {
            Objects.requireNonNull(group, "group");
            Objects.requireNonNull(label, "label");
            detail = detail == null ? "" : detail;
            children = children == null ? List.of() : List.copyOf(children);
        }

        public Command(String group, String label, String detail, Runnable run) {
            this(group, label, detail, run, List.of());
        }
    }

    private final List<Supplier<List<Command>>> providers = new CopyOnWriteArrayList<>();

    /** Adds a provider; its commands keep their order inside each group. */
    public void register(Supplier<List<Command>> provider) {
        providers.add(Objects.requireNonNull(provider, "provider"));
    }

    /** Every command: {@link #ACTIONS} first, then {@link #GO_TO}, then other groups; registration order within a group. */
    public List<Command> commands() {
        List<Command> all = new ArrayList<>();
        for (Supplier<List<Command>> provider : providers) {
            try {
                List<Command> provided = provider.get();
                if (provided != null) all.addAll(provided);
            } catch (RuntimeException exception) {
                CorestraLog.warn(CorestraLog.Area.EXTENSION, "Command palette", "Skipped commands that could not be listed",
                        CorestraLog.describe(exception));
            }
        }
        all.sort(Comparator.comparingInt(command -> rank(command.group())));
        return all;
    }

    /** {@link #commands()} as chooser rows, each under its group header. */
    public List<ChooserPopup.Option> options() {
        return commands().stream().map(CommandRegistry::option).toList();
    }

    private static ChooserPopup.Option option(Command command) {
        ChooserPopup.Option option = command.children().isEmpty()
                ? new ChooserPopup.Option(command.label(), command.detail(), false, false, command.run())
                : ChooserPopup.Option.folder(command.label(), command.detail(),
                        command.children().stream().map(CommandRegistry::option).toList());
        return option.inGroup(command.group());
    }

    private static int rank(String group) {
        return ACTIONS.equals(group) ? 0 : GO_TO.equals(group) ? 1 : 2;
    }
}
