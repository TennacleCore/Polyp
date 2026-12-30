package io.github.term4.polyp.presets.vanilla;

import io.github.term4.polyp.MechanicsKeys;
import io.github.term4.polyp.MechanicsProfile;
import io.github.term4.polyp.fx.Fx;
import io.github.term4.polyp.entity.DroppedItemEntity;
import io.github.term4.polyp.entity.TntMinecart;
import io.github.term4.polyp.vri.VriConfig;
import net.minestom.server.world.Difficulty;

/**
 * Modern (26.1+) preset - the composed, pure-mechanics {@link MechanicsProfile} built from the config classes in this
 * package. Mechanics only - no compat or fixes (those install separately). Incomplete: player is still TODO. Assign with {@code polyp.profiles().setGlobal(Vanilla.profile())}.
 */
public final class Vanilla {

    private Vanilla() {}

    public static MechanicsProfile profile() {
        return MechanicsProfile.builder()
                .set(MechanicsKeys.ATTACK, Attack.config())
                .set(MechanicsKeys.KNOCKBACK, Knockback.melee())
                .set(MechanicsKeys.BLOCKING, Blocking.config())
                .set(MechanicsKeys.DAMAGE, Damage.config())
                .set(MechanicsKeys.DEATH, Death.config())
                .set(MechanicsKeys.COMBAT, Combat.config())
                .set(MechanicsKeys.PLAYER, Player.config())
                .set(MechanicsKeys.PROJECTILES, Projectiles.config())
                .set(MechanicsKeys.COOLDOWNS, Cooldowns.config())
                .set(MechanicsKeys.ATTRIBUTES, Attributes.config())
                .set(MechanicsKeys.CONSUMABLES, Consumables.config())
                .set(MechanicsKeys.VELOCITY, Movement.velocity())
                .set(MechanicsKeys.ITEM_PHYSICS, DroppedItemEntity.Model.MODERN)
                .set(MechanicsKeys.ITEM_DAMAGE, io.github.term4.polyp.presets.vanilla18.Items.damage())
                .set(MechanicsKeys.DIFFICULTY, Difficulty.EASY) // server.properties' default
                .set(MechanicsKeys.EXPLOSION, Explosion.config())
                .set(MechanicsKeys.BLOCKS, Blocks.config())
                .set(MechanicsKeys.CONTAINERS, Containers.config())
                .set(MechanicsKeys.HUNGER, Hunger.config())
                .set(MechanicsKeys.ITEMS, Items.registry())
                .set(MechanicsKeys.VRI, VriConfig.all().toBuilder().tntMinecartRules(TntMinecart.MODERN).build())
                .set(MechanicsKeys.FX, Fx.modern())
                .set(MechanicsKeys.MOBS, Mobs.config())
                .set(MechanicsKeys.FLUIDS, Fluids.config())
                .set(MechanicsKeys.DURABILITY, Durability.config())
                .set(MechanicsKeys.GLIDE, Glide.config())
                .set(MechanicsKeys.EXPERIENCE, io.github.term4.polyp.presets.vanilla18.Experience.config())
                .build();
    }
}
