package io.github.term4.polyp.mechanics.damage.types.freezing;

import io.github.term4.polyp.MechanicsKeys;
import io.github.term4.polyp.fx.Fx;
import io.github.term4.polyp.mechanics.damage.types.fall.FallDamage;
import io.github.term4.polyp.presets.vanilla.Vanilla;
import io.github.term4.polyp.testsupport.FakePlayer;
import io.github.term4.polyp.testsupport.HeadlessServerTest;
import net.minestom.server.MinecraftServer;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.entity.EquipmentSlot;
import net.minestom.server.entity.Player;
import net.minestom.server.entity.attribute.Attribute;
import net.minestom.server.event.instance.InstanceTickEvent;
import net.minestom.server.event.player.PlayerMoveEvent;
import net.minestom.server.instance.Instance;
import net.minestom.server.instance.block.Block;
import net.minestom.server.item.ItemStack;
import net.minestom.server.item.Material;
import net.minestom.server.network.packet.server.play.SoundEffectPacket;
import net.minestom.server.potion.Potion;
import net.minestom.server.potion.PotionEffect;
import net.minestom.server.sound.SoundEvent;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PowderSnowTest extends HeadlessServerTest {

    private static final AtomicInteger IDS = new AtomicInteger();

    private static FakePlayer inSnow(Instance inst, String name) {
        inst.setBlock(8, 64, 8, Block.POWDER_SNOW);
        inst.setBlock(8, 65, 8, Block.POWDER_SNOW);
        return FakePlayer.connect(inst, new Pos(8.5, 64, 8.5), name + IDS.incrementAndGet());
    }

    private static void tick(Instance inst) {
        MinecraftServer.getGlobalEventHandler().call(new InstanceTickEvent(inst, 0, 0));
    }

    @Test
    void snowFreezesAndSlows() {
        Instance inst = flatInstance(Vanilla.profile());
        FakePlayer p = inSnow(inst, "Ps");
        try {
            double speed = p.player.getAttributeValue(Attribute.MOVEMENT_SPEED);
            tick(inst);
            assertEquals(1, FreezeDamage.frozen(p.player));
            assertEquals(speed - 0.05 / 140, p.player.getAttributeValue(Attribute.MOVEMENT_SPEED), 1e-6);
            inst.setBlock(8, 64, 8, Block.AIR);
            inst.setBlock(8, 65, 8, Block.AIR);
            tick(inst);
            assertEquals(0, FreezeDamage.frozen(p.player));
            assertEquals(speed, p.player.getAttributeValue(Attribute.MOVEMENT_SPEED), 1e-6);
        } finally {
            p.player.remove();
        }
    }

    @Test
    void fullyFrozenHurts() {
        Instance inst = flatInstance(Vanilla.profile());
        FakePlayer p = inSnow(inst, "Pf");
        try {
            assertEquals(0, p.player.getAliveTicks() % 40);
            p.player.getEntityMeta().setTickFrozen(139);
            tick(inst);
            assertEquals(140, FreezeDamage.frozen(p.player));
            assertEquals(19f, p.player.getHealth(), 1e-6);
        } finally {
            p.player.remove();
        }
    }

    @Test
    void leatherKeepsTheColdOut() {
        Instance inst = flatInstance(Vanilla.profile());
        FakePlayer p = inSnow(inst, "Pl");
        try {
            p.player.setEquipment(EquipmentSlot.BOOTS, ItemStack.of(Material.LEATHER_BOOTS));
            p.player.getEntityMeta().setTickFrozen(10);
            tick(inst);
            assertEquals(8, FreezeDamage.frozen(p.player));
        } finally {
            p.player.remove();
        }
    }

    @Test
    void fireMeltsTheSnow() {
        Instance inst = flatInstance(Vanilla.profile());
        FakePlayer p = inSnow(inst, "Pm");
        try {
            p.player.setFireTicks(100);
            tick(inst);
            assertTrue(inst.getBlock(8, 64, 8).compare(Block.AIR));
            assertTrue(inst.getBlock(8, 65, 8).compare(Block.AIR));
            assertEquals(0, p.player.getFireTicks());
            assertEquals(0, FreezeDamage.frozen(p.player));
        } finally {
            p.player.remove();
        }
    }

    @Test
    void freezingEffectFreezesAnywhere() {
        Instance inst = flatInstance(Vanilla.profile());
        FakePlayer p = FakePlayer.connect(inst, new Pos(8.5, 64, 8.5), "Pe" + IDS.incrementAndGet());
        try {
            p.player.addEffect(new Potion(PotionEffect.FREEZING, 0, 200));
            p.player.getEntityMeta().setTickFrozen(139);
            tick(inst);
            assertEquals(18.5f, p.player.getHealth(), 1e-6);
        } finally {
            p.player.remove();
        }
    }

    @Test
    void snowLandingOnlySounds() {
        Instance inst = flatInstance(Vanilla.profile());
        inst.setBlock(8, 64, 8, Block.POWDER_SNOW);
        FakePlayer p = FakePlayer.connect(inst, new Pos(8.5, 75, 8.5), "Pd" + IDS.incrementAndGet());
        FakePlayer ear = FakePlayer.connect(inst, new Pos(10.5, 64, 8.5), "Pdear" + IDS.incrementAndGet());
        polyp.profiles().setPlayer(p.player, MechanicsKeys.FX, Fx.modern());
        try {
            move(p.player, 75, false);
            move(p.player, 66, false);
            move(p.player, 64.9, true);
            assertEquals(20f, p.player.getHealth());
            assertEquals(1, ear.sent(SoundEffectPacket.class).stream()
                    .filter(s -> s.soundEvent() == SoundEvent.ENTITY_PLAYER_BIG_FALL).count());
        } finally {
            p.player.remove();
            ear.player.remove();
        }
    }

    @Test
    void cobwebStopsTheFall() {
        Instance inst = flatInstance(Vanilla.profile());
        inst.setBlock(8, 70, 8, Block.COBWEB);
        FakePlayer p = FakePlayer.connect(inst, new Pos(8.5, 80, 8.5), "Pw" + IDS.incrementAndGet());
        try {
            move(p.player, 80, false);
            move(p.player, 70, false);
            assertEquals(0f, FallDamage.fallDistance(p.player));
            move(p.player, 64, true);
            assertEquals(20f, p.player.getHealth(), "six blocks under the web, three past safe: still 20 here");
        } finally {
            p.player.remove();
        }
    }

    @Test
    void slowFallingNeverLands() {
        Instance inst = flatInstance(Vanilla.profile());
        FakePlayer p = FakePlayer.connect(inst, new Pos(8.5, 90, 8.5), "Pz" + IDS.incrementAndGet());
        try {
            p.player.addEffect(new Potion(PotionEffect.SLOW_FALLING, 0, 200));
            move(p.player, 90, false);
            move(p.player, 70, false);
            move(p.player, 64, true);
            assertEquals(20f, p.player.getHealth());
        } finally {
            p.player.remove();
        }
    }

    private static void move(Player p, double y, boolean onGround) {
        MinecraftServer.getGlobalEventHandler().call(new PlayerMoveEvent(p, new Pos(8.5, y, 8.5), onGround));
    }
}
