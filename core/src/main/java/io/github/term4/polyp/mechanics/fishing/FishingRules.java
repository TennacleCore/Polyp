package io.github.term4.polyp.mechanics.fishing;

import io.github.term4.polyp.util.weather.Rain;
import org.jetbrains.annotations.Nullable;

import java.util.function.ToDoubleFunction;
import java.util.random.RandomGenerator;

/**
 * A bobber's catch loop (1.8 {@code EntityFishHook}, 26 {@code FishingHook.catchingFish}): a wait, a fish swimming
 * in, then a bite window the reel must land in. Tick ranges are inclusive.
 *
 * @param lurePerLevel ticks each Lure level takes off the wait
 * @param rain         rain at the bobber speeds the clock {@code rainChance} of ticks; null never
 * @param roof         no open sky slows it {@code roofChance} of ticks
 * @param drift        the approaching fish's per-tick heading change, degrees
 * @param openWater    track 26's open-water check (the treasure gate)
 */
public record FishingRules(int waitMin, int waitMax, int lurePerLevel,
                           int approachMin, int approachMax, int biteMin, int biteMax,
                           float rainChance, @Nullable Rain rain, float roofChance, Rain.Sky roof,
                           ToDoubleFunction<RandomGenerator> drift, Bite bite, boolean openWater,
                           FishLoot loot, int xpMin, int xpMax) {

    public enum Bite {
        /** 1.8: the server dips the bobber 0.2 and keeps sinking it through the window. */
        DIP,
        /** 26: the catchable flag; both sides drop it to -0.4 * [0.6, 1) and sink it while biting. */
        FLAG
    }

    /** The heightmap's sky: nothing but air above. */
    public static final Rain.Sky OPEN_ABOVE = (world, x, y, z) -> {
        var dimension = world.instance().getCachedDimensionType();
        int top = dimension.minY() + dimension.height();
        for (int by = y; by < top; by++) {
            if (!world.getBlock(x, by, z).registry().isAir()) return false;
        }
        return true;
    };

    private static final Rain RAIN = new Rain(0.2F, Rain.Sky.MOTION_BLOCKING, Rain.Climate.biome(63));

    public static final FishingRules LEGACY = new FishingRules(100, 900, 100, 20, 80, 10, 30,
            0.25f, RAIN, 0.5f, OPEN_ABOVE, r -> r.nextGaussian() * 4.0, Bite.DIP, false, FishingLoot.LEGACY, 1, 6);

    public static final FishingRules MODERN = new FishingRules(100, 600, 100, 20, 80, 20, 40,
            0.25f, RAIN, 0.5f, OPEN_ABOVE, r -> 9.188 * (r.nextDouble() - r.nextDouble()), Bite.FLAG, true,
            FishingLoot.MODERN, 1, 6);
}
