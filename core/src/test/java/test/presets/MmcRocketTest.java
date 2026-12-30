package test.presets;

import io.github.term4.polyp.MechanicsKeys;
import io.github.term4.polyp.mechanics.projectile.types.FireworkRocket;
import io.github.term4.polyp.mechanics.projectile.types.ProjectileTypeConfig;
import io.github.term4.polyp.presets.mmc.Mmc;
import io.github.term4.polyp.presets.vanilla.Vanilla;
import net.minestom.server.component.DataComponents;
import net.minestom.server.item.ItemStack;
import net.minestom.server.item.Material;
import net.minestom.server.item.component.FireworkList;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MmcRocketTest {

    private static ItemStack rocket(int flight) {
        return ItemStack.of(Material.FIREWORK_ROCKET).with(DataComponents.FIREWORKS, new FireworkList((byte) flight, List.of()));
    }

    private static ProjectileTypeConfig.Rocket burn(ProjectileTypeConfig cfg) {
        return cfg.rocket.constantOrNull();
    }

    @Test
    void fixedBurn() {
        var r = burn(Mmc.profile().get(MechanicsKeys.PROJECTILES).typeConfig(FireworkRocket.KEY));
        for (int i = 0; i < 50; i++) {
            assertEquals(25, r.fuse().applyAsInt(rocket(1)));
            assertEquals(35, r.fuse().applyAsInt(rocket(2)));
            assertEquals(45, r.fuse().applyAsInt(rocket(3)));
        }
    }

    @Test
    void vanillaBurnVaries() {
        var r = burn(Vanilla.profile().get(MechanicsKeys.PROJECTILES).typeConfig(FireworkRocket.KEY));
        Set<Integer> seen = new HashSet<>();
        for (int i = 0; i < 200; i++) {
            int fuse = r.fuse().applyAsInt(rocket(1));
            assertTrue(fuse >= 20 && fuse <= 31, "fuse " + fuse);
            seen.add(fuse);
        }
        assertTrue(seen.size() > 1);
    }
}
