package io.github.term4.polyp;

import io.github.term4.polyp.mechanics.attribute.AttributeSystem;
import io.github.term4.polyp.mechanics.blocks.BlocksSystem;
import io.github.term4.polyp.mechanics.damage.DamageConfig;
import io.github.term4.polyp.mechanics.damage.DamageSystem;
import io.github.term4.polyp.mechanics.damage.types.cactus.CactusDamage;
import io.github.term4.polyp.mechanics.explosion.ExplosionConfig;
import io.github.term4.polyp.mechanics.explosion.ExplosionSystem;
import io.github.term4.polyp.mechanics.hunger.HungerSystem;
import io.github.term4.polyp.mechanics.mobs.MobsSystem;
import io.github.term4.polyp.platform.fixes.FixToggleConfig;
import io.github.term4.polyp.platform.fixes.FixesConfig;
import io.github.term4.polyp.platform.fixes.FixesSystem;
import io.github.term4.polyp.platform.fixes.client.EquipmentSlotsFix;
import io.github.term4.polyp.presets.Preset;
import io.github.term4.polyp.presets.vanilla18.Vanilla18;
import io.github.term4.polyp.testsupport.HeadlessServerTest;
import net.minestom.server.MinecraftServer;
import net.minestom.server.instance.block.Block;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** A system reads the profiles as they stand, whichever came first. */
class InstallOrderTest extends HeadlessServerTest {

    @BeforeEach
    @AfterEach
    void bare() {
        polyp.unregisterAll();
        polyp.profiles().setGlobal(null);
    }

    @Test
    void profileAfterInstall() {
        DamageSystem damage = DamageSystem.install(polyp);
        AttributeSystem attributes = AttributeSystem.install(polyp);
        ExplosionSystem explosions = ExplosionSystem.install(polyp);
        assertFalse(damage.producerRunning(CactusDamage.KEY));

        MechanicsProfile profile = Vanilla18.profile();
        polyp.profiles().setGlobal(profile);
        assertTrue(damage.producerRunning(CactusDamage.KEY));
        assertSame(profile.get(MechanicsKeys.DAMAGE), damage.config());
        assertSame(profile.get(MechanicsKeys.ATTRIBUTES), attributes.config());
        assertSame(profile.get(MechanicsKeys.EXPLOSION), explosions.config());
    }

    @Test
    void replacedProfileLeavesNothing() {
        polyp.profiles().setGlobal(Vanilla18.profile());
        DamageSystem damage = DamageSystem.install(polyp);
        ExplosionSystem explosions = ExplosionSystem.install(polyp);
        polyp.profiles().setGlobal(MechanicsProfile.builder()
                .set(MechanicsKeys.DAMAGE, DamageConfig.builder().invulTicks(3).build()).build());
        assertEquals(3, damage.defaultInvulTicks());
        ExplosionConfig none = explosions.config();
        assertNull(none);
    }

    @Test
    void scopeBeforeInstall() {
        flatInstance(Vanilla18.profile());
        assertTrue(DamageSystem.install(polyp).producerRunning(CactusDamage.KEY));
    }

    @Test
    void fixesFollowTheProfile() {
        FixesSystem.install(polyp);
        assertFalse(EquipmentSlotsFix.enabled());
        polyp.profiles().setGlobal(MechanicsKeys.FIXES, FixesConfig.builder().equipmentFix(FixToggleConfig.on()).build());
        assertTrue(EquipmentSlotsFix.enabled());
        polyp.profiles().setGlobal(MechanicsKeys.FIXES, null);
        assertFalse(EquipmentSlotsFix.enabled());
    }

    @Test
    void uninstalledStartsNothing() {
        DamageSystem damage = DamageSystem.install(polyp);
        polyp.unregister(DamageSystem.class);
        polyp.profiles().setGlobal(Vanilla18.profile());
        assertFalse(damage.producerRunning(CactusDamage.KEY));
    }

    @Test
    void uninstalledRulesNothing() {
        BlocksSystem.install(polyp);
        polyp.unregister(BlocksSystem.class);
        var inst = flatInstance(Vanilla18.profile());
        Block corner = Block.RAIL.withProperty("shape", "south_west");
        inst.setBlock(5, 64, 8, corner);
        inst.setBlock(4, 64, 8, Block.RAIL.withProperty("shape", "east_west"));
        inst.setBlock(6, 64, 8, Block.RAIL.withProperty("shape", "east_west"));
        assertEquals(corner, inst.getBlock(5, 64, 8));
    }

    @Test
    void startInstallsTheRest() {
        var blocks = MinecraftServer.getBlockManager();
        var water = blocks.getBlockPlacementRule(Block.WATER);
        HungerSystem mine = HungerSystem.install(polyp);
        polyp.start(Preset.MMC18, MobsSystem.class);
        try {
            assertSame(mine, polyp.module(HungerSystem.class), "one already in is kept");
            assertNull(polyp.module(MobsSystem.class));
            assertNotNull(polyp.services().fluids());
            assertNotNull(polyp.module(ExplosionSystem.class));
            assertNotNull(polyp.profiles().global().get(MechanicsKeys.COMPAT));
            assertNotNull(polyp.profiles().global().get(MechanicsKeys.FIXES));
            assertFalse(water == blocks.getBlockPlacementRule(Block.WATER), "the preset's fluids are hooked");
        } finally {
            polyp.unregisterAll();
        }
    }

    @Test
    void everyPresetStarts() {
        for (Preset preset : Preset.values()) {
            polyp.start(preset);
            assertNotNull(polyp.profiles().global(), preset.name());
            polyp.unregisterAll();
        }
    }
}
