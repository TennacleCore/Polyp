package io.github.term4.polyp.mechanics.damage;

import io.github.term4.polyp.MechanicsKeys;
import io.github.term4.polyp.MechanicsProfile;
import io.github.term4.polyp.api.event.damage.DeathProtectionEvent;
import io.github.term4.polyp.mechanics.attribute.catalog.VanillaPotions;
import io.github.term4.polyp.mechanics.damage.types.generic.GenericDamage;
import io.github.term4.polyp.mechanics.attribute.catalog.effect.Speed;
import io.github.term4.polyp.testsupport.FakePlayer;
import io.github.term4.polyp.testsupport.HeadlessServerTest;
import net.minestom.server.MinecraftServer;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.entity.LivingEntity;
import net.minestom.server.entity.Player;
import net.minestom.server.entity.PlayerHand;
import net.minestom.server.event.Event;
import net.minestom.server.event.EventNode;
import net.minestom.server.item.ItemStack;
import net.minestom.server.item.Material;
import net.minestom.server.network.packet.server.play.DamageEventPacket;
import net.minestom.server.network.packet.server.play.SoundEffectPacket;
import net.minestom.server.potion.Potion;
import net.minestom.server.potion.PotionEffect;
import net.minestom.server.tag.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DeathConfigTest extends HeadlessServerTest {

    @Test
    void fromBaseFillsUnsetKnobsFromBase() {
        DeathConfig.DeathContext ctx = new DeathConfig.DeathContext(looseZombie());
        DeathConfig base = DeathConfig.builder()
                .clearEffects(true).resetMechanicsState(true).hideCorpse(true).deathAnimationTicks(20).build();
        DeathConfig merged = DeathConfig.builder().hideCorpse(false).build().fromBase(base);
        assertEquals(Boolean.TRUE, merged.clearEffects(ctx));
        assertEquals(Boolean.TRUE, merged.resetMechanicsState(ctx));
        assertEquals(Boolean.FALSE, merged.hideCorpse(ctx));
        assertEquals(Integer.valueOf(20), merged.deathAnimationTicks(ctx));
    }

    @Test
    void emptyBuilderLeavesEveryKnobUnset() {
        DeathConfig.DeathContext ctx = new DeathConfig.DeathContext(looseZombie());
        DeathConfig empty = DeathConfig.builder().build();
        assertNull(empty.clearEffects(ctx));
        assertNull(empty.resetMechanicsState(ctx));
        assertNull(empty.hideCorpse(ctx));
        assertNull(empty.deathAnimationTicks(ctx));
    }

    @Test
    void knobsResolvePerVictim() {
        DeathConfig cfg = DeathConfig.builder()
                .deathAnimationTicks(ctx -> ctx.victim() instanceof Player ? 20 : 0)
                .build();
        assertEquals(Integer.valueOf(0), cfg.deathAnimationTicks(new DeathConfig.DeathContext(looseZombie())));
    }

    @Test
    void deathHonorsClearEffectsDisabled() {
        MechanicsProfile prev = polyp.profiles().global();
        polyp.profiles().setGlobal(MechanicsProfile.builder()
                .set(MechanicsKeys.DEATH, DeathConfig.builder().clearEffects(false).build()).build());
        try {
            LivingEntity e = zombie(new Pos(0, 64, 68));
            PotionEffect speed = PotionEffect.fromKey(Speed.KEY);
            assertNotNull(speed, "speed effect");
            e.addEffect(new Potion(speed, 0, 600));
            e.kill();
            assertFalse(e.getActiveEffects().isEmpty(), "clearEffects=false keeps effects on death");
        } finally {
            polyp.profiles().setGlobal(prev);
        }
    }

    @Test
    void totemRules() {
        MechanicsProfile prev = polyp.profiles().global();
        polyp.profiles().setGlobal(MechanicsProfile.builder().set(MechanicsKeys.DEATH, DeathConfig.builder()
                .deathProtection(true).deathProtectionHealth(4f).deathProtectionClears(VanillaPotions.HARMFUL).build()).build());
        EventNode<Event> refuse = EventNode.all("test-totem").addListener(DeathProtectionEvent.class, e -> {
            if (e.getEntity().getTag(REFUSED) != null) e.setCancelled(true);
        });
        MinecraftServer.getGlobalEventHandler().addChild(refuse);
        try {
            LivingEntity saved = zombie(new Pos(0, 64, 72));
            saved.setItemInHand(PlayerHand.MAIN, ItemStack.of(Material.TOTEM_OF_UNDYING));
            saved.addEffect(new Potion(PotionEffect.SPEED, 0, 600));
            saved.addEffect(new Potion(PotionEffect.POISON, 0, 600));
            polyp.services().damage().apply(DamageSnapshot.of(saved, GenericDamage.INSTANCE).withAmount(100f));
            assertFalse(saved.isDead());
            assertEquals(4f, saved.getHealth());
            assertTrue(saved.getItemInMainHand().isAir());
            assertTrue(saved.hasEffect(PotionEffect.SPEED));
            assertFalse(saved.hasEffect(PotionEffect.POISON));

            LivingEntity refused = zombie(new Pos(0, 64, 76));
            refused.setTag(REFUSED, true);
            refused.setItemInHand(PlayerHand.MAIN, ItemStack.of(Material.TOTEM_OF_UNDYING));
            polyp.services().damage().apply(DamageSnapshot.of(refused, GenericDamage.INSTANCE).withAmount(100f));
            assertTrue(refused.isDead());
        } finally {
            MinecraftServer.getGlobalEventHandler().removeChild(refuse);
            polyp.profiles().setGlobal(prev);
        }
    }

    @Test
    void totemPopFeedback() {
        MechanicsProfile prev = polyp.profiles().global();
        polyp.profiles().setGlobal(MechanicsProfile.builder().set(MechanicsKeys.DEATH, DeathConfig.builder().deathProtection(true).build()).build());
        FakePlayer victim = FakePlayer.connect(instance, new Pos(540.5, 65, 520.5), "TotemVictim");
        FakePlayer viewer = FakePlayer.connect(instance, new Pos(541.5, 65, 520.5), "TotemViewer");
        try {
            victim.player.addViewer(viewer.player);
            victim.player.setItemInHand(PlayerHand.MAIN, ItemStack.of(Material.TOTEM_OF_UNDYING));
            victim.player.setItemInHand(PlayerHand.OFF, ItemStack.of(Material.TOTEM_OF_UNDYING));
            victim.sent.clear();
            viewer.sent.clear();
            DamageSnapshot hit = DamageSnapshot.of(victim.player, GenericDamage.INSTANCE);
            assertEquals(DamageSystem.DamageOutcome.FRESH_DAMAGE, polyp.services().damage().apply(hit.withAmount(100f)));
            assertEquals(1f, victim.player.getHealth());
            assertTrue(victim.player.getItemInMainHand().isAir());
            assertFalse(victim.player.getItemInOffHand().isAir());
            assertEquals(1, victim.sent(DamageEventPacket.class).size());
            assertEquals(0, viewer.sent(SoundEffectPacket.class).size());
            assertEquals(DamageSystem.DamageOutcome.BLOCKED, polyp.services().damage().apply(hit.withAmount(99f)));
        } finally {
            viewer.player.remove();
            victim.player.remove();
            polyp.profiles().setGlobal(prev);
        }
    }

    private static final Tag<Boolean> REFUSED = Tag.Boolean("test:totem-refused");
}
