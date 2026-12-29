package io.github.term4.polyp.mechanics.mobs;

import net.minestom.server.entity.Entity;
import net.minestom.server.entity.Player;
import net.minestom.server.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.random.RandomGenerator;

/** What a mob leaves at its death, as 1.8's {@code dropFewItems} / 26's loot table. */
@FunctionalInterface
public interface MobDrops {

    /**
     * @param player  the player who hit it within the last 100 ticks (1.8 {@code recentlyHit}), if any
     * @param looting the killing player's Looting, 0 for any other killer
     */
    record Death(MobEntity mob, @Nullable Entity killer, @Nullable Player player, int looting) {
        public boolean byPlayer() {
            return player != null;
        }
    }

    List<ItemStack> roll(Death death, RandomGenerator random);
}
