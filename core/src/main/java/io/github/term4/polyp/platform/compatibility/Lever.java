package io.github.term4.polyp.platform.compatibility;

import io.github.term4.polyp.platform.clientmods.Capability;
import io.github.term4.polyp.tracking.ClientFact;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.function.Predicate;

/** One way an {@link Effect} reaches a client. Compared by identity: chains share the constants. */
public final class Lever {

    /** A 1.8 client already behaves this way. */
    public static final Lever NATIVE = new Lever("native", null, CompatState::legacyClient);

    private final String id;
    private final @Nullable Capability capability;
    private final Predicate<CompatState> server;

    private Lever(String id, @Nullable Capability capability, Predicate<CompatState> server) {
        this.id = id;
        this.capability = capability;
        this.server = server;
    }

    /** Taken once the arbiter gave {@code capability} to one of the client's mods. */
    public static @NotNull Lever mod(@NotNull Capability capability) {
        return new Lever("mod:" + capability.id(), capability, s -> false);
    }

    /** Nothing to do: the client does {@code fact} itself. Its mod is not asked for it here. */
    public static @NotNull Lever has(@NotNull String id, @NotNull ClientFact fact) {
        return new Lever(id, null, s -> s.has(fact));
    }

    public static @NotNull Lever server(@NotNull String id, @NotNull Predicate<CompatState> takes) {
        return new Lever(id, null, takes);
    }

    public static @NotNull Lever server(@NotNull String id) { return server(id, s -> true); }

    public @NotNull String id() { return id; }

    /** Null for a server or native lever. */
    public @Nullable Capability capability() { return capability; }

    boolean takes(CompatState state) {
        return capability != null ? state.mods().defers(capability) : server.test(state);
    }

    /** Before arbitration: a mod lever counts if a session could take it. */
    boolean couldTake(CompatState state) {
        return capability != null ? state.mods().canTake(capability) : server.test(state);
    }

    @Override public String toString() { return id; }
}
