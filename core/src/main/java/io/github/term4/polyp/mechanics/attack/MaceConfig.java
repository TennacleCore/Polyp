package io.github.term4.polyp.mechanics.attack;

import io.github.term4.polyp.mechanics.explosion.Blast;
import net.minestom.server.entity.LivingEntity;
import net.minestom.server.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.function.IntFunction;
import java.util.function.Predicate;

/**
 * A smashing weapon's falling hit ({@code MaceItem}): bonus damage by the fall, a shove of everything near the victim,
 * and Wind Burst's blast at the attacker.
 *
 * @param minFall    a shorter fall hits plainly
 * @param heavyFall  past it the shove doubles and the ground sound is the heavy one
 * @param radius     the shove reaches this far from the victim, weaker with distance
 * @param power      the shove's flat strength and its fixed lift
 * @param stopsFall  the attacker's fall resets and its vertical motion zeroes
 * @param windBurst  by Wind Burst level; null = no blast
 */
public record MaceConfig(Predicate<ItemStack> weapon, float minFall, SmashDamage damage, float heavyFall,
                         double radius, double power, boolean stopsFall,
                         IntFunction<@Nullable Blast> windBurst, double windBurstRadius) {

    @FunctionalInterface
    public interface SmashDamage {
        float bonus(LivingEntity attacker, ItemStack weapon, double fall);
    }
}
