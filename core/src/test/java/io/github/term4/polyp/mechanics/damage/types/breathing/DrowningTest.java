package io.github.term4.polyp.mechanics.damage.types.breathing;

import io.github.term4.polyp.MechanicsKeys;
import io.github.term4.polyp.mechanics.damage.DamageConfig;
import io.github.term4.polyp.testsupport.FakePlayer;
import io.github.term4.polyp.testsupport.HeadlessServerTest;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.entity.Player;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class DrowningTest extends HeadlessServerTest {

    @Test
    void resetFillsConfiguredAir() {
        Player p = FakePlayer.connect(instance, new Pos(60.5, 65, 60.5), "AirReset").player;
        try {
            polyp.profiles().setPlayer(p, MechanicsKeys.DAMAGE, DamageConfig.builder()
                    .typeConfig(BreathingConfig.builder().key(DrowningDamage.KEY).maxAir(600).build()).build());
            p.getEntityMeta().setAirTicks(50);
            DrowningDamage.resetAir(p);
            assertEquals(600, p.getEntityMeta().getAirTicks());
        } finally {
            p.remove();
        }
    }
}
