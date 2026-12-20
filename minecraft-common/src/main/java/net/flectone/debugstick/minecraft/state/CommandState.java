package net.flectone.debugstick.minecraft.state;

import com.github.retrooper.packetevents.protocol.chat.Node;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerDeclareCommands;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerTabComplete;
import java.time.Duration;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Predicate;
import net.flectone.debugstick.common.ComponentAssertions;
import net.kyori.adventure.text.Component;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

/**
 * Mirrors declared Brigadier command trees ({@code DECLARE_COMMANDS}) and tab-completion responses
 * ({@code TAB_COMPLETE}) visible to the client.
 */
@NullMarked
public final class CommandState {

    private final StateWaiter waiter = new StateWaiter();
    private final List<TabCompletionResponse> completionHistory = new CopyOnWriteArrayList<>();

    private volatile Set<String> visibleRootCommands = Set.of();

    public void onDeclareCommands(WrapperPlayServerDeclareCommands packet) {
        List<Node> nodes = packet.getNodes();
        int rootIndex = packet.getRootIndex();
        Set<String> commands = new LinkedHashSet<>();

        if (rootIndex >= 0 && rootIndex < nodes.size()) {
            Node root = nodes.get(rootIndex);
            for (int childIndex : root.getChildren()) {
                if (childIndex >= 0 && childIndex < nodes.size()) {
                    nodes.get(childIndex).getName().ifPresent(name -> commands.add(name.toLowerCase(Locale.ROOT)));
                }
            }
        }

        this.visibleRootCommands = Set.copyOf(commands);
        waiter.notifyUpdated();
    }

    public void onTabComplete(WrapperPlayServerTabComplete packet) {
        int transactionId = packet.getTransactionId().orElse(-1);
        List<Suggestion> suggestions = packet.getCommandMatches().stream()
                .map(match -> new Suggestion(match.getText(), match.getTooltip().orElse(null)))
                .toList();
        completionHistory.add(new TabCompletionResponse(transactionId, suggestions));
        waiter.notifyUpdated();
    }

    public Set<String> visibleRootCommands() {
        return visibleRootCommands;
    }

    public boolean hasCommand(String commandName) {
        String normalized = commandName.startsWith("/") ? commandName.substring(1) : commandName;
        return visibleRootCommands.contains(normalized.toLowerCase(Locale.ROOT));
    }

    public void awaitCommand(String commandName, Duration timeout) {
        waiter.awaitNonNull(
                () -> hasCommand(commandName) ? Boolean.TRUE : null,
                timeout,
                "command '/" + commandName + "' in DECLARE_COMMANDS (visible=" + visibleRootCommands.size() + ")"
        );
    }

    public void awaitCommandsLoaded(Duration timeout) {
        waiter.awaitNonNull(
                () -> !visibleRootCommands.isEmpty() ? Boolean.TRUE : null,
                timeout,
                "non-empty DECLARE_COMMANDS tree"
        );
    }

    public int markCompletions() {
        return completionHistory.size();
    }

    public List<TabCompletionResponse> completionsSince(int mark) {
        List<TabCompletionResponse> snapshot = List.copyOf(completionHistory);
        if (mark >= snapshot.size()) {
            return List.of();
        }

        return snapshot.subList(Math.max(0, mark), snapshot.size());
    }

    public TabCompletionResponse awaitCompletionSince(
            int mark,
            Predicate<TabCompletionResponse> predicate,
            Duration timeout
    ) {
        return waiter.awaitNonNull(
                () -> completionsSince(mark).stream().filter(predicate).findFirst().orElse(null),
                timeout,
                "TAB_COMPLETE response matching predicate"
        );
    }

    @NullMarked
    public record Suggestion(String text, @Nullable Component tooltip) {

        public String tooltipPlain() {
            return tooltip != null ? ComponentAssertions.plainText(tooltip) : "";
        }

    }

    @NullMarked
    public record TabCompletionResponse(int transactionId, List<Suggestion> suggestions) {

        public List<String> texts() {
            return suggestions.stream().map(Suggestion::text).toList();
        }

        public boolean contains(String expected) {
            return suggestions.stream().anyMatch(suggestion -> suggestion.text().equalsIgnoreCase(expected));
        }

    }

}
