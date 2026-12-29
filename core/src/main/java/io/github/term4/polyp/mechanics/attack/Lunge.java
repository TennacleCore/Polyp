package io.github.term4.polyp.mechanics.attack;

import io.github.term4.polyp.Services;
import io.github.term4.polyp.fx.Fx;
import io.github.term4.polyp.fx.FxContext;
import io.github.term4.polyp.item.Enchants;
import io.github.term4.polyp.mechanics.damage.types.fall.FallDamage;
import io.github.term4.polyp.mechanics.knockback.KnockbackSystem;
import io.github.term4.polyp.tracking.motion.VelocityRule;
import io.github.term4.polyp.util.BlockContact;
import net.kyori.adventure.key.Key;
import net.minestom.server.coordinate.Vec;
import net.minestom.server.entity.EquipmentSlot;
import net.minestom.server.entity.GameMode;
import net.minestom.server.entity.LivingEntity;
import net.minestom.server.entity.Player;
import net.minestom.server.item.ItemStack;
import net.minestom.server.property.ServerProperties;
import org.jetbrains.annotations.Nullable;

import java.util.concurrent.ThreadLocalRandom;

/** {@code LivingEntity.postPiercingAttack}: Lunge's throw, after every swing or stab with the enchanted weapon. */
public final class Lunge {

    private Lunge() {}

    public static final Key EXHAUSTION = Key.key("polyp:lunge");

    public static void after(LivingEntity attacker, ItemStack weapon, @Nullable LungeConfig config, Services services) {
        if (config == null) return;
        int level = Enchants.level(weapon, config.enchantment());
        if (level <= 0 || !allowed(attacker, config)) return;
        if (config.wear() > 0 && services.durability() != null) {
            services.durability().damage(attacker, EquipmentSlot.MAIN_HAND, config.wear());
        }
        var hunger = services.hunger();
        if (attacker instanceof Player p && hunger != null) hunger.exhaust(p, EXHAUSTION, (float) config.exhaustion().applyAsDouble(level));
        Vec look = attacker.getPosition().direction();
        Vec push = new Vec(look.x(), 0, look.z()).mul(config.push().applyAsDouble(level));
        KnockbackSystem knockback = services.knockback();
        if (knockback != null) {
            Vec motion = VelocityRule.tracked(attacker, services).add(push);
            knockback.deliver(attacker, motion.mul(ServerProperties.SERVER_TICKS_PER_SECOND.get()));
        }
        FallDamage.extendImpulseGrace(attacker, config.graceTicks());
        if (!config.sounds().isEmpty() && !attacker.isSilent()) {
            var sound = config.sounds().get(ThreadLocalRandom.current().nextInt(config.sounds().size()));
            Fx.play(services, Fx.SPEAR_SOUND, FxContext.of(attacker).withDetail(sound));
        }
    }

    private static boolean allowed(LivingEntity attacker, LungeConfig config) {
        if (attacker.getVehicle() != null || BlockContact.inWater(attacker)) return false;
        if (!(attacker instanceof Player p)) return true;
        if (p.isFlyingWithElytra()) return false;
        return p.getGameMode() == GameMode.CREATIVE || p.getFood() >= config.minFood();
    }
}
