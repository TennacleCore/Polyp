package io.github.term4.polyp.mechanics.damage;

import io.github.term4.polyp.api.event.damage.DeathProtectionEvent;
import io.github.term4.polyp.config.KeySet;
import io.github.term4.polyp.mechanics.attribute.catalog.VanillaPotions;
import io.github.term4.polyp.mechanics.damage.DeathConfig.DeathContext;
import io.github.term4.polyp.mechanics.damage.types.DamageType;
import net.kyori.adventure.key.Key;
import net.minestom.server.registry.RegistryKey;
import net.kyori.adventure.sound.Sound;
import net.minestom.server.MinecraftServer;
import net.minestom.server.component.DataComponents;
import net.minestom.server.entity.LivingEntity;
import net.minestom.server.entity.Player;
import net.minestom.server.entity.PlayerHand;
import net.minestom.server.event.EventDispatcher;
import net.minestom.server.item.ItemStack;
import net.minestom.server.item.component.ConsumeEffect;
import net.minestom.server.item.component.DeathProtection;
import net.minestom.server.potion.CustomPotionEffect;
import net.minestom.server.potion.Potion;
import net.minestom.server.potion.TimedPotion;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/** 26.x {@code LivingEntity.checkTotemDeathProtection}: a held {@code death_protection} item takes the killing blow. */
final class DeathProtections {

    private DeathProtections() {}

    private static final Key BYPASSES = Key.key("minecraft:bypasses_invulnerability");

    static boolean save(LivingEntity living, DamageSnapshot snap, DeathConfig death, DeathContext ctx) {
        if (bypasses(snap.minecraftType())) return false;
        DamageType type = snap.type();
        for (PlayerHand hand : PlayerHand.values()) {
            ItemStack held = living.getItemInHand(hand);
            DeathProtection protection = held.get(DataComponents.DEATH_PROTECTION);
            if (protection == null) continue;
            Float health = death.deathProtectionHealth(ctx);
            DeathProtectionEvent event = new DeathProtectionEvent(living, hand, held, type, health != null ? health : 1f,
                    new ArrayList<>(protection.deathEffects()));
            EventDispatcher.call(event);
            if (event.isCancelled()) return false;
            if (event.consume()) living.setItemInHand(hand, held.consume(1));
            // the blow took every absorption heart on its way to zero
            if (living instanceof Player p) p.setAdditionalHearts(0f);
            living.setHealth(event.health());
            KeySet clears = death.deathProtectionClears(ctx);
            for (ConsumeEffect effect : event.effects()) apply(living, effect, clears != null ? clears : KeySet.ALL);
            living.triggerStatus((byte) 35);
            return true;
        }
        return false;
    }

    private static boolean bypasses(RegistryKey<net.minestom.server.entity.damage.DamageType> type) {
        var registry = MinecraftServer.getRegistries().damageType();
        var tag = registry.getTag(BYPASSES);
        return tag != null && tag.contains(type);
    }

    private static void apply(LivingEntity living, ConsumeEffect effect, KeySet clears) {
        switch (effect) {
            case ConsumeEffect.ClearAllEffects ignored -> {
                for (TimedPotion t : List.copyOf(living.getActiveEffects())) {
                    if (clears.admits(t.potion().effect().key())) living.removeEffect(t.potion().effect());
                }
            }
            case ConsumeEffect.ApplyEffects apply -> {
                if (ThreadLocalRandom.current().nextFloat() >= apply.probability()) return;
                for (CustomPotionEffect e : apply.effects()) VanillaPotions.addEffect(living, potion(e));
            }
            case ConsumeEffect.RemoveEffects remove -> {
                List<TimedPotion> active = List.copyOf(living.getActiveEffects());
                var registry = MinecraftServer.getRegistries().potionEffect();
                for (TimedPotion t : active) {
                    if (remove.effects().contains(registry, t.potion().effect())) living.removeEffect(t.potion().effect());
                }
            }
            case ConsumeEffect.PlaySound play -> living.getViewersAsAudience().playSound(
                    Sound.sound(play.sound(), Sound.Source.PLAYER, 1f, 1f), living);
            default -> { }
        }
    }

    private static Potion potion(CustomPotionEffect e) {
        int flags = (e.isAmbient() ? Potion.AMBIENT_FLAG : 0) | (e.showParticles() ? Potion.PARTICLES_FLAG : 0)
                | (e.showIcon() ? Potion.ICON_FLAG : 0);
        return new Potion(e.id(), e.amplifier(), e.duration(), flags);
    }
}
