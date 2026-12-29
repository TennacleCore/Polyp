package io.github.term4.polyp.mechanics.damage.types.breathing;

import io.github.term4.polyp.MechanicsKeys;
import io.github.term4.polyp.mechanics.damage.DamageConfig;
import io.github.term4.polyp.testsupport.FakePlayer;
import io.github.term4.polyp.testsupport.HeadlessServerTest;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.entity.Player;
import io.github.term4.polyp.presets.vanilla.Vanilla;
import net.minestom.server.MinecraftServer;
import net.minestom.server.event.instance.InstanceTickEvent;
import net.minestom.server.instance.Instance;
import net.minestom.server.instance.block.Block;
import net.minestom.server.potion.Potion;
import net.minestom.server.potion.PotionEffect;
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

    @Test
    void nautilusHoldsAir() {
        Instance inst = flatInstance(Vanilla.profile());
        inst.setBlock(8, 64, 8, Block.WATER);
        inst.setBlock(8, 65, 8, Block.WATER);
        Player p = FakePlayer.connect(inst, new Pos(8.5, 64, 8.5), "Naut").player;
        try {
            p.addEffect(new Potion(PotionEffect.BREATH_OF_THE_NAUTILUS, 0, 200));
            p.setTag(net.minestom.server.tag.Tag.Transient("polyp:air"), 100);
            MinecraftServer.getGlobalEventHandler().call(new InstanceTickEvent(inst, 0, 0));
            assertEquals(100, p.getEntityMeta().getAirTicks());
            p.addEffect(new Potion(PotionEffect.CONDUIT_POWER, 0, 200));
            MinecraftServer.getGlobalEventHandler().call(new InstanceTickEvent(inst, 0, 0));
            assertEquals(104, p.getEntityMeta().getAirTicks());
        } finally {
            p.remove();
        }
    }
}
