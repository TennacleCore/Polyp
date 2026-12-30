package io.github.term4.polyp.presets.mmc;

import io.github.term4.polyp.entity.EndCrystalEntity;
import io.github.term4.polyp.mechanics.attack.AttackSnapshot;
import io.github.term4.polyp.mechanics.attack.AttackSystem;
import io.github.term4.polyp.mechanics.blocking.BlockingSystem;
import io.github.term4.polyp.mechanics.cooldown.CooldownSystem;
import io.github.term4.polyp.mechanics.explosion.ExplosionSystem;
import io.github.term4.polyp.testsupport.FakePlayer;
import io.github.term4.polyp.testsupport.HeadlessServerTest;
import io.github.term4.polyp.tracking.motion.MotionTracker;
import io.github.term4.polyp.vri.Vri;
import io.github.term4.polyp.vri.VriConfig;
import net.minestom.server.coordinate.BlockVec;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.coordinate.Vec;
import net.minestom.server.entity.PlayerHand;
import net.minestom.server.event.EventDispatcher;
import net.minestom.server.event.instance.InstanceTickEvent;
import net.minestom.server.event.player.PlayerBlockInteractEvent;
import net.minestom.server.event.player.PlayerHandAnimationEvent;
import net.minestom.server.instance.Instance;
import net.minestom.server.instance.block.Block;
import net.minestom.server.instance.block.BlockFace;
import net.minestom.server.item.ItemStack;
import net.minestom.server.item.Material;
import net.minestom.server.network.packet.server.play.EntityVelocityPacket;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MmcTest extends HeadlessServerTest {

    private static final AtomicInteger IDS = new AtomicInteger();

    @BeforeAll
    static void install() {
        AttackSystem.install(polyp);
        if (services.blocking() == null) BlockingSystem.install(polyp);
        if (services.cooldowns() == null) CooldownSystem.install(polyp);
        ExplosionSystem.install(polyp);
        Vri.install(polyp, VriConfig.all());
    }

    private static void tick(Instance inst) { EventDispatcher.call(new InstanceTickEvent(inst, 0, 0)); }

    // attacker at z 8.5, defender at 10.5: the pull is -z
    @Test
    void wholeBlockStoresPull() {
        Instance inst = flatInstance(Mmc.profile());
        int id = IDS.incrementAndGet();
        FakePlayer a = FakePlayer.connect(inst, new Pos(8.5, 64, 8.5, 0f, 0f), "Ma" + id);
        FakePlayer d = FakePlayer.connect(inst, new Pos(8.5, 64, 10.5, 180f, 0f), "Md" + id);
        try {
            a.player.setItemInMainHand(ItemStack.of(Material.IRON_SWORD));
            d.player.setItemInHand(PlayerHand.OFF, ItemStack.of(Material.SHIELD));
            d.player.refreshItemUse(PlayerHand.OFF, 72000);
            for (int i = 0; i < 6; i++) d.player.tick(TimeUnit.NANOSECONDS.toMillis(System.nanoTime()));
            d.sent.clear();
            polyp.module(AttackSystem.class).apply(new AttackSnapshot(a.player, d.player, null));
            assertEquals(20f, d.player.getHealth());
            assertFalse(d.sent(EntityVelocityPacket.class).stream().anyMatch(v -> v.entityId() == d.player.getEntityId()));
            assertEquals(0.0, MotionTracker.horizontalMot(d.player, 0).length(), 1e-9);
            tick(inst);
            Vec h = MotionTracker.horizontalMot(d.player, 0);
            assertEquals(0.0, h.x(), 1e-9);
            assertTrue(h.z() < -0.2 && h.z() > -0.5, "pull " + h);
        } finally {
            a.player.remove();
            d.player.remove();
        }
    }

    private static void use(FakePlayer p, Instance inst, BlockVec pos) {
        EventDispatcher.call(new PlayerBlockInteractEvent(p.player, PlayerHand.MAIN, inst, inst.getBlock(pos), pos,
                new Vec(0.5, 1, 0.5), BlockFace.TOP));
    }

    private static long crystals(Instance inst) {
        return inst.getEntities().stream().filter(e -> e instanceof EndCrystalEntity && !e.isRemoved()).count();
    }

    @Test
    void secondSwingBreaksCrystal() {
        Instance inst = flatInstance(Mmc.profile());
        FakePlayer p = FakePlayer.connect(inst, new Pos(8.5, 64, 6.5, 0f, 0f), "Mc" + IDS.incrementAndGet());
        try {
            inst.setBlock(8, 63, 8, Block.OBSIDIAN);
            p.player.setItemInMainHand(ItemStack.of(Material.END_CRYSTAL));
            use(p, inst, new BlockVec(8, 63, 8));
            assertEquals(1, crystals(inst));
            EventDispatcher.call(new PlayerHandAnimationEvent(p.player, PlayerHand.MAIN));
            assertEquals(1, crystals(inst));
            EventDispatcher.call(new PlayerHandAnimationEvent(p.player, PlayerHand.MAIN));
            assertEquals(0, crystals(inst));
        } finally {
            p.player.remove();
        }
    }

    @Test
    void swingMissesOffRay() {
        Instance inst = flatInstance(Mmc.profile());
        FakePlayer p = FakePlayer.connect(inst, new Pos(8.5, 64, 6.5, 90f, 0f), "Mm" + IDS.incrementAndGet());
        try {
            inst.setBlock(8, 63, 8, Block.OBSIDIAN);
            p.player.setItemInMainHand(ItemStack.of(Material.END_CRYSTAL));
            use(p, inst, new BlockVec(8, 63, 8));
            EventDispatcher.call(new PlayerHandAnimationEvent(p.player, PlayerHand.MAIN));
            EventDispatcher.call(new PlayerHandAnimationEvent(p.player, PlayerHand.MAIN));
            assertEquals(1, crystals(inst));
        } finally {
            p.player.remove();
        }
    }
}
