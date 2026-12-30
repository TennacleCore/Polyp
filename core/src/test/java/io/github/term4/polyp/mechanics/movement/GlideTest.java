package io.github.term4.polyp.mechanics.movement;

import io.github.term4.polyp.MechanicsKeys;
import io.github.term4.polyp.fx.Fx;
import io.github.term4.polyp.mechanics.durability.DurabilitySystem;
import io.github.term4.polyp.presets.vanilla.Durability;
import io.github.term4.polyp.presets.vanilla.Glide;
import io.github.term4.polyp.presets.vanilla.Movement;
import io.github.term4.polyp.testsupport.FakePlayer;
import io.github.term4.polyp.testsupport.HeadlessServerTest;
import io.github.term4.polyp.tracking.motion.GlideModel;
import io.github.term4.polyp.tracking.motion.MotionTracker;
import net.minestom.server.component.DataComponents;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.coordinate.Vec;
import net.minestom.server.entity.EquipmentSlot;
import net.minestom.server.entity.Player;
import net.minestom.server.event.EventDispatcher;
import net.minestom.server.event.instance.InstanceTickEvent;
import net.minestom.server.event.player.PlayerStartFlyingWithElytraEvent;
import net.minestom.server.instance.InstanceContainer;
import net.minestom.server.instance.block.Block;
import net.minestom.server.item.ItemStack;
import net.minestom.server.item.Material;
import net.minestom.server.network.packet.server.play.SoundEffectPacket;
import net.minestom.server.sound.SoundEvent;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GlideTest extends HeadlessServerTest {

    @BeforeAll
    static void installDurability() {
        DurabilitySystem.install(polyp, Durability.config());
    }

    private static void tick(InstanceContainer inst) { EventDispatcher.call(new InstanceTickEvent(inst, 0, 0)); }

    private static Player glider(InstanceContainer inst, Pos at, String name, boolean rules) {
        Player p = FakePlayer.connect(inst, at, name).player;
        polyp.profiles().setPlayer(p, MechanicsKeys.VELOCITY, Movement.velocity());
        if (rules) polyp.profiles().setPlayer(p, MechanicsKeys.GLIDE, Glide.config());
        p.setFlyingWithElytra(true);
        return p;
    }

    @Test
    void stepIsVanilla() {
        InstanceContainer inst = flatInstance(null);
        Player p = glider(inst, new Pos(8.5, 90, 8.5, 30f, 20f), "GlideStep", false);
        MotionTracker.push(p, new Vec(0.1, -0.2, 0.8));
        Vec before = MotionTracker.trackedMotion(p);
        tick(inst);
        Vec want = GlideModel.VANILLA.step(before, p.getPosition().direction(), 20f, 0.08);
        Vec got = MotionTracker.trackedMotion(p);
        assertEquals(want.x(), got.x(), 1e-9);
        assertEquals(want.y(), got.y(), 1e-9);
        assertEquals(want.z(), got.z(), 1e-9);
        p.remove();
    }

    @Test
    void wallHurts() {
        InstanceContainer inst = flatInstance(null);
        for (int y = 89; y <= 92; y++) inst.setBlock(8, y, 9, Block.STONE);
        Player p = glider(inst, new Pos(8.5, 90, 8.5), "GlideWall", true);
        FakePlayer ear = FakePlayer.connect(inst, new Pos(6.5, 90, 8.5), "GlideEar");
        polyp.profiles().setPlayer(p, MechanicsKeys.FX, Fx.modern());
        p.setEquipment(EquipmentSlot.CHESTPLATE, ItemStack.of(Material.ELYTRA));
        p.setHealth(20f);
        MotionTracker.push(p, new Vec(0, 0, 1.2));
        tick(inst);
        assertEquals(11f, p.getHealth(), 0.05f, "(1.2 - 0) * 10 - 3");
        assertEquals(1, ear.sent(SoundEffectPacket.class).stream()
                .filter(s -> s.soundEvent() == SoundEvent.ENTITY_PLAYER_BIG_FALL).count());
        p.remove();
        ear.player.remove();
    }

    @Test
    void startNeedsGlider() {
        InstanceContainer inst = flatInstance(null);
        Player p = glider(inst, new Pos(8.5, 90, 8.5), "GlideStart", true);
        EventDispatcher.call(new PlayerStartFlyingWithElytraEvent(p));
        assertFalse(p.isFlyingWithElytra());

        p.setEquipment(EquipmentSlot.CHESTPLATE, ItemStack.of(Material.ELYTRA));
        p.setFlyingWithElytra(true);
        EventDispatcher.call(new PlayerStartFlyingWithElytraEvent(p));
        assertTrue(p.isFlyingWithElytra());

        p.setEquipment(EquipmentSlot.CHESTPLATE, ItemStack.of(Material.ELYTRA).with(DataComponents.DAMAGE, 431));
        EventDispatcher.call(new PlayerStartFlyingWithElytraEvent(p));
        assertFalse(p.isFlyingWithElytra(), "one wear from breaking");
        p.remove();

        Player free = glider(inst, new Pos(8.5, 90, 8.5), "GlideFree", false);
        EventDispatcher.call(new PlayerStartFlyingWithElytraEvent(free));
        assertTrue(free.isFlyingWithElytra(), "no config, no rules");
        free.remove();
    }

    @Test
    void wearsEverySecond() {
        InstanceContainer inst = flatInstance(null);
        Player p = glider(inst, new Pos(8.5, 200, 8.5), "GlideWear", true);
        p.setEquipment(EquipmentSlot.CHESTPLATE, ItemStack.of(Material.ELYTRA));
        for (int t = 1; t < 20; t++) tick(inst);
        assertEquals(0, p.getEquipment(EquipmentSlot.CHESTPLATE).get(DataComponents.DAMAGE, 0));
        tick(inst);
        assertEquals(1, p.getEquipment(EquipmentSlot.CHESTPLATE).get(DataComponents.DAMAGE, 0));
        assertTrue(p.isFlyingWithElytra());
        p.remove();
    }
}
