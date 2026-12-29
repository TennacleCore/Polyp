package io.github.term4.polyp.mechanics.damage;

import io.github.term4.polyp.mechanics.attribute.defense.Bypass;
import io.github.term4.polyp.mechanics.damage.types.DamageType;
import io.github.term4.polyp.mechanics.damage.types.DamageTypeConfig;
import net.minestom.server.MinecraftServer;
import net.minestom.server.coordinate.Point;
import net.minestom.server.entity.damage.DamageTypeTags;
import net.minestom.server.entity.Entity;
import net.minestom.server.item.ItemStack;
import net.minestom.server.registry.RegistryKey;
import org.jetbrains.annotations.Nullable;

/**
 * Immutable input describing a single instance of damage to apply. Mirrors the knockback
 * snapshot inputs but for damage.
 *
 * @param source  the entity responsible (attacker, projectile), if any
 * @param item    the item involved (melee weapon), if any
 * @param detail  type-specific payload attached by the producer (e.g. the fall distance), if any
 * @param amount  optional amount override; {@code null} uses {@link DamageTypeConfig#baseAmount(DamageConfigResolver.DamageContext)}
 * @param bypass  targeted attribute/effect/enchant skips the attacking item/attack contributes (e.g. a god-killer
 *                ignoring resistance); merged with the damage type's broad bypass
 * @param vanillaType in place of the type's own vanilla key: {@code ItemStack.getDamageSource} (a spear's, a mace smash)
 */
public record DamageSnapshot(Entity target, DamageType type, @Nullable Entity source,
                             @Nullable Point point, @Nullable ItemStack item, @Nullable Object detail,
                             @Nullable Float amount, @Nullable DamageConfig config, @Nullable Bypass bypass,
                             @Nullable RegistryKey<net.minestom.server.entity.damage.DamageType> vanillaType) {

    public static DamageSnapshot of(Entity target, DamageType type) {
        return new DamageSnapshot(target, type, null, null, null, null, null, null, null, null);
    }

    public DamageSnapshot withTarget(Entity e) { return new DamageSnapshot(e, type, source, point, item, detail, amount, config, bypass, vanillaType); }
    public DamageSnapshot withType(DamageType t) { return new DamageSnapshot(target, t, source, point, item, detail, amount, config, bypass, vanillaType); }
    public DamageSnapshot withSource(@Nullable Entity e) { return new DamageSnapshot(target, type, e, point, item, detail, amount, config, bypass, vanillaType); }
    public DamageSnapshot withPoint(@Nullable Point p) { return new DamageSnapshot(target, type, source, p, item, detail, amount, config, bypass, vanillaType); }
    public DamageSnapshot withItem(@Nullable ItemStack i) { return new DamageSnapshot(target, type, source, point, i, detail, amount, config, bypass, vanillaType); }
    public DamageSnapshot withDetail(@Nullable Object d) { return new DamageSnapshot(target, type, source, point, item, d, amount, config, bypass, vanillaType); }
    public DamageSnapshot withAmount(@Nullable Float a) { return new DamageSnapshot(target, type, source, point, item, detail, a, config, bypass, vanillaType); }
    public DamageSnapshot withConfig(@Nullable DamageConfig c) { return new DamageSnapshot(target, type, source, point, item, detail, amount, c, bypass, vanillaType); }
    public DamageSnapshot withBypass(@Nullable Bypass b) { return new DamageSnapshot(target, type, source, point, item, detail, amount, config, b, vanillaType); }
    public DamageSnapshot withVanillaType(@Nullable RegistryKey<net.minestom.server.entity.damage.DamageType> v) { return new DamageSnapshot(target, type, source, point, item, detail, amount, config, bypass, v); }

    public RegistryKey<net.minestom.server.entity.damage.DamageType> minecraftType() {
        return vanillaType != null ? vanillaType : type.minecraftType();
    }

    /** Vanilla {@code #no_knockback}: the hit itself pushes nothing. */
    public boolean noKnockback() { return noKnockback(minecraftType()); }

    public static boolean noKnockback(RegistryKey<net.minestom.server.entity.damage.DamageType> type) {
        var tag = MinecraftServer.getRegistries().damageType().getTag(DamageTypeTags.NO_KNOCKBACK);
        return tag != null && tag.contains(type);
    }

    public Builder toBuilder() { return new Builder(target, type, source, point, item, detail, amount, config, bypass, vanillaType); }

    public static final class Builder {
        private Entity target;
        private DamageType type;
        private @Nullable Entity source;
        private @Nullable Point point;
        private @Nullable ItemStack item;
        private @Nullable Object detail;
        private @Nullable Float amount;
        private @Nullable DamageConfig config;
        private @Nullable Bypass bypass;
        private @Nullable RegistryKey<net.minestom.server.entity.damage.DamageType> vanillaType;

        Builder(Entity target, DamageType type, @Nullable Entity source, @Nullable Point point,
                @Nullable ItemStack item, @Nullable Object detail,
                @Nullable Float amount, @Nullable DamageConfig config, @Nullable Bypass bypass,
                @Nullable RegistryKey<net.minestom.server.entity.damage.DamageType> vanillaType) {
            this.target = target;
            this.type = type;
            this.source = source;
            this.point = point;
            this.item = item;
            this.detail = detail;
            this.amount = amount;
            this.config = config;
            this.bypass = bypass;
            this.vanillaType = vanillaType;
        }

        public Builder target(Entity e) { this.target = e; return this; }
        public Builder type(DamageType t) { this.type = t; return this; }
        public Builder source(@Nullable Entity e) { this.source = e; return this; }
        public Builder point(@Nullable Point p) { this.point = p; return this; }
        public Builder item(@Nullable ItemStack i) { this.item = i; return this; }
        public Builder detail(@Nullable Object d) { this.detail = d; return this; }
        public Builder amount(@Nullable Float a) { this.amount = a; return this; }
        public Builder config(@Nullable DamageConfig c) { this.config = c; return this; }
        public Builder bypass(@Nullable Bypass b) { this.bypass = b; return this; }

        public DamageSnapshot build() {
            return new DamageSnapshot(target, type, source, point, item, detail, amount, config, bypass, vanillaType);
        }
    }
}
