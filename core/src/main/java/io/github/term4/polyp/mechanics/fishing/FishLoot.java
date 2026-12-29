package io.github.term4.polyp.mechanics.fishing;

import net.minestom.server.entity.Entity;
import net.minestom.server.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.random.RandomGenerator;

/** What a reeled-in bite yields. */
@FunctionalInterface
public interface FishLoot {

    /**
     * @param luck      Luck of the Sea on the rod at the cast
     * @param lure      Lure on the rod at the cast
     * @param openWater 26's open-water check held through the approach and bite
     */
    record Catch(@Nullable Entity angler, Entity bobber, int luck, int lure, boolean openWater) {}

    List<ItemStack> roll(Catch c, RandomGenerator random);
}
