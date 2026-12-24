package io.github.term4.polyp.platform.clientmods;

import io.github.term4.polyp.platform.player.PolypPlayer;
import io.github.term4.polyp.tracking.ClientInfoTracker;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.minestom.server.entity.Player;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BiPredicate;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/**
 * The arbiter: systems say which {@link Capability capabilities} they want deferred ({@link #demand}), each
 * registered {@link ClientMod} says what its client offers, and every wanted capability goes to one mod at most.
 */
public final class ClientMods {

    private final ClientInfoTracker clientInfo;
    private final List<ClientMod> mods = new CopyOnWriteArrayList<>();
    private final List<Function<Player, Set<Capability>>> demand = new CopyOnWriteArrayList<>();
    private final List<Function<Player, Map<Capability, List<String>>>> order = new CopyOnWriteArrayList<>();
    private final List<Function<Player, Map<Capability, Map<String, Double>>>> values = new CopyOnWriteArrayList<>();
    private final List<Function<Player, Map<Capability, Map<String, List<Double>>>>> choices = new CopyOnWriteArrayList<>();
    private final List<Function<Player, ModContext>> context = new CopyOnWriteArrayList<>();
    private final List<Function<Player, List<ModProfile>>> profiles = new CopyOnWriteArrayList<>();
    private final List<Function<Player, List<ModContext>>> games = new CopyOnWriteArrayList<>();
    private final List<BiPredicate<Player, Capability>> required = new CopyOnWriteArrayList<>();
    private final List<Predicate<Player>> debug = new CopyOnWriteArrayList<>();

    public ClientMods(@NotNull ClientInfoTracker clientInfo) {
        this.clientInfo = clientInfo;
        // a client handshakes once, so a new or replaced session gets the whole set
        clientInfo.views().register("mods", player -> player.compat().mods().sessions(), this::apply);
    }

    /** Replaces a mod registered under the same id; a channel another mod holds is refused. */
    public void register(@NotNull ClientMod mod) {
        for (ClientMod other : mods) {
            if (other.id().equals(mod.id())) continue;
            for (String channel : mod.channels()) {
                if (other.channels().contains(channel)) {
                    throw new IllegalArgumentException(mod.id() + ": channel " + channel + " belongs to " + other.id());
                }
            }
        }
        mods.removeIf(m -> m.id().equals(mod.id()));
        mods.add(mod);
        for (String channel : mod.channels()) {
            clientInfo.onPluginMessage(channel, (player, data) -> onMessage(mod, player, channel, data));
        }
    }

    public @NotNull List<ClientMod> mods() { return List.copyOf(mods); }

    /** A source of wanted capabilities, asked on every {@link #apply}. */
    public void demand(@NotNull Function<Player, Set<Capability>> source) { demand.add(source); }

    /** Per player, per capability: mod ids to prefer, first wins. An earlier source's ids rank above a later one's. */
    public void order(@NotNull Function<Player, Map<Capability, List<String>>> source) { order.add(source); }

    /** A source of numbers for capabilities, by key; a later one wins a key both set. */
    public void values(@NotNull Function<Player, Map<Capability, Map<String, Double>>> source) { values.add(source); }

    /** A source of values a player may pick among for a capability's key; a later one wins a key both offer. */
    public void choices(@NotNull Function<Player, Map<Capability, Map<String, List<Double>>>> source) { choices.add(source); }

    /** The last source that answers non-null wins. */
    public void context(@NotNull Function<Player, ModContext> source) { context.add(source); }

    public void profiles(@NotNull Function<Player, List<ModProfile>> source) { profiles.add(source); }

    /** Every game the player could be put in, for a mod to bind looks to before it is ever played. */
    public void games(@NotNull Function<Player, List<ModContext>> source) { games.add(source); }

    /** A source of what a player may not turn off in their mod, by any source. */
    public void required(@NotNull BiPredicate<Player, Capability> source) { required.add(source); }

    private boolean requires(Player player, Capability capability) {
        for (BiPredicate<Player, Capability> source : required) if (source.test(player, capability)) return true;
        return false;
    }

    /** Players who get each send narrated in chat, by any source. */
    public void debug(@NotNull Predicate<Player> on) { debug.add(on); }

    private Map<Capability, List<String>> orderFor(Player player) {
        if (order.size() == 1) return order.getFirst().apply(player);
        Map<Capability, List<String>> merged = new HashMap<>();
        for (Function<Player, Map<Capability, List<String>>> source : order) {
            source.apply(player).forEach((c, ids) -> {
                List<String> into = merged.computeIfAbsent(c, k -> new ArrayList<>());
                for (String id : ids) if (!into.contains(id)) into.add(id);
            });
        }
        return merged;
    }

    private boolean narrates(Player player) {
        for (Predicate<Player> on : debug) if (on.test(player)) return true;
        return false;
    }

    private void onMessage(ClientMod mod, Player player, String channel, byte[] data) {
        if (!(player instanceof PolypPlayer op) || !mods.contains(mod)) return; // a replaced mod's channel
        ModSession current = op.compat().mods().session(mod.id());
        if (current != null && current.receive(channel, data)) {
            op.compat().deferralsChanged();
            if (narrates(player)) say(player, mod.id() + ": applied " + op.compat().mods());
        } else {
            ModSession session = mod.handshake(player, channel, data);
            if (session != null) op.compat().mods().attach(session);
        }
    }

    /** To the first of the player's mods that takes one; false when none does. */
    public boolean offerProfile(@NotNull Player player, @NotNull String name, @NotNull Map<String, String> settings) {
        if (!(player instanceof PolypPlayer op)) return false;
        for (ModSession session : op.compat().mods().sessions()) if (session.offerProfile(player, name, settings)) return true;
        return false;
    }

    /** Re-asks every demand source and re-sends each mod its whole set: a client handshakes once, so a profile change must re-push. */
    public void apply(@NotNull Player player) {
        if (!(player instanceof PolypPlayer op)) return;
        ClientModState state = op.compat().mods();
        boolean narrate = narrates(player);
        if (!state.any()) {
            // one skip on join is normal: the first config apply precedes the mod's handshake
            if (narrate) say(player, "skipped: no mod handshake from this client (yet)");
            return;
        }
        Set<Capability> wanted = new HashSet<>();
        for (Function<Player, Set<Capability>> source : demand) wanted.addAll(source.apply(player));
        Map<ModSession, Set<Capability>> sends = state.assign(wanted, orderFor(player));
        op.compat().deferralsChanged();
        Map<Capability, Map<String, Double>> numbers = new HashMap<>();
        for (var source : values) source.apply(player).forEach((c, set) -> numbers.computeIfAbsent(c, k -> new TreeMap<>()).putAll(set));
        Map<Capability, Map<String, List<Double>>> offered = new HashMap<>();
        for (var source : choices) source.apply(player).forEach((c, set) -> offered.computeIfAbsent(c, k -> new TreeMap<>()).putAll(set));
        ModContext in = null;
        for (var source : context) {
            ModContext answer = source.apply(player);
            if (answer != null) in = answer;
        }
        ModContext game = in;
        List<ModProfile> listed = new ArrayList<>();
        for (var source : profiles) listed.addAll(source.apply(player));
        // before the want, so the mod can bind the context to one of them
        if (!listed.isEmpty()) for (ModSession session : state.sessions()) session.listProfiles(player, listed);
        List<ModContext> known = new ArrayList<>();
        for (var source : games) known.addAll(source.apply(player));
        if (!known.isEmpty()) for (ModSession session : state.sessions()) session.listGames(player, known);
        sends.forEach((session, on) -> {
            Map<Capability, Map<String, Double>> send = new HashMap<>();
            Map<Capability, Map<String, List<Double>>> open = new HashMap<>();
            for (Capability c : on) {
                send.put(c, numbers.getOrDefault(c, Map.of()));
                if (offered.containsKey(c)) open.put(c, offered.get(c));
            }
            session.send(player, send, on.stream().filter(c -> requires(player, c)).collect(Collectors.toSet()), open, game);
            if (narrate) say(player, session.mod().id() + " " + session.version() + ": sent " + on.size() + ": "
                    + on.stream().map(Capability::id).sorted().collect(Collectors.joining(", ")));
        });
    }

    private static void say(Player player, String line) {
        player.sendMessage(Component.text("[mods] " + line, NamedTextColor.GRAY));
    }
}
