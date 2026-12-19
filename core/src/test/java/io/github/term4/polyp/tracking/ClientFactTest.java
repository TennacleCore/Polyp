package io.github.term4.polyp.tracking;

import io.github.term4.polyp.MechanicsKeys;
import io.github.term4.polyp.MechanicsProfile;
import io.github.term4.polyp.mechanics.projectile.ProjectileSystem;
import io.github.term4.polyp.platform.clientmods.Capability;
import io.github.term4.polyp.platform.player.PolypPlayer;
import io.github.term4.polyp.presets.vanilla.Projectiles;
import io.github.term4.polyp.presets.vanilla18.Vanilla18;
import io.github.term4.polyp.testsupport.FakePlayer;
import io.github.term4.polyp.testsupport.HeadlessServerTest;
import io.github.term4.polyp.testsupport.TestMods;
import net.minestom.server.coordinate.Pos;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ClientFactTest extends HeadlessServerTest {

    @Test
    void versionOrMod() {
        FakePlayer fp = FakePlayer.connect(instance, new Pos(0.5, 65, 812.5), "FactPlayer");
        var info = polyp.clientInfo();
        try {
            assertFalse(info.has(fp.player, ClientFact.LEGACY_HOOK));
            TestMods.defer(((PolypPlayer) fp.player).compat(), Capability.LEGACY_HOOK_PHYSICS);
            assertTrue(info.has(fp.player, ClientFact.LEGACY_HOOK), "its mod does it");
            assertFalse(info.has(fp.player, ClientFact.IMPACT_PARTICLES), "and nothing else");

            ((PolypPlayer) fp.player).compat().mods().clear();
            info.setProtocol(fp.player, 47);
            assertTrue(info.has(fp.player, ClientFact.LEGACY_HOOK), "1.8 does it");
            assertTrue(polyp.client(fp.player).has(ClientFact.IMPACT_PARTICLES));
        } finally {
            fp.player.remove();
        }
    }

    @Test
    void tickRateStartsAt1_20_3() {
        FakePlayer fp = FakePlayer.connect(instance, new Pos(0.5, 65, 816.5), "FactTicks");
        var info = polyp.clientInfo();
        try {
            info.setProtocol(fp.player, ClientVersion.TICK_RATE_PROTOCOL - 1);
            assertFalse(info.has(fp.player, ClientFact.TICK_RATE));
            info.setProtocol(fp.player, ClientVersion.TICK_RATE_PROTOCOL);
            assertTrue(info.has(fp.player, ClientFact.TICK_RATE));
        } finally {
            fp.player.remove();
        }
    }

    @Test
    void theHookIsAskedForWhereItIsLegacy() {
        FakePlayer fp = FakePlayer.connect(instance, new Pos(0.5, 65, 820.5), "FactHook");
        ProjectileSystem projectiles = new ProjectileSystem(polyp, Vanilla18.projectiles());
        try {
            polyp.profiles().setPlayer(fp.player, MechanicsProfile.builder()
                    .set(MechanicsKeys.PROJECTILES, Vanilla18.projectiles()).build());
            assertTrue(projectiles.legacyHook(fp.player));
            polyp.profiles().setPlayer(fp.player, MechanicsProfile.builder()
                    .set(MechanicsKeys.PROJECTILES, Projectiles.config()).build());
            assertFalse(projectiles.legacyHook(fp.player), "26.1's own hook needs no mod");
        } finally {
            fp.player.remove();
        }
    }
}
