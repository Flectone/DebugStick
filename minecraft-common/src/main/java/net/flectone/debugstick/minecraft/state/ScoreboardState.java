package net.flectone.debugstick.minecraft.state;

import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerDisplayScoreboard;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerResetScore;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerScoreboardObjective;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerTeams;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerUpdateScore;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

/**
 * Mirrors client-visible scoreboard teams ({@code TEAMS}) and objectives/sidebar scores.
 */
@NullMarked
public final class ScoreboardState {

    private static final int SIDEBAR_SLOT = 1;

    private final Map<String, MutableTeam> teams = new ConcurrentHashMap<>();
    private final Map<String, MutableObjective> objectives = new ConcurrentHashMap<>();
    private final StateWaiter waiter = new StateWaiter();

    private volatile @Nullable String sidebarObjectiveName;

    public void onTeamPacket(WrapperPlayServerTeams packet) {
        String name = packet.getTeamName();
        WrapperPlayServerTeams.TeamMode mode = packet.getTeamMode();

        if (mode == WrapperPlayServerTeams.TeamMode.REMOVE) {
            teams.remove(name);
            waiter.notifyUpdated();
            return;
        }

        MutableTeam team = teams.computeIfAbsent(name, MutableTeam::new);
        if (mode == WrapperPlayServerTeams.TeamMode.CREATE || mode == WrapperPlayServerTeams.TeamMode.UPDATE) {
            packet.getTeamInfo().ifPresent(info -> {
                team.displayName = info.getDisplayName();
                team.prefix = info.getPrefix();
                team.suffix = info.getSuffix();
                team.color = info.getColor();
                team.tagVisibility = info.getTagVisibility();
                team.collisionRule = info.getCollisionRule();
            });
        }

        if (mode == WrapperPlayServerTeams.TeamMode.CREATE || mode == WrapperPlayServerTeams.TeamMode.ADD_ENTITIES) {
            team.members.addAll(packet.getPlayers());
        } else if (mode == WrapperPlayServerTeams.TeamMode.REMOVE_ENTITIES) {
            team.members.removeAll(packet.getPlayers());
        }

        waiter.notifyUpdated();
    }

    public void onObjectivePacket(WrapperPlayServerScoreboardObjective packet) {
        String name = packet.getName();
        if (packet.getMode() == WrapperPlayServerScoreboardObjective.ObjectiveMode.REMOVE) {
            objectives.remove(name);
            if (name.equals(sidebarObjectiveName)) {
                sidebarObjectiveName = null;
            }

            waiter.notifyUpdated();
            return;
        }

        MutableObjective objective = objectives.computeIfAbsent(name, MutableObjective::new);
        objective.displayName = packet.getDisplayName();
        waiter.notifyUpdated();
    }

    public void onDisplayScoreboard(WrapperPlayServerDisplayScoreboard packet) {
        if (packet.getPosition() == SIDEBAR_SLOT) {
            sidebarObjectiveName = packet.getScoreName().isEmpty() ? null : packet.getScoreName();
            waiter.notifyUpdated();
        }
    }

    public void onUpdateScore(WrapperPlayServerUpdateScore packet) {
        MutableObjective objective = objectives.computeIfAbsent(packet.getObjectiveName(), MutableObjective::new);
        if (packet.getAction() == WrapperPlayServerUpdateScore.Action.REMOVE_ITEM) {
            objective.scores.remove(packet.getEntityName());
        } else {
            int value = packet.getValue().orElse(0);
            String label = packet.getEntityDisplayName() != null
                    ? PlainTextComponentSerializer.plainText().serialize(packet.getEntityDisplayName())
                    : packet.getEntityName();
            objective.scores.put(packet.getEntityName(), new ScoreEntry(packet.getEntityName(), label, value));
        }

        waiter.notifyUpdated();
    }

    public void onResetScore(WrapperPlayServerResetScore packet) {
        String objectiveName = packet.getObjective();
        if (objectiveName != null) {
            MutableObjective objective = objectives.get(objectiveName);
            if (objective != null) {
                objective.scores.remove(packet.getTargetName());
            }
        } else {
            for (MutableObjective objective : objectives.values()) {
                objective.scores.remove(packet.getTargetName());
            }
        }

        waiter.notifyUpdated();
    }

    public @Nullable TeamState team(String teamName) {
        MutableTeam team = teams.get(teamName);
        return team != null ? team.snapshot() : null;
    }

    public @Nullable TeamState teamOf(String memberName) {
        for (MutableTeam team : teams.values()) {
            if (team.members.contains(memberName)) {
                return team.snapshot();
            }
        }

        return null;
    }

    public TeamState awaitTeamOf(String memberName, Predicate<TeamState> predicate, Duration timeout) {
        return waiter.awaitNonNull(
                () -> {
                    TeamState team = teamOf(memberName);
                    return team != null && predicate.test(team) ? team : null;
                },
                timeout,
                "TeamState containing member '" + memberName + "'"
        );
    }

    public @Nullable SidebarState sidebar() {
        String objectiveName = sidebarObjectiveName;
        if (objectiveName == null) {
            return null;
        }

        MutableObjective objective = objectives.get(objectiveName);
        return objective != null ? objective.snapshot() : null;
    }

    public SidebarState awaitSidebar(Predicate<SidebarState> predicate, Duration timeout) {
        return waiter.awaitNonNull(
                () -> {
                    SidebarState current = sidebar();
                    return current != null && predicate.test(current) ? current : null;
                },
                timeout,
                "SidebarState matching predicate"
        );
    }

    @NullMarked
    public record TeamState(
            String name,
            Component displayName,
            Component prefix,
            Component suffix,
            @Nullable NamedTextColor color,
            WrapperPlayServerTeams.@Nullable NameTagVisibility tagVisibility,
            WrapperPlayServerTeams.@Nullable CollisionRule collisionRule,
            Set<String> members
    ) {

        public String prefixPlain() {
            return PlainTextComponentSerializer.plainText().serialize(prefix);
        }

        public String suffixPlain() {
            return PlainTextComponentSerializer.plainText().serialize(suffix);
        }

    }

    @NullMarked
    public record ScoreEntry(String entryName, String displayPlain, int score) {
    }

    @NullMarked
    public record SidebarState(String objectiveName, Component title, Map<String, ScoreEntry> scores) {

        public String titlePlain() {
            return PlainTextComponentSerializer.plainText().serialize(title);
        }

        public boolean containsLine(String substring) {
            return scores.values().stream()
                    .anyMatch(entry -> entry.displayPlain().contains(substring) || entry.entryName().contains(substring));
        }

    }

    private static final class MutableTeam {

        private final String name;
        private volatile Component displayName = Component.empty();
        private volatile Component prefix = Component.empty();
        private volatile Component suffix = Component.empty();
        private volatile @Nullable NamedTextColor color;
        private volatile WrapperPlayServerTeams.@Nullable NameTagVisibility tagVisibility;
        private volatile WrapperPlayServerTeams.@Nullable CollisionRule collisionRule;
        private final Set<String> members = ConcurrentHashMap.newKeySet();

        private MutableTeam(String name) {
            this.name = name;
        }

        private TeamState snapshot() {
            return new TeamState(name, displayName, prefix, suffix, color, tagVisibility, collisionRule, Set.copyOf(members));
        }

    }

    private static final class MutableObjective {

        private final String name;
        private volatile Component displayName = Component.empty();
        private final Map<String, ScoreEntry> scores = new ConcurrentHashMap<>();

        private MutableObjective(String name) {
            this.name = name;
        }

        private SidebarState snapshot() {
            return new SidebarState(name, displayName, new LinkedHashMap<>(scores));
        }

    }

}
