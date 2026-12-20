package io.github.term4.polyp.testsupport;

import io.github.term4.polyp.platform.clientmods.Capability;
import io.github.term4.polyp.platform.clientmods.ClientMod;
import io.github.term4.polyp.platform.clientmods.ModSession;
import io.github.term4.polyp.platform.compatibility.CompatState;
import net.minestom.server.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.ToIntFunction;

/** Mod sessions without a client: what they offer is given, what they are sent is recorded. */
public final class TestMods {

    private TestMods() {}

    public static Session session(String id, int priority, boolean advertised, Capability... offers) {
        return session(id, c -> priority, advertised, offers);
    }

    public static Session session(String id, ToIntFunction<Capability> priority, boolean advertised, Capability... offers) {
        return new Session(new Mod(id, priority), Set.of(offers), advertised);
    }

    /** {@code state} defers exactly {@code capabilities}. */
    public static void defer(CompatState state, Capability... capabilities) {
        state.mods().attach(session("test", 0, true, capabilities));
        state.mods().assign(Set.of(capabilities));
        state.deferralsChanged();
    }

    public record Mod(String id, ToIntFunction<Capability> rank) implements ClientMod {
        @Override public int priority(@NotNull Capability capability) { return rank.applyAsInt(capability); }
        @Override public @NotNull Set<String> channels() { return Set.of(); }
        @Override public @Nullable ModSession handshake(@NotNull Player player, @NotNull String channel, byte @NotNull [] data) { return null; }
    }

    public static final class Session implements ModSession {
        private final Mod mod;
        private final Set<Capability> offers;
        private final boolean advertised;
        public final List<Set<Capability>> sent = new CopyOnWriteArrayList<>();

        Session(Mod mod, Set<Capability> offers, boolean advertised) {
            this.mod = mod;
            this.offers = offers;
            this.advertised = advertised;
        }

        @Override public @NotNull ClientMod mod() { return mod; }
        @Override public @NotNull String version() { return "test"; }
        @Override public @NotNull Set<Capability> offers() { return offers; }
        @Override public boolean advertised() { return advertised; }
        @Override public void send(@NotNull Player player, @NotNull Map<Capability, Map<String, Double>> on, @NotNull Set<Capability> required) { sent.add(Set.copyOf(on.keySet())); }
        @Override public @Nullable String channel(@NotNull Capability c) {
            return c.kind() == Capability.Kind.WIRE ? mod.id() + ":" + c.id() : null;
        }
    }
}
