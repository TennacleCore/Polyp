package io.github.term4.polyp.mechanics.fishing;

import io.github.term4.polyp.testsupport.HeadlessServerTest;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.entity.Entity;
import net.minestom.server.entity.LivingEntity;
import net.minestom.server.item.ItemStack;
import net.minestom.server.item.Material;
import org.junit.jupiter.api.Test;

import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FishingTest extends HeadlessServerTest {

    private static final Set<Material> FISH = Set.of(Material.COD, Material.SALMON, Material.TROPICAL_FISH, Material.PUFFERFISH);

    private static FishingRules fixed(FishingRules.Bite bite) {
        return new FishingRules(150, 150, 100, 20, 20, 10, 10, 0f, null, 0f, FishingRules.OPEN_ABOVE,
                r -> 0, bite, false, FishingLoot.MODERN, 1, 6);
    }

    private static final class Probe implements CatchLoop.Hook {
        final Entity entity;
        double dy;
        Boolean flag;
        Probe(Entity entity) { this.entity = entity; }
        @Override public Entity entity() { return entity; }
        @Override public void addVelocityY(double d) { dy += d; }
        @Override public void setVelocityY(double y) { dy = y; }
        @Override public void catchable(boolean biting) { flag = biting; }
    }

    // ticks until the bite: 1 roll + wait + approach
    private static int ticksToBite(CatchLoop loop, Probe probe) {
        for (int t = 1; t <= 1000; t++) {
            loop.tick(probe, true);
            if (loop.biting()) return t;
        }
        return -1;
    }

    @Test
    void lureShortensWait() {
        LivingEntity bobber = zombie(new Pos(40.5, 64, 40.5));
        try {
            assertEquals(1 + 150 + 20, ticksToBite(new CatchLoop(fixed(FishingRules.Bite.DIP), 0, 0), new Probe(bobber)));
            assertEquals(1 + 50 + 20, ticksToBite(new CatchLoop(fixed(FishingRules.Bite.DIP), 0, 1), new Probe(bobber)));
        } finally {
            bobber.remove();
        }
    }

    @Test
    void biteWindow() {
        LivingEntity bobber = zombie(new Pos(42.5, 64, 40.5));
        try {
            Probe dip = new Probe(bobber);
            CatchLoop legacy = new CatchLoop(fixed(FishingRules.Bite.DIP), 0, 0);
            ticksToBite(legacy, dip);
            assertTrue(dip.dy <= -0.2, "dipped: " + dip.dy);
            for (int i = 0; i < 9; i++) legacy.tick(dip, true);
            assertTrue(legacy.biting());
            legacy.tick(dip, true);
            assertFalse(legacy.biting(), "10 ticks to reel");

            Probe flag = new Probe(bobber);
            CatchLoop modern = new CatchLoop(fixed(FishingRules.Bite.FLAG), 0, 0);
            ticksToBite(modern, flag);
            assertEquals(Boolean.TRUE, flag.flag);
            for (int i = 0; i < 10; i++) modern.tick(flag, true);
            assertEquals(Boolean.FALSE, flag.flag);
        } finally {
            bobber.remove();
        }
    }

    @Test
    void lootOdds() {
        LivingEntity bobber = zombie(new Pos(44.5, 64, 40.5));
        try {
            var random = ThreadLocalRandom.current();
            for (int i = 0; i < 300; i++) {
                ItemStack legacy = FishingLoot.LEGACY.roll(new FishLoot.Catch(null, bobber, 0, 10, false), random).getFirst();
                assertTrue(FISH.contains(legacy.material()), "lure 10 zeroes junk and treasure: " + legacy);
                ItemStack modern = FishingLoot.MODERN.roll(new FishLoot.Catch(null, bobber, 5, 0, false), random).getFirst();
                assertTrue(FISH.contains(modern.material()), "luck 5 zeroes junk, closed water no treasure: " + modern);
            }
        } finally {
            bobber.remove();
        }
    }
}
