package io.github.term4.polyp.mechanics.damage;

import io.github.term4.polyp.MechanicsKeys;
import io.github.term4.polyp.mechanics.damage.types.DamageType;
import io.github.term4.polyp.mechanics.damage.types.breathing.DrowningDamage;
import io.github.term4.polyp.mechanics.damage.types.thorns.ThornsDamage;
import io.github.term4.polyp.presets.vanilla.Damage;
import io.github.term4.polyp.testsupport.FakePlayer;
import io.github.term4.polyp.testsupport.HeadlessServerTest;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.network.packet.server.play.SoundEffectPacket;
import net.minestom.server.sound.SoundEvent;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PlayerHurtSoundTest extends HeadlessServerTest {

    private static SoundEvent heard(String name, boolean modern, DamageType type) {
        FakePlayer victim = FakePlayer.connect(instance, new Pos(540.5, 65, 540.5), name);
        FakePlayer viewer = FakePlayer.connect(instance, new Pos(541.5, 65, 540.5), name + "V");
        try {
            if (modern) polyp.profiles().setPlayer(victim.player, MechanicsKeys.DAMAGE, Damage.config());
            victim.player.addViewer(viewer.player);
            viewer.sent.clear();
            services.damage().apply(DamageSnapshot.of(victim.player, type).withAmount(2f));
            var sounds = viewer.sent(SoundEffectPacket.class);
            assertEquals(1, sounds.size());
            return (SoundEvent) sounds.getFirst().soundEvent();
        } finally {
            viewer.player.remove();
            victim.player.remove();
        }
    }

    @Test
    void modernByType() {
        assertEquals(SoundEvent.ENTITY_PLAYER_HURT_DROWN, heard("HurtDrown", true, DrowningDamage.INSTANCE));
        assertEquals(SoundEvent.ENCHANT_THORNS_HIT, heard("HurtThorns", true, ThornsDamage.INSTANCE));
    }

    @Test
    void legacyPlain() {
        assertEquals(SoundEvent.ENTITY_PLAYER_HURT, heard("HurtLegacy", false, DrowningDamage.INSTANCE));
    }
}
