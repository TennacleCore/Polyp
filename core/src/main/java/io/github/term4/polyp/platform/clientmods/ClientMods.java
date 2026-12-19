package io.github.term4.polyp.platform.clientmods;

import io.github.term4.polyp.platform.player.PolypPlayer;
import io.github.term4.polyp.tracking.ClientInfoTracker;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.minestom.server.entity.Player;
import org.jetbrains.annotations.NotNull;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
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
    private volatile Predicate<Player> debug = p -> false;
    private volatile Function<Player, Map<Capability, List<String>>> order = p -> Map.of();

    public ClientMods(@NotNull ClientInfoTracker clientInfo) { this.clientInfo = clientInfo; }

    /** Replaces a mod registered under the same id. */
    public void register(@NotNull ClientMod mod) {
        mods.removeIf(m -> m.id().equals(mod.id()));
        mods.add(mod);
        for (String channel : mod.channels()) {
            clientInfo.onPluginMessage(channel, (player, data) -> onMessage(mod, player, channel, data));
        }
    }

    public @NotNull List<ClientMod> mods() { return List.copyOf(mods); }

    /** A source of wanted capabilities, asked on every {@link #apply}. */
    public void demand(@NotNull Function<Player, Set<Capability>> source) { demand.add(source); }

    /** Per player, per capability: mod ids to prefer, first wins. */
    public void order(@NotNull Function<Player, Map<Capability, List<String>>> source) { this.order = source; }

    /** Players who get each send narrated in chat. */
    public void debug(@NotNull Predicate<Player> on) { this.debug = on; }

    private void onMessage(ClientMod mod, Player player, String channel, byte[] data) {
        if (!(player instanceof PolypPlayer op)) return;
        ModSession current = op.compat().mods().session(mod.id());
        if (current != null && current.receive(channel, data)) {
            op.compat().deferralsChanged();
            if (debug.test(player)) say(player, mod.id() + ": applied " + op.compat().mods());
            return;
        }
        ModSession session = mod.handshake(player, channel, data);
        if (session == null) return;
        op.compat().mods().attach(session);
        apply(player);
        // items sent in the join window were viewed as if nothing was deferred
        player.getInventory().update(player);
    }

    /** Re-asks every demand source and re-sends each mod its whole set: a client handshakes once, so a profile change must re-push. */
    public void apply(@NotNull Player player) {
        if (!(player instanceof PolypPlayer op)) return;
        ClientModState state = op.compat().mods();
        boolean narrate = debug.test(player);
        if (!state.any()) {
            // one skip on join is normal: the first config apply precedes the mod's handshake
            if (narrate) say(player, "skipped: no mod handshake from this client (yet)");
            return;
        }
        Set<Capability> wanted = new HashSet<>();
        for (Function<Player, Set<Capability>> source : demand) wanted.addAll(source.apply(player));
        Map<ModSession, Set<Capability>> sends = state.assign(wanted, order.apply(player));
        op.compat().deferralsChanged();
        sends.forEach((session, on) -> {
            session.send(player, on);
            if (narrate) say(player, session.mod().id() + " " + session.version() + ": sent " + on.size() + ": "
                    + on.stream().map(Capability::id).sorted().collect(Collectors.joining(", ")));
        });
    }

    private static void say(Player player, String line) {
        player.sendMessage(Component.text("[mods] " + line, NamedTextColor.GRAY));
    }
}
