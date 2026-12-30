package io.github.term4.polyp.mechanics.projectile;

import io.github.term4.polyp.MechanicsProfile;
import io.github.term4.polyp.mechanics.projectile.entities.ProjectileEntity;
import io.github.term4.polyp.mechanics.projectile.types.Arrow;
import io.github.term4.polyp.mechanics.projectile.types.ProjectileTypeConfig;
import io.github.term4.polyp.presets.vanilla18.Vanilla18;
import io.github.term4.polyp.testsupport.FakePlayer;
import io.github.term4.polyp.testsupport.HeadlessServerTest;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.entity.GameMode;
import net.minestom.server.entity.LivingEntity;
import net.minestom.server.instance.Instance;
import net.minestom.server.instance.block.Block;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** An arrow at a body it cannot hurt, standing against a wall whose far side is z 13. */
class PassedBodyWallTest extends HeadlessServerTest {

    private static double reached(boolean skips, boolean body, String name) {
        Instance inst = flatInstance(MechanicsProfile.builder().build());
        for (int x = 6; x <= 10; x++) for (int y = 64; y <= 68; y++) inst.setBlock(x, y, 12, Block.STONE);
        LivingEntity shooter = looseZombie();
        shooter.setInstance(inst, new Pos(8.5, 64, 8.5, 0f, 0f)).join();
        FakePlayer mate = body ? FakePlayer.connect(inst, new Pos(8.5, 64, 11.6), name) : null;
        if (mate != null) mate.player.setGameMode(GameMode.CREATIVE);
        ProjectileConfig base = Vanilla18.projectiles();
        ProjectileConfig config = ProjectileConfig.builder(base)
                .typeConfigs(ProjectileTypeConfig.builder(base.typeConfig(Arrow.KEY)).passedBodySkipsBlocks(skips).build()).build();
        ProjectileEntity arrow = new ProjectileSystem(polyp, config)
                .launch(ProjectileSnapshot.of(shooter, Arrow.INSTANCE).withConfig(config));
        awaitSpawn(arrow);
        for (int t = 1; t <= 4; t++) arrow.tick(t * 50L);
        return arrow.getPosition().z();
    }

    @Test
    void passedBodyOpensTheWall() {
        assertTrue(reached(true, true, "WallMate") > 13, "1.8 EntityArrow drops the block hit with the body");
        assertEquals(12, reached(false, true, "WallMateOff"), 0.1);
        assertEquals(12, reached(true, false, null), 0.1, "nobody there, a wall is a wall");
    }

    @Test
    void presets() {
        assertEquals(true, Vanilla18.projectiles().typeConfig(Arrow.KEY).passedBodySkipsBlocks.constantOrNull());
        assertEquals(true, io.github.term4.polyp.presets.scrims18.Projectiles.config().typeConfig(Arrow.KEY).passedBodySkipsBlocks.constantOrNull());
        assertEquals(false, io.github.term4.polyp.presets.mmc18.Projectiles.config().typeConfig(Arrow.KEY).passedBodySkipsBlocks.constantOrNull());
        assertEquals(false, io.github.term4.polyp.presets.hypixel.Projectiles.config().typeConfig(Arrow.KEY).passedBodySkipsBlocks.constantOrNull());
    }
}
