package io.github.term4.polyp.platform.clientmods;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * What the app says the player is in, for a mod to pick the player's looks by. Set by the app per profile; never turns
 * a rule on.
 *
 * @param profile the name of one of the app's listed {@link ModProfile}s that fits this game, or null
 * @param family  the game this is a mode of ({@code Bed Wars} over Solo and Doubles), or null; sent only in the games list
 * @param color   0xRRGGBB for a {@link Era#CUSTOM} game's tag, or {@link #NO_COLOR} for the mod's own; sent only in the games list
 */
public record ModContext(@NotNull String id, @NotNull String name, @NotNull Era era, @Nullable String profile, @Nullable Family family, int color) {

    public static final int NO_COLOR = -1;

    public ModContext(@NotNull String id, @NotNull String name, @NotNull Era era) { this(id, name, era, null, null); }

    public ModContext(@NotNull String id, @NotNull String name, @NotNull Era era, @Nullable String profile) { this(id, name, era, profile, null); }

    public ModContext(@NotNull String id, @NotNull String name, @NotNull Era era, @Nullable String profile, @Nullable Family family) {
        this(id, name, era, profile, family, NO_COLOR);
    }

    public record Family(@NotNull String id, @NotNull String name) {}

    /** A hint for looks only. */
    public enum Era {
        MODERN("modern"), LEGACY_18("1.8"), LEGACY_17("1.7"), CUSTOM("custom");

        private final String wire;

        Era(String wire) { this.wire = wire; }

        public @NotNull String wire() { return wire; }
    }
}
