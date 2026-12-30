package io.github.term4.polyp.mechanics.damage.types;

import io.github.term4.polyp.MechanicsProfile;
import io.github.term4.polyp.mechanics.attribute.catalog.enchant.FrostWalker;
import io.github.term4.polyp.mechanics.damage.DamageSnapshot;
import io.github.term4.polyp.mechanics.damage.types.breathing.DrowningDamage;
import io.github.term4.polyp.mechanics.damage.types.breathing.SuffocationDamage;
import io.github.term4.polyp.platform.compatibility.SpectatorMode;
import io.github.term4.polyp.presets.vanilla.Vanilla;
import io.github.term4.polyp.presets.vanilla18.Vanilla18;
import io.github.term4.polyp.testsupport.FakePlayer;
import io.github.term4.polyp.testsupport.HeadlessServerTest;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.entity.EntityType;
import net.minestom.server.entity.EquipmentSlot;
import net.minestom.server.entity.GameMode;
import net.minestom.server.entity.LivingEntity;
import net.minestom.server.entity.Player;
import net.minestom.server.event.EventDispatcher;
import net.minestom.server.event.instance.InstanceTickEvent;
import net.minestom.server.event.player.PlayerMoveEvent;
import net.minestom.server.instance.InstanceContainer;
import net.minestom.server.instance.WorldBorder;
import net.minestom.server.instance.block.Block;
import net.minestom.server.item.ItemStack;
import net.minestom.server.item.Material;
import net.minestom.server.potion.Potion;
import net.minestom.server.potion.PotionEffect;
import org.junit.jupiter.api.Test;

import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** The world's own hazards, one scene per era. */
class HazardDamageTest extends HeadlessServerTest {

    private static final Pos SPOT = new Pos(8.5, 64, 8.5);
    private static int names;

    private static Player player(InstanceContainer inst, Pos at) {
        return FakePlayer.connect(inst, at, "Hazard" + names++).player;
    }

    private static InstanceContainer world(boolean modern) {
        MechanicsProfile profile = modern ? Vanilla.profile() : Vanilla18.profile();
        return flatInstance(profile);
    }

    private static float tick(InstanceContainer inst, Player p) {
        EventDispatcher.call(new InstanceTickEvent(inst, 0, 0));
        return 20f - p.getHealth();
    }

    private static float hurt(boolean modern, Pos at, Consumer<InstanceContainer> scene, Consumer<Player> setup) {
        InstanceContainer inst = world(modern);
        scene.accept(inst);
        Player p = player(inst, at);
        setup.accept(p);
        return tick(inst, p);
    }

    private static void armor(Player p) {
        p.setEquipment(EquipmentSlot.CHESTPLATE, ItemStack.of(Material.DIAMOND_CHESTPLATE));
    }

    private static Pos under(double depth) {
        return SPOT.withY(-64 - depth);
    }

    @Test
    void voidBothEras() {
        for (boolean modern : new boolean[]{true, false}) {
            assertEquals(0f, hurt(modern, under(63), i -> {}, p -> {}), 1e-4);
            assertEquals(4f, hurt(modern, under(65), i -> {}, HazardDamageTest::armor), 1e-4);
            assertEquals(4f, hurt(modern, under(65), i -> {}, p -> p.setGameMode(GameMode.CREATIVE)), 1e-4);
        }
    }

    @Test
    void voidSkipsSpectatorBodies() {
        for (var mode : SpectatorMode.Mode.values()) {
            assertEquals(0f, hurt(true, under(65), i -> {}, p -> SpectatorMode.enter(p, mode)), 1e-4);
        }
    }

    @Test
    void borderBothEras() {
        for (boolean modern : new boolean[]{true, false}) {
            assertEquals(0f, hurt(modern, SPOT, i -> i.setWorldBorder(new WorldBorder(8, 0, 0, 0, 0)), p -> {}), 1e-4);
            // 23.5 out of a radius of 1: 22.5 past, 17.5 past the safe zone
            assertEquals(3f, hurt(modern, SPOT, i -> i.setWorldBorder(new WorldBorder(2, -15, 8, 0, 0)), HazardDamageTest::armor), 1e-4);
        }
    }

    private static Consumer<InstanceContainer> at(Block block) {
        return i -> i.setBlock(SPOT, block);
    }

    @Test
    void campfires() {
        assertEquals(1f, hurt(true, SPOT, at(Block.CAMPFIRE.withProperty("lit", "true")), p -> {}), 1e-4);
        assertEquals(2f, hurt(true, SPOT, at(Block.SOUL_CAMPFIRE.withProperty("lit", "true")), p -> {}), 1e-4);
        assertEquals(0f, hurt(true, SPOT, at(Block.CAMPFIRE.withProperty("lit", "false")), p -> {}), 1e-4);
        assertEquals(0f, hurt(false, SPOT, at(Block.CAMPFIRE.withProperty("lit", "true")), p -> {}), 1e-4);
    }

    @Test
    void campfireImmunity() {
        var fire = at(Block.CAMPFIRE.withProperty("lit", "true"));
        assertEquals(0f, hurt(true, SPOT, fire, p -> p.addEffect(new Potion(PotionEffect.FIRE_RESISTANCE, 0, 200))), 1e-4);
        assertEquals(0f, hurt(true, SPOT, fire, p -> p.setEquipment(EquipmentSlot.BOOTS,
                enchanted(Material.LEATHER_BOOTS, FrostWalker.KEY, 1))), 1e-4);
    }

    @Test
    void cactusModern() {
        assertEquals(1f, hurt(true, SPOT, at(Block.CACTUS), p -> {}), 1e-4);
    }

    private static float berry(boolean modern, String age, double step) {
        return hurt(modern, SPOT, at(Block.SWEET_BERRY_BUSH.withProperty("age", age)), p -> {
            EventDispatcher.call(new PlayerMoveEvent(p, SPOT, true));
            EventDispatcher.call(new PlayerMoveEvent(p, SPOT.add(step, 0, 0), true));
        });
    }

    @Test
    void berryNeedsMovement() {
        assertEquals(1f, berry(true, "2", 0.05), 1e-4);
        assertEquals(0f, berry(true, "2", 0.001), 1e-4);
        assertEquals(0f, berry(true, "0", 0.05), 1e-4);
        assertEquals(0f, berry(false, "2", 0.05), 1e-4);
    }

    private static float crammed(boolean modern, int others) {
        InstanceContainer inst = world(modern);
        Player p = player(inst, SPOT);
        for (int i = 0; i < others; i++) {
            LivingEntity body = new LivingEntity(EntityType.ZOMBIE);
            body.setHealth(20f); // they cram too, and one of them dying ends it
            body.setInstance(inst, SPOT).join();
        }
        for (int i = 0; i < 200 && p.getHealth() == 20f; i++) tick(inst, p);
        return 20f - p.getHealth();
    }

    @Test
    void crammingAtTwentyFour() {
        assertEquals(6f, crammed(true, 24), 1e-4);
        assertEquals(0f, crammed(true, 23), 1e-4);
        assertEquals(0f, crammed(false, 24), 1e-4);
    }

    private static float drop(boolean modern, Block on, double blocks, double top) {
        InstanceContainer inst = world(modern);
        inst.setBlock(SPOT, on);
        Player p = player(inst, SPOT.add(0, top + blocks, 0));
        p.setAllowFlying(false);
        EventDispatcher.call(new PlayerMoveEvent(p, SPOT.add(0, top + blocks, 0), false));
        EventDispatcher.call(new PlayerMoveEvent(p, SPOT.add(0, top + 0.5, 0), false));
        EventDispatcher.call(new PlayerMoveEvent(p, SPOT.add(0, top, 0), true));
        return 20f - p.getHealth();
    }

    private static final Block TIP = Block.POINTED_DRIPSTONE.withProperty("vertical_direction", "up").withProperty("thickness", "tip");

    @Test
    void landingsModern() {
        assertEquals(5f, drop(true, Block.STONE, 8, 1), 1e-4);
        assertEquals(1f, drop(true, Block.HAY_BLOCK, 8, 1), 1e-4);
        assertEquals(1f, drop(true, Block.HONEY_BLOCK, 8, 0.9375), 1e-4);
        assertEquals(1f, drop(true, Block.RED_BED, 8, 0.5625), 1e-4);
        assertEquals(7f, drop(true, TIP, 4, 0.6875), 1e-4); // (4 + 2.5 - 3) * 2
    }

    @Test
    void landingsLegacy() {
        // the last half block goes uncounted: ceil(7.5 - 3)
        for (Block on : new Block[]{Block.STONE, Block.HAY_BLOCK}) assertEquals(5f, drop(false, on, 8, 1), 1e-4);
        assertEquals(5f, drop(false, Block.RED_BED, 8, 0.5625), 1e-4);
    }

    @Test
    void touchdownCountsModern() {
        assertEquals(1f, drop(true, Block.STONE, 4, 1), 1e-4);
        assertEquals(1f, drop(false, Block.STONE, 4, 1), 1e-4);
        assertEquals(0f, drop(true, Block.STONE, 3.9, 1), 1e-4);
    }

    @Test
    void breathIgnoresArmor() {
        for (DamageType type : new DamageType[]{DrowningDamage.INSTANCE, SuffocationDamage.INSTANCE}) {
            InstanceContainer inst = world(true);
            Player p = player(inst, SPOT);
            armor(p);
            services.damage().apply(DamageSnapshot.of(p, type).withAmount(4f));
            assertEquals(16f, p.getHealth(), 1e-4, type.name());
        }
    }
}
