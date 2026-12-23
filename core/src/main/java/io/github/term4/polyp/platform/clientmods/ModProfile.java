package io.github.term4.polyp.platform.clientmods;

import org.jetbrains.annotations.NotNull;

import java.util.Map;

/** A set of the mod's own settings the app lists for the player to use or bind; {@code settings} lie over {@code era}'s. */
public record ModProfile(@NotNull String name, @NotNull ModContext.Era era, @NotNull Map<String, String> settings) {

    public ModProfile {
        settings = Map.copyOf(settings);
    }
}
