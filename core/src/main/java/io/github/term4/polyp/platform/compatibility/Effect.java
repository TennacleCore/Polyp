package io.github.term4.polyp.platform.compatibility;

import io.github.term4.polyp.platform.clientmods.Capability;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BiFunction;
import java.util.function.Predicate;

/**
 * A behavior a profile wants on a client, and its {@link Lever levers} in order: each client gets the first it can
 * take. Declared beside their knobs in {@link CompatConfig}. Server checks that run whatever the client does are not
 * levers.
 */
public final class Effect {

    private static final List<Effect> ALL = new CopyOnWriteArrayList<>();

    private final String id;
    private final Predicate<CompatState> wanted;
    private final List<Lever> levers;

    private Effect(String id, Predicate<CompatState> wanted, List<Lever> levers) {
        this.id = id;
        this.wanted = wanted;
        this.levers = levers;
    }

    public static @NotNull Effect of(@NotNull String id, @NotNull Predicate<CompatState> wanted, @NotNull Lever... levers) {
        Effect e = new Effect(id, wanted, List.of(levers));
        ALL.add(e);
        return e;
    }

    /** Wanted while a Boolean knob is on. */
    public static @NotNull Effect knob(@NotNull String id,
                                       @NotNull BiFunction<CompatConfig, CompatConfig.CompatContext, Boolean> knob,
                                       @NotNull Lever... levers) {
        return of(id, s -> Boolean.TRUE.equals(s.resolve(knob)), levers);
    }

    static @NotNull List<Effect> all() { return ALL; }

    public @NotNull String id() { return id; }

    public @NotNull List<Lever> levers() { return levers; }

    /** Null when unwanted or no lever fits this client. */
    @Nullable Lever lever(CompatState state) {
        if (!wanted.test(state)) return null;
        for (Lever l : levers) if (l.takes(state)) return l;
        return null;
    }

    /** The capability to ask the client's mods for: the chain reaches a mod lever before anything else fits. */
    @Nullable Capability demand(CompatState state) {
        if (!wanted.test(state)) return null;
        for (Lever l : levers) if (l.couldTake(state)) return l.capability();
        return null;
    }

    /** The mod capability this client needs for it: no lever before that one fits. */
    @Nullable Capability needs(CompatState state) {
        if (!wanted.test(state)) return null;
        for (Lever l : levers) {
            if (l.capability() != null) return l.capability();
            if (l.takes(state)) return null;
        }
        return null;
    }

    @Override public String toString() { return id; }
}
