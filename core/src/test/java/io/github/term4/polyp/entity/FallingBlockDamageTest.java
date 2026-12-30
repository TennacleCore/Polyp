package io.github.term4.polyp.entity;

import io.github.term4.polyp.MechanicsKeys;
import io.github.term4.polyp.MechanicsProfile;
import io.github.term4.polyp.mechanics.damage.DamageConfig;
import io.github.term4.polyp.mechanics.damage.types.falling.FallingAnvilDamage;
import io.github.term4.polyp.mechanics.damage.types.falling.FallingBlockConfig;
import io.github.term4.polyp.mechanics.durability.DurabilitySystem;
import io.github.term4.polyp.presets.vanilla.Vanilla;
import io.github.term4.polyp.presets.vanilla18.Vanilla18;
import io.github.term4.polyp.testsupport.FakePlayer;
import io.github.term4.polyp.testsupport.HeadlessServerTest;
import io.github.term4.polyp.world.MechanicsWorld;
import net.minestom.server.component.DataComponents;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.coordinate.Vec;
import net.minestom.server.entity.Entity;
import net.minestom.server.entity.EquipmentSlot;
import net.minestom.server.entity.Player;
import net.minestom.server.instance.InstanceContainer;
import net.minestom.server.instance.block.Block;
import net.minestom.server.item.ItemStack;
import net.minestom.server.item.Material;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FallingBlockDamageTest extends HeadlessServerTest {

    private static final Vec FLOOR = new Vec(8, 64, 8);
    private static int names;

    @BeforeAll
    static void install() {
        DurabilitySystem.install(polyp);
    }

    /** {@code chip}: the anvil's chance to lose a stage. */
    private static InstanceContainer world(MechanicsProfile preset, double chip) {
        DamageConfig damage = preset.get(MechanicsKeys.DAMAGE);
        FallingBlockConfig anvil = ((FallingBlockConfig) damage.typeConfig(FallingAnvilDamage.KEY)).toBuilder().chipChance(chip).build();
        return flatInstance(preset.toBuilder().set(MechanicsKeys.DAMAGE,
                DamageConfig.builder().typeConfig(anvil).build().fromBase(damage)).build());
    }

    private static Player under(InstanceContainer inst) {
        return FakePlayer.connect(inst, new Pos(8.5, 64, 8.5), "Under" + names++).player;
    }

    private static void settle(InstanceContainer inst) {
        for (Entity e : List.copyOf(inst.getEntities())) {
            if (!(e instanceof FallingBlockEntity)) continue;
            for (int i = 0; i < 80 && !e.isRemoved(); i++) e.tick(TimeUnit.NANOSECONDS.toMillis(System.nanoTime()));
            assertTrue(e.isRemoved(), "never settled");
        }
    }

    private static void drop(InstanceContainer inst, Block block, int blocks) {
        Vec from = FLOOR.add(0, blocks, 0);
        inst.setBlock(from, block);
        awaitSpawn(FallingBlockEntity.spawn(MechanicsWorld.of(inst), from, block));
        settle(inst);
    }

    @Test
    void anvilHurtsBothEras() {
        for (MechanicsProfile preset : new MechanicsProfile[]{Vanilla.profile(), Vanilla18.profile()}) {
            InstanceContainer inst = world(preset, 0);
            Player p = under(inst);
            drop(inst, Block.ANVIL.withProperty("facing", "east"), 5);
            assertEquals(12f, p.getHealth(), 1e-4, "ceil(5 - 1) * 2");
            assertEquals(Block.ANVIL.withProperty("facing", "east"), inst.getBlock(FLOOR));
        }
    }

    @Test
    void helmetTakesAQuarter() {
        InstanceContainer inst = world(Vanilla.profile(), 0);
        Player p = under(inst);
        p.setEquipment(EquipmentSlot.HELMET, ItemStack.of(Material.LEATHER_HELMET));
        drop(inst, Block.ANVIL, 5);
        float taken = 20f - p.getHealth();
        assertTrue(taken > 5f && taken <= 6f, "8 * 0.75, then a point of armor: " + taken);
        // 8 / 4 for the helmet, 6 / 4 as armor
        assertEquals(3, p.getEquipment(EquipmentSlot.HELMET).get(DataComponents.DAMAGE));
    }

    @Test
    void anvilChipsThenBreaks() {
        InstanceContainer inst = world(Vanilla.profile(), 1);
        under(inst);
        drop(inst, Block.ANVIL.withProperty("facing", "east"), 5);
        assertEquals(Block.CHIPPED_ANVIL.withProperty("facing", "east"), inst.getBlock(FLOOR));
        inst.setBlock(FLOOR, Block.AIR);
        drop(inst, Block.DAMAGED_ANVIL, 5);
        assertTrue(inst.getBlock(FLOOR).air());
        assertTrue(inst.getEntities().stream().noneMatch(DroppedItemEntity.class::isInstance));
    }

    @Test
    void sandHurtsNobody() {
        InstanceContainer inst = world(Vanilla.profile(), 0);
        Player p = under(inst);
        drop(inst, Block.SAND, 5);
        assertEquals(20f, p.getHealth(), 1e-4);
    }

    private static final Block HANGING = Block.POINTED_DRIPSTONE.withProperty("vertical_direction", "down");

    private static float stalactite(MechanicsProfile preset) {
        InstanceContainer inst = world(preset, 0);
        Player p = under(inst);
        inst.setBlock(FLOOR.add(0, 5, 0), HANGING.withProperty("thickness", "frustum"));
        inst.setBlock(FLOOR.add(0, 4, 0), HANGING.withProperty("thickness", "tip"));
        FallingBlockEntity.dropStalactite(MechanicsWorld.of(inst), FLOOR.add(0, 5, 0));
        inst.getEntities().forEach(e -> { if (e instanceof FallingBlockEntity) awaitSpawn(e); });
        settle(inst);
        assertTrue(inst.getBlock(FLOOR).air(), "shatters into items");
        assertNotEquals(0, inst.getEntities().stream().filter(DroppedItemEntity.class::isInstance).count());
        return 20f - p.getHealth();
    }

    @Test
    void stalactiteTipHurts() {
        assertEquals(18f, stalactite(Vanilla.profile()), 1e-4, "ceil(4 - 1) * 6");
        assertEquals(0f, stalactite(Vanilla18.profile()), 1e-4);
    }

    @Test
    void savesItsFall() {
        InstanceContainer inst = world(Vanilla.profile(), 0);
        Player p = under(inst);
        Vec from = FLOOR.add(0, 5, 0);
        inst.setBlock(from, Block.ANVIL);
        FallingBlockEntity first = FallingBlockEntity.spawn(MechanicsWorld.of(inst), from, Block.ANVIL);
        awaitSpawn(first);
        for (int i = 0; i < 8; i++) first.tick(TimeUnit.NANOSECONDS.toMillis(System.nanoTime()));
        FallingBlockEntity second = FallingBlockEntity.fromSave(first.getTag(MechanicsWorld.ENTITY_SAVE).get());
        second.setInstance(inst, first.getPosition()).join();
        first.remove();
        settle(inst);
        assertEquals(12f, p.getHealth(), 1e-4);
    }
}
