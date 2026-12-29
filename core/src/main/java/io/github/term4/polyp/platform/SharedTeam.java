package io.github.term4.polyp.platform;

import java.util.concurrent.ConcurrentHashMap;
import java.util.UUID;
import java.util.Collection;
import net.minestom.server.network.packet.server.SendablePacket;
import net.minestom.server.network.ConnectionState;
import io.github.term4.polyp.platform.player.ViewRewrites;
import io.github.term4.polyp.platform.player.PolypPlayer;
import java.util.Set;
import java.util.HashSet;
import io.github.term4.polyp.Polyp;
import net.minestom.server.MinecraftServer;
import net.minestom.server.entity.Player;
import net.minestom.server.event.EventFilter;
import net.minestom.server.event.EventNode;
import net.minestom.server.event.player.PlayerDisconnectEvent;
import net.minestom.server.event.trait.PlayerEvent;
import net.minestom.server.network.packet.server.play.TeamsPacket.CollisionRule;
import net.minestom.server.network.packet.server.play.TeamsPacket;
import net.minestom.server.scoreboard.Team;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The ONE lib scoreboard team ({@code polyp_lib}). Client-side team membership is exclusive - a later add to another team
 * silently moves the entity off the previous one - so every team-borne fix shares this roster; separate lib teams would
 * erase each other's members on the client. Members = the union of per-feature enrollments. Cosmetically neutral: no
 * color/prefix, friendly fire off ({@link Reason#ARROW_VISIBILITY} requires it; harmless otherwise - server-side damage
 * ignores teams).
 *
 * <p>{@link Reason#NO_PUSH}: entity pushback is CLIENT-predicted, and the only vanilla-wire off switch is
 * {@code collisionRule NEVER}. Players only - the client computes every push against its LOCAL player
 * ({@code EntitySelector.pushableBy}), so the player's own NEVER membership blocks pushes both ways against anything;
 * mobs never need the team. The rule is NEVER while anyone is enrolled for it, ALWAYS otherwise (an arrow-vis-only
 * server keeps vanilla pushes).
 *
 * <p>An app that runs its own scoreboard teams (nametag colors, spectator groups) must keep players off this roster
 * (disable the knobs) and set {@code collisionRule NEVER} / friendly-fire flags on ITS teams instead. Scoreboard teams
 * cannot express per-pair behavior at all, only partitions - see the compat docs.
 *
 * <p>A game's own scoreboard teams (Grotto's tab ordering) {@link #suspend} a member here for their stay: the
 * client's one team slot is theirs, and the member's no-push rides that team's collision rule ({@link #wantsNoPush}).
 */
public final class SharedTeam {

    /** Why a player is on the roster; membership is the union of reasons. */
    public enum Reason {
        /** 1.8 arrow-visibility fix: shooter and target must share a friendly-fire-off team. */
        ARROW_VISIBILITY,
        /** {@code CompatConfig.disableEntityPush}: collision rule NEVER while anyone is enrolled for this. */
        NO_PUSH,
        /** A spectator occupies the game world - landed inside the player they watch - so they ride the no-push
         *  roster like any occupant. Set by the app's spectator body policy, untouched by the compat re-evaluation
         *  on spawn. (As a side effect a 1.8 spectator's own tab row then keys on the same team as the players.) */
        SPECTATOR
    }

    private static final String TEAM_NAME = "polyp_lib"; // <=16 chars (the 1.8 wire limit)

    private static Team team;
    private static final Map<String, EnumSet<Reason>> roster = new HashMap<>();
    // username -> the profile name their 1.8 tab entry carries (a game's sort name), while it differs
    private static final Map<String, String> aliases = new HashMap<>();
    private static final Set<String> suspended = new HashSet<>();
    // viewer -> the names teams of the app's own hold on that one client
    private static final Map<UUID, Set<String>> claims = new ConcurrentHashMap<>();

    private SharedTeam() {}

    /** Installs the disconnect cleanup. Called by {@code Polyp.init()}. */
    public static void install(Polyp polyp) {
        EventNode<@NotNull PlayerEvent> node = EventNode.type("polyp:shared-team", EventFilter.PLAYER);
        node.addListener(PlayerDisconnectEvent.class, e -> onDisconnect(e.getPlayer()));
        polyp.install(node);
        ViewRewrites.register(SharedTeam::withoutClaimed);
    }

    /**
     * {@code viewer}'s client holds {@code names} on teams sent to it alone (a replay's lineup, whose real players are
     * online): this roster's changes to them skip that client until {@link #release}. Claim before sending the teams.
     */
    public static synchronized void claim(@NotNull Player viewer, @NotNull Collection<String> names) {
        claims.put(viewer.getUuid(), Set.copyOf(names));
    }

    /** Ends {@link #claim}, once the app's own teams are off the client. */
    public static synchronized void release(@NotNull Player viewer) {
        if (claims.remove(viewer.getUuid()) != null && team != null) refresh(viewer);
    }

    // a modern client disconnects on a removal from a team it does not hold the name on
    private static SendablePacket withoutClaimed(PolypPlayer viewer, SendablePacket packet) {
        Set<String> held = claims.get(viewer.getUuid());
        if (held == null || !(SendablePacket.extractServerPacket(ConnectionState.PLAY, packet) instanceof TeamsPacket teams)
                || !teams.teamName().equals(TEAM_NAME)) return packet;
        return switch (teams.action()) {
            case TeamsPacket.AddEntitiesToTeamAction add ->
                    new TeamsPacket(TEAM_NAME, new TeamsPacket.AddEntitiesToTeamAction(without(add.entities(), held)));
            case TeamsPacket.RemoveEntitiesToTeamAction remove ->
                    new TeamsPacket(TEAM_NAME, new TeamsPacket.RemoveEntitiesToTeamAction(without(remove.entities(), held)));
            case TeamsPacket.CreateTeamAction create ->
                    new TeamsPacket(TEAM_NAME, new TeamsPacket.CreateTeamAction(create.settings(), without(create.entities(), held)));
            default -> packet;
        };
    }

    private static List<String> without(Collection<String> names, Set<String> held) {
        return names.stream().filter(name -> !held.contains(name)).toList();
    }

    /** Enrolls or withdraws {@code player} for {@code reason}; each feature calls this on its own config re-evaluation. */
    public static synchronized void set(@NotNull Player player, @NotNull Reason reason, boolean on) {
        String name = player.getUsername();
        EnumSet<Reason> reasons = roster.get(name);
        if (on) {
            if (reasons == null) roster.put(name, reasons = EnumSet.noneOf(Reason.class));
            if (!reasons.add(reason)) return;
        } else {
            if (reasons == null || !reasons.remove(reason)) return;
            if (reasons.isEmpty()) roster.remove(name);
        }
        sync(name);
        if (team != null) refresh(player);
    }

    // a joiner enrols at spawn, before broadcasts reach them: the play-init CREATE they already hold carries the
    // previous rule and roster, so they get the current ones directly
    private static void refresh(Player player) {
        player.sendPacket(new TeamsPacket(TEAM_NAME, new TeamsPacket.UpdateTeamAction(new TeamsPacket.Settings(
                team.getTeamDisplayName(), team.getPrefix(), team.getSuffix(), team.getNameTagVisibility(),
                team.getCollisionRule(), team.getTeamColor(), team.getFriendlyFlags()))));
        if (!team.getMembers().isEmpty()) {
            player.sendPacket(new TeamsPacket(TEAM_NAME, new TeamsPacket.AddEntitiesToTeamAction(List.copyOf(team.getMembers()))));
        }
    }

    /**
     * The profile name {@code player}'s 1.8 tab entry carries when a game gives them a sort name; {@code null}
     * clears it. A 1.8 client resolves a tab entry's team ({@code NetworkPlayerInfo.getPlayerTeam}) AND a player
     * entity's team ({@code EntityPlayer.getTeam}, the gate on {@code canAttackPlayer}) BY THAT NAME. A renamed
     * member must therefore sit on the roster under the alias too, or that client sees them teamless: the tab
     * sorts them ahead of their teammates, and the arrow-visibility fix silently stops holding for them.
     */
    public static synchronized void alias(@NotNull Player player, @Nullable String alias) {
        String name = player.getUsername();
        String old = alias == null ? aliases.remove(name) : aliases.put(name, alias);
        if (old != null && !old.equals(alias) && team != null && team.getMembers().contains(old)) team.removeMember(old);
        sync(name);
        if (team != null) refresh(player);
    }

    /** Off the wire while a game's own team holds the client's slot; the reasons stay and return on {@code false}. */
    public static synchronized void suspend(@NotNull Player player, boolean on) {
        String name = player.getUsername();
        if (!(on ? suspended.add(name) : suspended.remove(name))) return;
        sync(name);
        if (team != null) refresh(player);
    }

    /** Enrolled for no-push ({@link Reason#NO_PUSH}, or a {@link Reason#SPECTATOR} inside a body): what a game's own
     *  team's collision rule carries while it holds {@code player}. */
    public static synchronized boolean wantsNoPush(@NotNull Player player) {
        EnumSet<Reason> reasons = roster.get(player.getUsername());
        return reasons != null && (reasons.contains(Reason.NO_PUSH) || reasons.contains(Reason.SPECTATOR));
    }

    private static synchronized void onDisconnect(Player player) {
        String name = player.getUsername();
        if (roster.remove(name) != null) sync(name); // with the alias still mapped, so it leaves the team too
        aliases.remove(name);
        suspended.remove(name);
        claims.remove(player.getUuid());
    }

    /** Reconciles the Minestom team with the roster: membership for {@code name}, collision rule for everyone. */
    private static void sync(String name) {
        boolean member = roster.containsKey(name) && !suspended.contains(name);
        if (team == null) {
            if (!member) return;
            // default team flags = friendly fire off; registration broadcasts to everyone online, and Minestom
            // sends all registered teams (with members) to each later joiner in the play init
            team = MinecraftServer.getTeamManager().createBuilder(TEAM_NAME).collisionRule(wantedRule()).build();
        }
        CollisionRule rule = wantedRule();
        if (team.getCollisionRule() != rule) team.updateCollisionRule(rule);
        String alias = aliases.get(name);
        for (String wire : alias == null ? List.of(name) : List.of(name, alias)) {
            if (member && !team.getMembers().contains(wire)) team.addMember(wire);
            else if (!member && team.getMembers().contains(wire)) team.removeMember(wire);
        }
    }

    private static CollisionRule wantedRule() {
        for (EnumSet<Reason> reasons : roster.values()) {
            if (reasons.contains(Reason.NO_PUSH)) return CollisionRule.NEVER;
        }
        return CollisionRule.ALWAYS;
    }
}
