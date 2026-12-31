package io.github.term4.polyp.mechanics.projectile;

import io.github.term4.polyp.MechanicsKeys;
import io.github.term4.polyp.mechanics.projectile.entities.ProjectileEntity;
import io.github.term4.polyp.presets.vanilla.Projectiles;
import io.github.term4.polyp.presets.vanilla18.Vanilla18;
import io.github.term4.polyp.testsupport.FakePlayer;
import io.github.term4.polyp.testsupport.HeadlessServerTest;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.entity.GameMode;
import net.minestom.server.entity.PlayerHand;
import net.minestom.server.event.EventDispatcher;
import net.minestom.server.event.item.PlayerCancelItemUseEvent;
import net.minestom.server.instance.Instance;
import net.minestom.server.item.ItemStack;
import net.minestom.server.item.Material;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class LauncherScopeTest extends HeadlessServerTest {

    @BeforeEach
    void install() {
        polyp.unregister(ProjectileSystem.class);
        ProjectileSystem.install(polyp, Vanilla18.projectiles());
    }

    private static long thrown(FakePlayer p, Instance inst) {
        ItemStack trident = ItemStack.of(Material.TRIDENT);
        p.player.setGameMode(GameMode.CREATIVE);
        p.player.setItemInMainHand(trident);
        EventDispatcher.call(new PlayerCancelItemUseEvent(p.player, PlayerHand.MAIN, trident, 20));
        long deadline = System.currentTimeMillis() + 300;
        long seen = 0;
        while (seen == 0 && System.currentTimeMillis() < deadline) {
            seen = inst.getEntities().stream().filter(ProjectileEntity.class::isInstance).count();
        }
        return seen;
    }

    @Test
    void scopeBringsItsLaunchers() {
        Instance inst = flatInstance(null);
        FakePlayer modern = FakePlayer.connect(inst, new Pos(8.5, 70, 8.5), "TridentModern");
        FakePlayer legacy = FakePlayer.connect(inst, new Pos(4.5, 70, 8.5), "TridentLegacy");
        polyp.profiles().setPlayer(modern.player, MechanicsKeys.PROJECTILES, Projectiles.config());
        assertEquals(0, thrown(legacy, inst), "1.8 lists no trident");
        assertEquals(1, thrown(modern, inst));
        polyp.profiles().setPlayer(modern.player, null);
        inst.getEntities().stream().filter(ProjectileEntity.class::isInstance).forEach(net.minestom.server.entity.Entity::remove);
        assertEquals(0, thrown(modern, inst), "gone with the profile");
    }

    @Test
    void setBeforeAnyoneIsThere() {
        Instance inst = flatInstance(null);
        polyp.profiles().setInstance(inst, MechanicsKeys.PROJECTILES, Projectiles.config());
        FakePlayer late = FakePlayer.connect(inst, new Pos(8.5, 70, 8.5), "TridentLate");
        assertEquals(1, thrown(late, inst));
    }
}
