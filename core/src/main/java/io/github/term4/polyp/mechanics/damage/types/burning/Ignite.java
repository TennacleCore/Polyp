package io.github.term4.polyp.mechanics.damage.types.burning;

import net.minestom.server.tag.Tag;
import net.minestom.server.entity.Entity;
import io.github.term4.polyp.item.Enchants;
import io.github.term4.polyp.mechanics.attribute.catalog.enchant.ProtectionEnchant;
import io.github.term4.polyp.util.tick.TickScaler;
import net.kyori.adventure.key.Key;
import net.minestom.server.entity.LivingEntity;
import net.minestom.server.item.ItemStack;

/**
 * Vanilla {@code Entity.setOnFire}: Fire Protection cuts the duration 15% per level (highest armor piece),
 * and a shorter burn never overwrites a longer one - Minestom's raw {@code setFireTicks} does both wrong.
 */
public final class Ignite {

    private Ignite() {}

    // Minestom keeps fire ticks on LivingEntity only
    private static final Tag<Integer> FIRE_TICKS = Tag.Transient("polyp:fire-ticks");

    /** {@code vanillaTicks} pre-scale; {@code scaleKey} is the calling system's TickScaler key. */
    public static void ignite(Entity entity, int vanillaTicks, Key scaleKey) {
        int prot = entity instanceof LivingEntity living ? maxFireProtection(living) : 0;
        if (prot > 0) vanillaTicks -= (int) Math.floor(vanillaTicks * prot * 0.15f);
        int scaled = TickScaler.duration(entity, vanillaTicks, scaleKey);
        if (fireTicks(entity) < scaled) setFireTicks(entity, scaled);
    }

    public static int fireTicks(Entity entity) {
        if (entity instanceof LivingEntity living) return living.getFireTicks();
        Integer ticks = entity.getTag(FIRE_TICKS);
        return ticks != null ? ticks : 0;
    }

    public static void setFireTicks(Entity entity, int ticks) {
        if (entity instanceof LivingEntity living) {
            living.setFireTicks(ticks);
            return;
        }
        entity.setTag(FIRE_TICKS, Math.max(0, ticks));
        entity.getEntityMeta().setOnFire(ticks > 0);
    }

    /** A non-living entity's countdown; LivingEntity runs its own. */
    static void burnDown(Entity entity) {
        if (entity instanceof LivingEntity) return;
        int ticks = fireTicks(entity);
        if (ticks > 0) setFireTicks(entity, ticks - 1);
    }

    // 1.8 EnchantmentManager.a: the HIGHEST level across equipment, not the sum
    private static int maxFireProtection(LivingEntity victim) {
        int max = 0;
        for (ItemStack armor : new ItemStack[]{
                victim.getHelmet(), victim.getChestplate(), victim.getLeggings(), victim.getBoots()}) {
            max = Math.max(max, Enchants.level(armor, ProtectionEnchant.FIRE_PROTECTION.key()));
        }
        return max;
    }
}
