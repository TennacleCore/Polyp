package io.github.term4.polyp.mechanics.damage;

import io.github.term4.polyp.MechanicsProfile;
import io.github.term4.polyp.mechanics.damage.types.melee.MeleeDamage;
import io.github.term4.polyp.presets.vanilla.Vanilla;
import io.github.term4.polyp.presets.vanilla18.Vanilla18;
import io.github.term4.polyp.testsupport.FakePlayer;
import io.github.term4.polyp.testsupport.HeadlessServerTest;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.entity.EntityType;
import net.minestom.server.entity.LivingEntity;
import net.minestom.server.entity.PlayerHand;
import net.minestom.server.instance.Instance;
import net.minestom.server.item.ItemStack;
import net.minestom.server.item.Material;
import net.minestom.server.network.packet.server.play.EntityStatusPacket;
import net.minestom.server.potion.PotionEffect;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TotemTest extends HeadlessServerTest {

    private static final AtomicInteger IDS = new AtomicInteger();

    private static FakePlayer lethal(MechanicsProfile profile) {
        Instance inst = flatInstance(profile);
        int id = IDS.incrementAndGet();
        FakePlayer victim = FakePlayer.connect(inst, new Pos(8.5, 64, 8.5), "Tv" + id);
        LivingEntity attacker = new LivingEntity(EntityType.ZOMBIE);
        attacker.setInstance(inst, new Pos(8.5, 64, 7.5)).join();
        victim.player.setItemInHand(PlayerHand.OFF, ItemStack.of(Material.TOTEM_OF_UNDYING));
        victim.player.setHealth(2f);
        victim.sent.clear();
        services.damage().apply(MeleeDamage.INSTANCE.snapshot(attacker, victim.player, false, null, services)
                .withAmount(10f));
        attacker.remove();
        return victim;
    }

    @Test
    void totemTakesTheBlow() {
        FakePlayer v = lethal(Vanilla.profile());
        try {
            assertEquals(1f, v.player.getHealth());
            assertTrue(v.player.getItemInHand(PlayerHand.OFF).isAir());
            assertTrue(v.player.hasEffect(PotionEffect.REGENERATION));
            assertTrue(v.player.hasEffect(PotionEffect.ABSORPTION));
            assertTrue(v.player.hasEffect(PotionEffect.FIRE_RESISTANCE));
            assertTrue(v.sent(EntityStatusPacket.class).stream().anyMatch(s -> s.status() == 35));
        } finally {
            v.player.remove();
        }
    }

    @Test
    void noTotemIn18() {
        FakePlayer v = lethal(Vanilla18.profile());
        try {
            assertEquals(0f, v.player.getHealth());
        } finally {
            v.player.remove();
        }
    }
}
