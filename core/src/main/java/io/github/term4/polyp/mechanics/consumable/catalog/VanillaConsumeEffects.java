package io.github.term4.polyp.mechanics.consumable.catalog;

import io.github.term4.polyp.mechanics.attribute.catalog.VanillaPotions;
import io.github.term4.polyp.mechanics.consumable.ConsumeEffects;
import io.github.term4.polyp.mechanics.consumable.RandomTeleport;
import net.kyori.adventure.sound.Sound;
import net.minestom.server.coordinate.Point;
import net.minestom.server.entity.Player;
import net.minestom.server.item.component.ConsumeEffect;
import net.minestom.server.potion.CustomPotionEffect;
import net.minestom.server.potion.Potion;
import net.minestom.server.potion.PotionEffect;
import net.minestom.server.potion.TimedPotion;

import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/** Handlers for vanilla's five {@code consume_effects} kinds. */
public final class VanillaConsumeEffects {

    private VanillaConsumeEffects() {}

    public static final ConsumeEffects VANILLA = ConsumeEffects.builder()
            .on(ConsumeEffect.ApplyEffects.class, (ctx, e) -> {
                if (ThreadLocalRandom.current().nextFloat() >= e.probability()) return;
                for (CustomPotionEffect fx : e.effects()) {
                    VanillaPotions.addEffect(ctx.user(), new Potion(fx.id(), fx.amplifier(), fx.duration(), flags(fx)));
                }
            })
            .on(ConsumeEffect.RemoveEffects.class, (ctx, e) -> {
                Player user = ctx.user();
                for (TimedPotion active : List.copyOf(user.getActiveEffects())) {
                    PotionEffect effect = active.potion().effect();
                    if (e.effects().contains(PotionEffect.staticRegistry(), effect)) user.removeEffect(effect);
                }
            })
            .on(ConsumeEffect.ClearAllEffects.class, (ctx, e) -> ctx.user().clearEffects())
            .on(ConsumeEffect.TeleportRandomly.class, teleport(RandomTeleport.VANILLA))
            .on(ConsumeEffect.PlaySound.class, (ctx, e) -> {
                Player user = ctx.user();
                if (user.getInstance() == null) return;
                Point at = user.getPosition();
                user.getInstance().playSound(Sound.sound(e.sound(), Sound.Source.PLAYER, 1f, 1f),
                        at.blockX() + 0.5, at.blockY() + 0.5, at.blockZ() + 0.5);
            })
            .build();

    /** {@code teleport_randomly} through {@code rule}, the diameter from the item. */
    public static ConsumeEffects.Handler<ConsumeEffect.TeleportRandomly> teleport(RandomTeleport rule) {
        return (ctx, e) -> rule.teleport(ctx.user(), e.diameter(), ThreadLocalRandom.current());
    }

    private static byte flags(CustomPotionEffect fx) {
        byte flags = 0;
        if (fx.isAmbient()) flags |= Potion.AMBIENT_FLAG;
        if (fx.showParticles()) flags |= Potion.PARTICLES_FLAG;
        if (fx.showIcon()) flags |= Potion.ICON_FLAG;
        return flags;
    }
}
