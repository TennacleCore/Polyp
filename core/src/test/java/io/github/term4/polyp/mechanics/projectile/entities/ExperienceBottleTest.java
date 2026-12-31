package io.github.term4.polyp.mechanics.projectile.entities;

import io.github.term4.polyp.MechanicsKeys;
import io.github.term4.polyp.MechanicsProfile;
import io.github.term4.polyp.Polyp;
import io.github.term4.polyp.entity.ExperienceOrbEntity;
import io.github.term4.polyp.mechanics.damage.DamageSnapshot;
import io.github.term4.polyp.mechanics.damage.types.explosion.ExplosionDamage;
import io.github.term4.polyp.mechanics.projectile.ProjectileSnapshot;
import io.github.term4.polyp.mechanics.projectile.ProjectileSystem;
import io.github.term4.polyp.mechanics.projectile.types.ExperienceBottle;
import io.github.term4.polyp.presets.mmc.Mmc;
import io.github.term4.polyp.presets.vanilla.Projectiles;
import io.github.term4.polyp.presets.vanilla.Vanilla;
import io.github.term4.polyp.presets.vanilla18.Vanilla18;
import io.github.term4.polyp.testsupport.FakePlayer;
import io.github.term4.polyp.testsupport.HeadlessServerTest;
import io.github.term4.polyp.world.MechanicsWorld;
import net.minestom.server.MinecraftServer;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.coordinate.Vec;
import net.minestom.server.entity.EntityType;
import net.minestom.server.entity.GameMode;
import net.minestom.server.entity.PlayerHand;
import net.minestom.server.event.EventDispatcher;
import net.minestom.server.event.player.PlayerUseItemEvent;
import net.minestom.server.instance.Instance;
import net.minestom.server.item.ItemStack;
import net.minestom.server.item.Material;
import net.minestom.server.network.packet.server.play.WorldEventPacket;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ExperienceBottleTest extends HeadlessServerTest {

    private static List<ExperienceOrbEntity> orbs(Instance inst) {
        return inst.getEntities().stream().filter(ExperienceOrbEntity.class::isInstance).map(ExperienceOrbEntity.class::cast).toList();
    }

    @Test
    void throwsInEveryPreset() {
        var system = new ProjectileSystem(Polyp.getInstance(), Vanilla18.projectiles()).registerVanillaDefaults();
        MinecraftServer.getGlobalEventHandler().addChild(system.node());
        int n = 0;
        try {
            for (MechanicsProfile profile : List.of(Vanilla18.profile(), Vanilla.profile(), Mmc.profile())) {
                system.enable(ExperienceBottle.KEY);
                Instance inst = flatInstance(profile);
                FakePlayer p = FakePlayer.connect(inst, new Pos(8.5, 64, 8.5), "XpThrow" + n++);
                ItemStack bottles = ItemStack.of(Material.EXPERIENCE_BOTTLE, 3);
                p.player.setItemInMainHand(bottles);
                EventDispatcher.call(new PlayerUseItemEvent(p.player, PlayerHand.MAIN, bottles, 0));
                assertEquals(2, p.player.getItemInMainHand().amount());
                assertEquals(1, inst.getEntities().stream().filter(e -> e.getEntityType() == EntityType.EXPERIENCE_BOTTLE).count());
                p.player.remove();
            }
        } finally {
            system.disable(ExperienceBottle.KEY);
            MinecraftServer.getGlobalEventHandler().removeChild(system.node());
        }
    }

    @Test
    void breaksIntoOrbs() {
        Instance inst = flatInstance(Vanilla.profile());
        FakePlayer p = FakePlayer.connect(inst, new Pos(2.5, 64, 2.5), "XpBreak");
        p.player.setGameMode(GameMode.SPECTATOR);
        ProjectileSnapshot snap = new ProjectileSnapshot(p.player, ExperienceBottle.INSTANCE, null, 1.0, null, null, null, null);
        var bottle = new ExperienceBottleEntity(p.player, EntityType.EXPERIENCE_BOTTLE, snap,
                Projectiles.experienceBottle());
        bottle.setInstance(inst, new Pos(8.5, 65, 8.5)).join();
        bottle.setVelocityBt(new Vec(0, -0.7, 0));
        for (int i = 0; i < 10 && !bottle.isRemoved(); i++) bottle.tick(i);
        assertTrue(bottle.isRemoved());
        assertTrue(p.sent(WorldEventPacket.class).stream().anyMatch(e -> e.effectId() == 2002));
        int xp = orbs(inst).stream().mapToInt(ExperienceOrbEntity::getExperienceCount).sum();
        assertTrue(xp >= 2 && xp <= 11, "xp " + xp); // equal orbs may have joined
        assertTrue(orbs(inst).stream().allMatch(o -> o.getVelocity().y() >= 0), "off the floor");
        p.player.remove();
    }

    @Test
    void orbFliesToPlayer() {
        int n = 0;
        for (MechanicsProfile profile : List.of(Vanilla18.profile(), Vanilla.profile())) {
            Instance inst = flatInstance(profile);
            FakePlayer p = FakePlayer.connect(inst, new Pos(8.5, 64, 8.5), "XpFly" + n++);
            var orb = ExperienceOrbEntity.spawn(MechanicsWorld.of(inst), new Pos(12.5, 64, 8.5), Vec.ZERO, 7);
            for (int i = 0; i < 80 && orb.getPosition().distance(p.player.getPosition()) > 1.2; i++) orb.tick(i);
            assertTrue(orb.getPosition().distance(p.player.getPosition()) <= 1.2, "at " + orb.getPosition());
            p.player.remove();
        }
    }

    @Test
    void orbRests() {
        Instance inst = flatInstance(Vanilla.profile());
        var orb = ExperienceOrbEntity.spawn(MechanicsWorld.of(inst), new Pos(8.5, 66, 8.5), Vec.ZERO, 1);
        for (int i = 0; i < 200; i++) orb.tick(i);
        assertEquals(64, orb.getPosition().y(), 1e-3);
        assertTrue(orb.isOnGround());
    }

    @Test
    void blastBreaksOrb() {
        Instance inst = flatInstance(Vanilla.profile());
        var orb = ExperienceOrbEntity.spawn(MechanicsWorld.of(inst), new Pos(8.5, 64, 8.5), Vec.ZERO, 1);
        orb.hurt(DamageSnapshot.of(orb, ExplosionDamage.INSTANCE).withAmount(4f), services);
        assertFalse(orb.isRemoved());
        orb.hurt(DamageSnapshot.of(orb, ExplosionDamage.INSTANCE).withAmount(4f), services);
        assertTrue(orb.isRemoved());
    }

    @Test
    void savesAndRevives() {
        Instance inst = flatInstance(Vanilla18.profile());
        var orb = ExperienceOrbEntity.spawn(MechanicsWorld.of(inst), new Pos(8.5, 64, 8.5), Vec.ZERO, 17);
        var saved = orb.getTag(MechanicsWorld.ENTITY_SAVE).get();
        assertEquals("polyp:experience_orb", saved.getString("id"));
        assertEquals(17, ExperienceOrbEntity.fromSave(saved).getExperienceCount());
        assertEquals(17, ((ExperienceOrbEntity) orb.getTag(MechanicsWorld.ENTITY_COPY).get()).getExperienceCount());
    }
}
