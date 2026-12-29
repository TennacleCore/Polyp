package io.github.term4.polyp.mechanics.cooldown;

import net.minestom.server.component.DataComponents;
import net.minestom.server.entity.Player;
import net.minestom.server.item.Material;
import net.minestom.server.item.component.UseCooldown;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;

/**
 * Per-item use cooldowns (vanilla ticks), enforced server-side by {@link CooldownSystem}. Unset materials have none.
 * Modern presets mirror vanilla's component cooldowns here (ender pearl 20); 1.8 presets simply don't set one.
 */
public final class CooldownConfig {

    /** Code over the listed table: the ticks for this use, or null for none. */
    @FunctionalInterface
    public interface Rule {
        @Nullable Integer ticks(Player player, Material material, @Nullable Integer listed);
    }

    private final Map<Material, Integer> ticks;
    private final @Nullable Rule rule;
    private final boolean components;

    private CooldownConfig(Builder b) {
        this.ticks = Map.copyOf(b.ticks);
        this.rule = b.rule;
        this.components = b.components;
    }

    /** The listed ticks, else the item's own {@code use_cooldown} when {@link Builder#components} is on, or {@code null}. */
    public @Nullable Integer ticks(Material material) {
        Integer listed = ticks.get(material);
        if (listed != null || !components) return listed;
        UseCooldown own = material.prototype().get(DataComponents.USE_COOLDOWN);
        return own != null ? Math.round(own.seconds() * 20f) : null;
    }

    /** {@link #ticks(Material)} through the {@link Rule}. */
    public @Nullable Integer ticks(Player player, Material material) {
        Integer listed = ticks(material);
        return rule != null ? rule.ticks(player, material, listed) : listed;
    }

    public static Builder builder() { return new Builder(); }
    public Builder toBuilder() { return new Builder(this); }

    public static final class Builder {
        private final Map<Material, Integer> ticks = new HashMap<>();
        private @Nullable Rule rule;
        private boolean components;

        Builder() {}
        Builder(CooldownConfig c) {
            ticks.putAll(c.ticks);
            rule = c.rule;
            components = c.components;
        }

        public Builder cooldown(Material material, int vanillaTicks) { ticks.put(material, vanillaTicks); return this; }
        public Builder rule(@Nullable Rule rule) { this.rule = rule; return this; }
        /** Unlisted items take their registry {@code use_cooldown}. */
        public Builder components(boolean on) { this.components = on; return this; }

        public CooldownConfig build() { return new CooldownConfig(this); }
    }
}
