package test.presets;

import io.github.term4.polyp.MechanicsKeys;
import io.github.term4.polyp.Polyp;
import io.github.term4.polyp.mechanics.projectile.ProjectileConfig;
import io.github.term4.polyp.mechanics.projectile.ProjectileSnapshot;
import io.github.term4.polyp.mechanics.projectile.ProjectileSystem;
import io.github.term4.polyp.mechanics.projectile.entities.ProjectileEntity;
import io.github.term4.polyp.mechanics.projectile.types.Pearl;
import io.github.term4.polyp.presets.mmc.Mmc;
import io.github.term4.polyp.presets.mmc18.Projectiles;
import io.github.term4.polyp.testsupport.FakePlayer;
import io.github.term4.polyp.testsupport.HeadlessServerTest;
import net.minestom.server.coordinate.Point;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.instance.block.Block;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** MineMen modern's pearl beside mmc18's: one landing rule, configured apart (captures 2026-12-30). */
class MmcPearlTest extends HeadlessServerTest {

    private record Landed(Pos at, Point contact) {}

    private static Landed throwPearl(FakePlayer shooter, Pos from, ProjectileConfig config) {
        shooter.player.teleport(from).join();
        var snap = ProjectileSnapshot.of(shooter.player, Pearl.INSTANCE).withConfig(config);
        ProjectileEntity pearl = new ProjectileSystem(Polyp.getInstance(), config).launch(snap);
        assertNotNull(pearl);
        awaitSpawn(pearl);
        for (int tick = 1; tick <= 200 && !pearl.isRemoved(); tick++) pearl.tick(tick * 50L);
        assertTrue(pearl.isRemoved(), "pearl never impacted");
        return new Landed(shooter.player.getPosition(), pearl.impactPosition());
    }

    private static Pos landing(FakePlayer shooter, Pos from, ProjectileConfig config) {
        return throwPearl(shooter, from, config).at();
    }

    private static ProjectileConfig modern() {
        return Mmc.profile().get(MechanicsKeys.PROJECTILES);
    }

    @Test
    void floorAtContact() {
        Pos from = new Pos(740.5, 65, 740.5, 0f, 20f);
        FakePlayer shooter = FakePlayer.connect(instance, from, "MmcPearlFloor");
        try {
            Pos old = landing(shooter, from, Projectiles.config());
            Pos now = landing(shooter, from, modern());
            assertEquals(64.0, now.y(), 1e-9);
            assertTrue(now.z() > old.z() + 0.05, "past the pre-move spot: " + now + " vs " + old);
        } finally {
            shooter.player.remove();
        }
    }

    @Test
    void wallAtPreMove() {
        for (int y = 64; y <= 70; y++)
            for (int z = 519; z <= 521; z++) instance.setBlock(520, y, z, Block.STONE);
        Pos from = new Pos(525.5, 65, 520.5, 90f, 0f);
        FakePlayer shooter = FakePlayer.connect(instance, from, "MmcPearlWall");
        try {
            assertEquals(521.4, landing(shooter, from, Projectiles.config()).x(), 1e-6);
            Pos now = landing(shooter, from, modern());
            assertTrue(now.x() > 521.4 + 0.05, "the tick-start spot, not the 0.4 standoff: " + now);
        } finally {
            shooter.player.remove();
        }
    }

    @Test
    void westFaceSidestep() {
        for (int y = 64; y <= 70; y++)
            for (int z = 559; z <= 561; z++) instance.setBlock(560, y, z, Block.STONE);
        Pos from = new Pos(555.5, 65, 560.5, -90f, 0f);
        FakePlayer shooter = FakePlayer.connect(instance, from, "MmcPearlWest");
        try {
            Landed l = throwPearl(shooter, from, modern());
            assertEquals(559.6, l.at().x(), 1e-9);
            assertEquals(0.4, Math.abs(l.at().z() - l.contact().z()), 1e-9, "0.4 to a side: " + l);
        } finally {
            shooter.player.remove();
        }
    }

    @Test
    void eastFaceThroughWall() {
        for (int y = 64; y <= 70; y++) instance.setBlock(580, y, 580, Block.STONE);
        Pos from = new Pos(585.5, 65, 580.25, 90f, 0f);
        FakePlayer shooter = FakePlayer.connect(instance, from, "MmcPearlEast");
        try {
            int behind = 0, front = 0;
            for (int i = 0; i < 24; i++) {
                Pos now = landing(shooter, from, modern());
                if (now.x() < 581) {
                    assertEquals(580.6, now.x(), 1e-9);
                    assertEquals(579.7, now.z(), 1e-9);
                    behind++;
                } else {
                    assertTrue(now.x() > 581.3, "walked back: " + now);
                    front++;
                }
            }
            assertTrue(behind > 0 && front > 0, behind + " behind, " + front + " in front");
        } finally {
            shooter.player.remove();
        }
    }
}
