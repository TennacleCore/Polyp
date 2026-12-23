package io.github.term4.polyp.platform.clientmods;

import org.jetbrains.annotations.NotNull;

/**
 * What the app says the player is in, for a mod to pick the player's looks by. Set by the app per profile; never turns
 * a rule on.
 */
public record ModContext(@NotNull String id, @NotNull String name, @NotNull Era era) {

    /** A hint for looks only. */
    public enum Era {
        MODERN("modern"), LEGACY_18("1.8"), LEGACY_17("1.7"), CUSTOM("custom");

        private final String wire;

        Era(String wire) { this.wire = wire; }

        public @NotNull String wire() { return wire; }
    }
}
