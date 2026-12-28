package io.github.term4.polyp.mechanics.projectile.shootables;

import io.github.term4.polyp.mechanics.projectile.types.ProjectileType;
import net.minestom.server.entity.Entity;
import net.minestom.server.item.ItemStack;
import net.minestom.server.item.Material;
import net.minestom.server.sound.SoundEvent;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.ToDoubleFunction;
import java.util.function.ToIntFunction;

/**
 * A {@link Crossbow}'s rules; every function takes the crossbow stack, so enchantments read through it.
 *
 * @param spread  degrees from the center shot to each outer one
 * @param speed   launch speed for the loaded volley
 * @param crits   whose shots are critical
 */
public record CrossbowConfig(ToIntFunction<ItemStack> chargeTicks, ToIntFunction<ItemStack> projectiles,
                             ToDoubleFunction<ItemStack> spread, ToIntFunction<ItemStack> pierce,
                             Predicate<ItemStack> heldAmmo, Predicate<ItemStack> storedAmmo,
                             Map<Material, ProjectileType> ammo, ToDoubleFunction<List<ItemStack>> speed,
                             Predicate<Entity> crits, Function<ItemStack, Sounds> sounds) {

    public record Sounds(@Nullable SoundEvent start, @Nullable SoundEvent mid, @Nullable SoundEvent end) {}

    public Builder toBuilder() { return new Builder(this); }

    public static Builder builder() { return new Builder(null); }

    public static final class Builder {
        private ToIntFunction<ItemStack> chargeTicks = item -> 25;
        private ToIntFunction<ItemStack> projectiles = item -> 1;
        private ToDoubleFunction<ItemStack> spread = item -> 0;
        private ToIntFunction<ItemStack> pierce = item -> 0;
        private Predicate<ItemStack> heldAmmo = item -> false;
        private Predicate<ItemStack> storedAmmo = item -> false;
        private Map<Material, ProjectileType> ammo = Map.of();
        private ToDoubleFunction<List<ItemStack>> speed = load -> 3.15;
        private Predicate<Entity> crits = e -> false;
        private Function<ItemStack, Sounds> sounds = item -> new Sounds(null, null, null);

        private Builder(@Nullable CrossbowConfig c) {
            if (c == null) return;
            chargeTicks = c.chargeTicks; projectiles = c.projectiles; spread = c.spread; pierce = c.pierce;
            heldAmmo = c.heldAmmo; storedAmmo = c.storedAmmo; ammo = c.ammo; speed = c.speed; crits = c.crits;
            sounds = c.sounds;
        }

        public Builder chargeTicks(ToIntFunction<ItemStack> f) { chargeTicks = f; return this; }
        public Builder projectiles(ToIntFunction<ItemStack> f) { projectiles = f; return this; }
        public Builder spread(ToDoubleFunction<ItemStack> f) { spread = f; return this; }
        public Builder pierce(ToIntFunction<ItemStack> f) { pierce = f; return this; }
        public Builder heldAmmo(Predicate<ItemStack> p) { heldAmmo = p; return this; }
        public Builder storedAmmo(Predicate<ItemStack> p) { storedAmmo = p; return this; }
        public Builder ammo(Map<Material, ProjectileType> m) { ammo = Map.copyOf(m); return this; }
        public Builder speed(ToDoubleFunction<List<ItemStack>> f) { speed = f; return this; }
        public Builder crits(Predicate<Entity> p) { crits = p; return this; }
        public Builder sounds(Function<ItemStack, Sounds> f) { sounds = f; return this; }

        public CrossbowConfig build() {
            return new CrossbowConfig(chargeTicks, projectiles, spread, pierce, heldAmmo, storedAmmo, ammo, speed, crits, sounds);
        }
    }
}
