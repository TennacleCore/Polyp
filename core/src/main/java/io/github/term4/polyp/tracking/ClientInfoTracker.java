package io.github.term4.polyp.tracking;

import net.minestom.server.MinecraftServer;
import io.github.term4.polyp.platform.clientmods.ClientModState;
import io.github.term4.polyp.platform.player.PolypPlayer;
import net.minestom.server.entity.Player;
import net.minestom.server.event.EventFilter;
import net.minestom.server.event.EventNode;
import net.minestom.server.event.player.PlayerPluginMessageEvent;
import net.minestom.server.event.player.PlayerSpawnEvent;
import net.minestom.server.event.trait.PlayerEvent;
import net.minestom.server.tag.Tag;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;

/**
 * Inbound plugin-message hub: protocol detection plus routing of other channels to registered client-mod handlers.
 * Detection is source-agnostic - ViaVersion's connection-details message (the Via on a Velocity proxy sends it;
 * ViaProxy never does) is one producer (toggleable), and
 * {@link #setProtocol} lets the app mark a player from any source of truth (a custom proxy plugin, a whitelist);
 * a mark outranks the Via message. Per-player info lives in a transient tag, so it dies with the player object.
 */
public final class ClientInfoTracker implements Tracker {

    /** ViaVersion's connection-details channel: {@code {"version": <protocol>, ...}} JSON from the Via on a Velocity proxy. */
    public static final String VIA_CONNECTION_DETAILS_CHANNEL = "vv:proxy_details";

    private static final Tag<ClientInfo> CLIENT_INFO = Tag.Transient("polyp:client-info");

    private final Map<String, ClientSource> sources = new ConcurrentHashMap<>();
    private final ClientViews views = new ClientViews(this);

    public ClientInfoTracker(boolean handleConnectionDetails) {
        if (handleConnectionDetails) source(new ViaDetails());
    }

    /** Every change to what a client is known to be runs through its {@link ClientViews#update}. */
    public @NotNull ClientViews views() { return views; }

    private static final class ClientInfo {
        String connectionDetails;
        Integer cachedProtocol;
        Integer markedProtocol;
    }

    /** Register at install, before any player joins. A channel another source holds is refused. */
    public void source(@NotNull ClientSource source) {
        for (String channel : source.channels()) {
            ClientSource other = sources.putIfAbsent(channel, source);
            if (other != null && other != source) throw new IllegalArgumentException("channel " + channel + " already has a source");
        }
    }

    /** One channel's raw payloads, on the network thread; a later handler replaces an earlier one. */
    public void onPluginMessage(@NotNull String channel, @NotNull BiConsumer<Player, byte[]> handler) {
        sources.put(channel, new ClientSource() {
            @Override
            public @NotNull Set<String> channels() { return Set.of(channel); }

            @Override
            public void receive(@NotNull Player player, @NotNull String from, byte @NotNull [] data) { handler.accept(player, data); }
        });
    }

    private final class ViaDetails implements ClientSource {

        @Override
        public @NotNull Set<String> channels() { return Set.of(VIA_CONNECTION_DETAILS_CHANNEL); }

        @Override
        public void receive(@NotNull Player player, @NotNull String channel, byte @NotNull [] data) {
            if (data.length != 0) details(player, new String(data, StandardCharsets.UTF_8));
        }
    }

    @Override
    public EventNode<@NotNull PlayerEvent> node() {
        EventNode<@NotNull PlayerEvent> node = EventNode.type("polyp:client-info-tracker", EventFilter.PLAYER);
        // Fabric gates ClientPlayNetworking#canSend on minecraft:register, so a well-behaved mod never handshakes without it
        node.addListener(PlayerSpawnEvent.class, e -> {
            List<String> channels = sources.keySet().stream().filter(c -> !c.equals(VIA_CONNECTION_DETAILS_CHANNEL)).toList();
            if (!e.isFirstSpawn() || channels.isEmpty()) return;
            e.getPlayer().sendPluginMessage("minecraft:register", String.join("\0", channels).getBytes(StandardCharsets.UTF_8));
        });
        node.addListener(PlayerPluginMessageEvent.class, e -> {
            String channel = e.getIdentifier();
            ClientSource source = sources.get(channel);
            if (source != null) views.update(e.getPlayer(), () -> source.receive(e.getPlayer(), channel, e.getMessage()));
        });
        return node;
    }

    public void setConnectionDetails(Player player, String connectionDetails) {
        views.update(player, () -> details(player, connectionDetails));
    }

    private void details(Player player, String connectionDetails) {
        ClientInfo info = infoOf(player);
        info.connectionDetails = connectionDetails;
        info.cachedProtocol = null;
        rescopeCompat(player);
    }

    /**
     * Marks {@code player}'s protocol from the app's own source of truth (a re-terminating proxy like ViaProxy hides
     * the real client, so only a side channel can know it). A mark outranks the Via details message and syncs the
     * legacy-compat state both ways; {@link ClientVersion#UNKNOWN_PROTOCOL} clears it back to detection.
     */
    public void setProtocol(Player player, int protocolVersion) {
        views.update(player, () -> {
            ClientInfo info = infoOf(player);
            info.markedProtocol = protocolVersion == ClientVersion.UNKNOWN_PROTOCOL ? null : protocolVersion;
            rescopeCompat(player);
        });
    }

    private void rescopeCompat(Player player) {
        if (player instanceof PolypPlayer op) op.compat().protocol(protocolOrAssumed(player));
    }

    private static ClientInfo infoOf(Player player) {
        ClientInfo info = player.getTag(CLIENT_INFO);
        if (info == null) {
            info = new ClientInfo();
            player.setTag(CLIENT_INFO, info);
        }
        return info;
    }

    public @Nullable String getConnectionDetails(Player player) {
        ClientInfo info = player.getTag(CLIENT_INFO);
        return info == null ? null : info.connectionDetails;
    }

    /** What a player reads as while their own protocol is unknown; see {@link #protocolWhenUnknown}. */
    private volatile int whenUnknown = MinecraftServer.PROTOCOL_VERSION;

    /**
     * The protocol a player reads as while theirs has not arrived - the server's own build (so, modern) unless the
     * app says otherwise. Each reader picks its own: a wrong guess at modern only mis-renders until the resync,
     * a wrong guess at legacy can send a modern client 1.8 wire tricks it draws literally.
     */
    public void protocolWhenUnknown(int protocol) {
        this.whenUnknown = protocol;
    }

    /** {@link #getProtocol}, or {@link #protocolWhenUnknown} while the player's own is not known yet. */
    public int protocolOrAssumed(Player player) {
        int protocol = getProtocol(player);
        return protocol == ClientVersion.UNKNOWN_PROTOCOL ? whenUnknown : protocol;
    }

    /**
     * {@link ClientVersion#UNKNOWN_PROTOCOL} until the connection-details message arrives - it lands shortly after login, not
     * during the join events. {@link #protocolOrAssumed} answers for that window instead.
     */
    public int getProtocol(Player player) {
        ClientInfo info = player.getTag(CLIENT_INFO);
        if (info == null) return ClientVersion.UNKNOWN_PROTOCOL;
        if (info.markedProtocol != null) return info.markedProtocol;
        if (info.cachedProtocol != null) return info.cachedProtocol;

        int parsed = ClientVersion.parse(info.connectionDetails);
        if (parsed != ClientVersion.UNKNOWN_PROTOCOL) info.cachedProtocol = parsed;
        return parsed;
    }

    public ClientProfile of(Player player) {
        return new ClientProfile(player, this);
    }

    /** Whether {@code player}'s client does {@code fact} itself, by its version or through a mod. */
    public boolean has(Player player, ClientFact fact) {
        return fact.holds(protocolOrAssumed(player), player instanceof PolypPlayer op ? op.compat().mods() : NO_MODS);
    }

    private static final ClientModState NO_MODS = new ClientModState();

    /** Reads the unknown window as {@link #protocolWhenUnknown}; {@link #getProtocol} distinguishes it. */
    public boolean isLegacy(Player player) {
        return ClientVersion.isLegacy(protocolOrAssumed(player));
    }
}
