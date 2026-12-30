package io.github.term4.polyp.mechanics.explosion;

import io.github.term4.polyp.MechanicsKeys;
import io.github.term4.polyp.api.event.explosion.ExplosionEvent;
import io.github.term4.polyp.entity.EndCrystalEntity;
import io.github.term4.polyp.mechanics.damage.types.melee.MeleeDamage;
import io.github.term4.polyp.presets.vanilla.Vanilla;
import io.github.term4.polyp.testsupport.FakePlayer;
import io.github.term4.polyp.testsupport.HeadlessServerTest;
import io.github.term4.polyp.vri.explosives.RespawnAnchorRules;
import io.github.term4.polyp.vri.Vri;
import io.github.term4.polyp.vri.VriConfig;
import io.github.term4.polyp.world.MechanicsWorld;
import net.minestom.server.MinecraftServer;
import net.minestom.server.coordinate.BlockVec;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.coordinate.Vec;
import net.minestom.server.entity.PlayerHand;
import net.minestom.server.event.EventDispatcher;
import net.minestom.server.event.EventNode;
import net.minestom.server.event.player.PlayerBlockInteractEvent;
import net.minestom.server.instance.Instance;
import net.minestom.server.instance.block.Block;
import net.minestom.server.instance.block.BlockFace;
import net.minestom.server.item.ItemStack;
import net.minestom.server.item.Material;
import io.github.term4.polyp.api.event.block.RespawnAnchorSpawnEvent;
import net.minestom.server.network.packet.server.play.SoundEffectPacket;
import net.minestom.server.sound.SoundEvent;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CrystalAnchorTest extends HeadlessServerTest {

    @BeforeAll
    static void mechanics() {
        ExplosionSystem.install(polyp);
        Vri.install(polyp, VriConfig.all());
    }

    private static void use(FakePlayer p, Instance inst, BlockVec pos) {
        EventDispatcher.call(new PlayerBlockInteractEvent(p.player, PlayerHand.MAIN, inst, inst.getBlock(pos), pos,
                new Vec(0.5, 1, 0.5), BlockFace.TOP));
    }

    private static List<ExplosionEvent> watch(Runnable body) {
        List<ExplosionEvent> blasts = new ArrayList<>();
        var node = EventNode.all("test:blasts");
        node.addListener(ExplosionEvent.class, blasts::add);
        MinecraftServer.getGlobalEventHandler().addChild(node);
        try {
            body.run();
        } finally {
            MinecraftServer.getGlobalEventHandler().removeChild(node);
        }
        return blasts;
    }

    private static List<EndCrystalEntity> crystals(Instance inst) {
        return inst.getEntities().stream().filter(e -> e instanceof EndCrystalEntity).map(e -> (EndCrystalEntity) e).toList();
    }

    @Test
    void placesOnObsidianOnly() {
        Instance inst = flatInstance(Vanilla.profile());
        FakePlayer p = FakePlayer.connect(inst, new Pos(4.5, 64, 4.5), "CrPlace");
        inst.setBlock(8, 63, 8, Block.OBSIDIAN);
        p.player.setItemInMainHand(ItemStack.of(Material.END_CRYSTAL, 2));
        use(p, inst, new BlockVec(9, 63, 8));
        assertEquals(0, crystals(inst).size());
        use(p, inst, new BlockVec(8, 63, 8));
        assertEquals(1, crystals(inst).size());
        assertEquals(new Pos(8.5, 64, 8.5), crystals(inst).getFirst().getPosition());
        assertEquals(1, p.player.getItemInMainHand().amount());
        // the first crystal fills the space
        use(p, inst, new BlockVec(8, 63, 8));
        assertEquals(1, crystals(inst).size());
    }

    @Test
    void hitDetonatesBlastOnlyBreaks() {
        Instance inst = flatInstance(Vanilla.profile());
        FakePlayer hitter = FakePlayer.connect(inst, new Pos(8.5, 64, 6.5), "CrHit");
        EndCrystalEntity hit = new EndCrystalEntity();
        EndCrystalEntity near = new EndCrystalEntity();
        MechanicsWorld world = MechanicsWorld.of(inst);
        world.spawn(hit, new Pos(8.5, 64, 8.5));
        world.spawn(near, new Pos(10.5, 64, 8.5));
        List<ExplosionEvent> blasts = watch(() -> services.damage().apply(
                MeleeDamage.INSTANCE.snapshot(hitter.player, hit, false, null, services)));
        assertEquals(1, blasts.size());
        assertEquals(EndCrystalEntity.VANILLA.power(), blasts.getFirst().power());
        assertTrue(hit.isRemoved());
        assertTrue(near.isRemoved());
        assertTrue(hitter.player.getHealth() < 20f);
    }

    @Test
    void anchorChargesThenBlowsUp() {
        Instance inst = flatInstance(Vanilla.profile());
        FakePlayer p = FakePlayer.connect(inst, new Pos(4.5, 64, 4.5), "AnUse");
        BlockVec at = new BlockVec(8, 64, 8);
        inst.setBlock(at, Block.RESPAWN_ANCHOR);
        p.player.setItemInMainHand(ItemStack.of(Material.GLOWSTONE, 1));
        assertTrue(watch(() -> use(p, inst, at)).isEmpty());
        assertEquals("1", inst.getBlock(at).getProperty("charges"));
        assertTrue(p.player.getItemInMainHand().isAir());
        List<ExplosionEvent> blasts = watch(() -> use(p, inst, at));
        assertEquals(1, blasts.size());
        assertEquals(5.0F, blasts.getFirst().power());
        assertTrue(blasts.getFirst().fire());
        assertFalse(inst.getBlock(at).compare(Block.RESPAWN_ANCHOR));
    }

    @Test
    void crystalRulesChain() {
        Instance inst = flatInstance(Vanilla.profile());
        FakePlayer hitter = FakePlayer.connect(inst, new Pos(8.5, 64, 6.5), "CrChain");
        var rules = new EndCrystalEntity.Rules(EndCrystalEntity.VANILLA.base(), 3.0F, null, true);
        EndCrystalEntity hit = new EndCrystalEntity(rules);
        EndCrystalEntity near = new EndCrystalEntity(rules);
        MechanicsWorld world = MechanicsWorld.of(inst);
        world.spawn(hit, new Pos(8.5, 64, 8.5));
        world.spawn(near, new Pos(9.5, 64, 8.5));
        List<ExplosionEvent> blasts = watch(() -> services.damage().apply(
                MeleeDamage.INSTANCE.snapshot(hitter.player, hit, false, null, services)));
        assertEquals(2, blasts.size());
        assertEquals(3.0F, blasts.getFirst().power());
    }

    @Test
    void anchorRules() {
        var rules = new RespawnAnchorRules(RespawnAnchorRules.VANILLA.charger(), 1, world -> true, 5.0F, Blast.BURNING);
        Instance inst = flatInstance(Vanilla.profile().toBuilder()
                .set(MechanicsKeys.VRI, VriConfig.all().toBuilder().respawnAnchorRules(rules).build()).build());
        FakePlayer p = FakePlayer.connect(inst, new Pos(4.5, 64, 4.5), "AnRules");
        BlockVec at = new BlockVec(8, 64, 8);
        inst.setBlock(at, Block.RESPAWN_ANCHOR);
        p.player.setItemInMainHand(ItemStack.of(Material.GLOWSTONE, 2));
        use(p, inst, at);
        use(p, inst, at);
        assertEquals("1", inst.getBlock(at).getProperty("charges"));
        assertEquals(1, p.player.getItemInMainHand().amount());
        p.player.setItemInMainHand(ItemStack.AIR);
        assertTrue(watch(() -> use(p, inst, at)).isEmpty());
    }

    @Test
    void anchorLeavesTheSpawnToTheApp() {
        var rules = new RespawnAnchorRules(RespawnAnchorRules.VANILLA.charger(), 4, world -> true, 5.0F, Blast.BURNING);
        Instance inst = flatInstance(Vanilla.profile().toBuilder()
                .set(MechanicsKeys.VRI, VriConfig.all().toBuilder().respawnAnchorRules(rules).build()).build());
        FakePlayer p = FakePlayer.connect(inst, new Pos(4.5, 64, 4.5), "AnSpawn");
        BlockVec at = new BlockVec(8, 64, 8);
        inst.setBlock(at, Block.RESPAWN_ANCHOR.withProperty("charges", "2"));
        List<RespawnAnchorSpawnEvent> asked = new ArrayList<>();
        var node = EventNode.all("test:anchor-spawn");
        node.addListener(RespawnAnchorSpawnEvent.class, e -> {
            asked.add(e);
            if (asked.size() == 2) e.setCancelled(true);
        });
        MinecraftServer.getGlobalEventHandler().addChild(node);
        try {
            p.sent.clear();
            use(p, inst, at);
            assertEquals(1, asked.size());
            assertEquals(2, asked.getFirst().charges());
            assertEquals(at, asked.getFirst().anchor());
            assertTrue(setSpawnSounds(p) == 1);
            p.sent.clear();
            use(p, inst, at);
            assertEquals(0, setSpawnSounds(p), "a refused spawn stays silent");
            assertEquals("2", inst.getBlock(at).getProperty("charges"));
        } finally {
            MinecraftServer.getGlobalEventHandler().removeChild(node);
        }
    }

    private static long setSpawnSounds(FakePlayer p) {
        return p.sent(SoundEffectPacket.class).stream()
                .filter(s -> s.soundEvent() == SoundEvent.BLOCK_RESPAWN_ANCHOR_SET_SPAWN).count();
    }
}
