package io.github.term4.polyp.mechanics.explosion;

import io.github.term4.polyp.MechanicsKeys;
import io.github.term4.polyp.MechanicsProfile;
import io.github.term4.polyp.api.event.explosion.ExplosionEvent;
import io.github.term4.polyp.entity.DroppedItemEntity;
import io.github.term4.polyp.presets.hypixel.Hypixel;
import io.github.term4.polyp.presets.mmc18.Mmc18;
import io.github.term4.polyp.presets.vanilla.Vanilla;
import io.github.term4.polyp.presets.vanilla18.Vanilla18;
import io.github.term4.polyp.testsupport.FakePlayer;
import io.github.term4.polyp.testsupport.HeadlessServerTest;
import net.minestom.server.MinecraftServer;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.coordinate.Vec;
import net.minestom.server.entity.Entity;
import net.minestom.server.event.EventListener;
import net.minestom.server.instance.Instance;
import net.minestom.server.item.ItemStack;
import net.minestom.server.item.Material;
import net.minestom.server.world.Difficulty;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;

class BlastDifficultyTest extends HeadlessServerTest {

    private static ExplosionSystem explosions;

    @BeforeAll
    static void mechanics() { explosions = ExplosionSystem.install(polyp); }

    private static ExplosionEvent.Target blast(Instance inst, Entity victim) {
        AtomicReference<ExplosionEvent> seen = new AtomicReference<>();
        EventListener<ExplosionEvent> listener = EventListener.of(ExplosionEvent.class, e -> { seen.set(e); e.setCancelled(true); });
        MinecraftServer.getGlobalEventHandler().addListener(listener);
        try {
            explosions.explode(inst, new Vec(8.5, 64, 8.5), 4f, null);
        } finally {
            MinecraftServer.getGlobalEventHandler().removeListener(listener);
        }
        return seen.get().targets().stream().filter(t -> t.entity() == victim).findFirst().orElseThrow();
    }

    private static float damage(MechanicsProfile profile, Difficulty difficulty, String name) {
        Instance inst = flatInstance(profile.toBuilder().set(MechanicsKeys.DIFFICULTY, difficulty).build());
        return blast(inst, FakePlayer.connect(inst, new Pos(11.5, 64, 8.5), name).player).damage();
    }

    @Test
    void scalesPerWorld() {
        for (MechanicsProfile era : new MechanicsProfile[]{Vanilla18.profile(), Vanilla.profile()}) {
            String tag = era.get(MechanicsKeys.DIFFICULTY) + "" + System.identityHashCode(era) % 10000;
            float normal = damage(era, Difficulty.NORMAL, "N" + tag);
            assertEquals(normal * 1.5f, damage(era, Difficulty.HARD, "H" + tag), 1e-3);
            assertEquals(normal / 2 + 1, damage(era, Difficulty.EASY, "E" + tag), 1e-3);
            assertEquals(0f, damage(era, Difficulty.PEACEFUL, "P" + tag), 1e-3);
        }
    }

    @Test
    void capturedNetworks() {
        assertEquals(2f, damage(Hypixel.profile(), Difficulty.EASY, "HypE"), 1e-4);
        assertEquals(3f, damage(Hypixel.profile(), Difficulty.HARD, "HypH"), 1e-4);
        assertEquals(damage(Mmc18.profile(), Difficulty.NORMAL, "MmcN"), damage(Mmc18.profile(), Difficulty.HARD, "MmcH"), 1e-4);
    }

    private static double aim(MechanicsProfile profile, boolean sneaking, String name) {
        Instance inst = flatInstance(profile);
        FakePlayer p = FakePlayer.connect(inst, new Pos(11.5, 64, 8.5), name);
        p.player.setSneaking(sneaking);
        Vec push = blast(inst, p.player).knockback();
        return push.y() / push.x() * 3;
    }

    @Test
    void pushEyes() {
        assertEquals(1.62, aim(Vanilla18.profile(), false, "Eye18"), 1e-3);
        assertEquals(1.54, aim(Vanilla18.profile(), true, "Eye18S"), 1e-3);
        assertEquals(1.27, aim(Vanilla.profile(), true, "Eye26S"), 1e-3);
        assertEquals(1.62, aim(Hypixel.profile(), true, "EyeHypS"), 1e-3);
    }

    @Test
    void itemEye() {
        for (MechanicsProfile era : new MechanicsProfile[]{Vanilla18.profile(), Vanilla.profile(), Hypixel.profile()}) {
            Instance inst = flatInstance(era);
            DroppedItemEntity item = new DroppedItemEntity(ItemStack.of(Material.STONE), null);
            item.setInstance(inst, new Pos(11.5, 64, 8.5)).join();
            Vec push = blast(inst, item).knockback();
            assertEquals(0.2125, push.y() / push.x() * 3, 1e-3);
        }
    }
}
