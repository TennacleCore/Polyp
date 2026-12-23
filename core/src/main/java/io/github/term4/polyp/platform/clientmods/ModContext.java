package io.github.term4.polyp.platform.clientmods;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * What the app says the player is in, for a mod to pick the player's looks by. Set by the app per profile; never turns
 * a rule on.
 *
 * @param profile the name of one of the app's listed {@link ModProfile}s that fits this game, or null
 */
public record ModContext(@NotNull String id, @NotNull String name, @NotNull Era era, @Nullable String profile) {

    public ModContext(@NotNull String id, @NotNull String name, @NotNull Era era) { this(id, name, era, null); }

    /** A hint for looks only. */
    public enum Era {
        MODERN("modern"), LEGACY_18("1.8"), LEGACY_17("1.7"), CUSTOM("custom");

        private final String wire;

        Era(String wire) { this.wire = wire; }

        public @NotNull String wire() { return wire; }
    }
}
