package io.github.term4.polyp;

import io.github.term4.polyp.tracking.combat.CombatConfig;
import io.github.term4.polyp.mechanics.experience.ExperienceConfig;
import io.github.term4.polyp.mechanics.attack.AttackConfig;
import io.github.term4.polyp.mechanics.attribute.AttributeConfig;
import io.github.term4.polyp.mechanics.blocking.BlockingConfig;
import io.github.term4.polyp.mechanics.blocks.BlocksConfig;
import io.github.term4.polyp.mechanics.containers.ContainersConfig;
import io.github.term4.polyp.mechanics.cooldown.CooldownConfig;
import io.github.term4.polyp.mechanics.consumable.ConsumableConfig;
import io.github.term4.polyp.mechanics.damage.DamageConfig;
import io.github.term4.polyp.mechanics.damage.DeathConfig;
import io.github.term4.polyp.mechanics.durability.DurabilityConfig;
import io.github.term4.polyp.mechanics.movement.GlideConfig;
import io.github.term4.polyp.fx.FxRegistry;
import io.github.term4.polyp.mechanics.explosion.ExplosionConfig;
import io.github.term4.polyp.mechanics.hunger.HungerConfig;
import io.github.term4.polyp.mechanics.knockback.KnockbackConfig;
import io.github.term4.polyp.entity.lightning.LightningConfig;
import io.github.term4.polyp.mechanics.projectile.ProjectileConfig;
import io.github.term4.polyp.item.ItemRegistry;
import io.github.term4.polyp.platform.compatibility.CompatConfig;
import io.github.term4.polyp.platform.fixes.FixesConfig;
import io.github.term4.polyp.platform.player.PlayerConfig;
import io.github.term4.polyp.tracking.motion.VelocityRule;
import io.github.term4.polyp.entity.DroppedItemEntity;
import io.github.term4.polyp.mechanics.explosion.TntConfig;
import io.github.term4.polyp.entity.ItemEntityHealthConfig;
import io.github.term4.polyp.mechanics.fluids.FluidsConfig;
import io.github.term4.polyp.mechanics.mobs.MobsConfig;
import io.github.term4.polyp.vri.VriConfig;
import io.github.term4.polyp.util.tick.TickScalingConfig;
import net.minestom.server.world.Difficulty;

/** Catalog of the built-in {@link MechanicsProfile} config keys. */
public final class MechanicsKeys {

    private MechanicsKeys() {}

    public static final ConfigKey<AttackConfig> ATTACK = ConfigKey.of("polyp:attack", AttackConfig.class);
    public static final ConfigKey<DamageConfig> DAMAGE = ConfigKey.of("polyp:damage", DamageConfig.class);
    /** Kill credit and death messages. */
    public static final ConfigKey<CombatConfig> COMBAT = ConfigKey.of("polyp:combat", CombatConfig.class);
    public static final ConfigKey<DeathConfig> DEATH = ConfigKey.of("polyp:death", DeathConfig.class);
    public static final ConfigKey<KnockbackConfig> KNOCKBACK = ConfigKey.of("polyp:knockback", KnockbackConfig.class);
    public static final ConfigKey<PlayerConfig> PLAYER = ConfigKey.of("polyp:player", PlayerConfig.class);
    public static final ConfigKey<VelocityRule> VELOCITY = ConfigKey.of("polyp:velocity", VelocityRule.class);
    public static final ConfigKey<ProjectileConfig> PROJECTILES = ConfigKey.of("polyp:projectiles", ProjectileConfig.class);
    public static final ConfigKey<FixesConfig> FIXES = ConfigKey.of("polyp:fixes", FixesConfig.class);
    public static final ConfigKey<AttributeConfig> ATTRIBUTES = ConfigKey.of("polyp:attributes", AttributeConfig.class);
    public static final ConfigKey<TickScalingConfig> TICK_SCALING = ConfigKey.of("polyp:tick-scaling", TickScalingConfig.class);
    public static final ConfigKey<LightningConfig> LIGHTNING = ConfigKey.of("polyp:lightning", LightningConfig.class);
    public static final ConfigKey<DurabilityConfig> DURABILITY = ConfigKey.of("polyp:durability", DurabilityConfig.class);
    public static final ConfigKey<GlideConfig> GLIDE = ConfigKey.of("polyp:glide", GlideConfig.class);
    public static final ConfigKey<ExperienceConfig> EXPERIENCE = ConfigKey.of("polyp:experience", ExperienceConfig.class);
    public static final ConfigKey<HungerConfig> HUNGER = ConfigKey.of("polyp:hunger", HungerConfig.class);
    public static final ConfigKey<ConsumableConfig> CONSUMABLES = ConfigKey.of("polyp:consumables", ConsumableConfig.class);
    public static final ConfigKey<FxRegistry> FX = ConfigKey.of("polyp:fx", FxRegistry.class);
    public static final ConfigKey<BlockingConfig> BLOCKING = ConfigKey.of("polyp:blocking", BlockingConfig.class);
    /** Block placement that differs by era: which {@code BlockChest} pairs a chest. */
    public static final ConfigKey<BlocksConfig> BLOCKS = ConfigKey.of("polyp:blocks", BlocksConfig.class);
    /** Which blocks open as containers, and how each keys, fills and spills. */
    public static final ConfigKey<ContainersConfig> CONTAINERS = ConfigKey.of("polyp:containers", ContainersConfig.class);
    /** Server-authoritative item-use cooldowns. */
    public static final ConfigKey<CooldownConfig> COOLDOWNS = ConfigKey.of("polyp:item-cooldowns", CooldownConfig.class);
    /** Vanilla behaviors Minestom omits (crack overlay, block drops, item pickup/drop). */
    public static final ConfigKey<VriConfig> VRI = ConfigKey.of("polyp:vri", VriConfig.class);
    /** Dropped-item environment physics: 1.8 sink vs 26.1 float. */
    public static final ConfigKey<DroppedItemEntity.Model> ITEM_PHYSICS = ConfigKey.of("polyp:item-physics", DroppedItemEntity.Model.class);
    /** What destroys a dropped item: explosions, fire, lava, cactus, the void. */
    public static final ConfigKey<ItemEntityHealthConfig> ITEM_DAMAGE = ConfigKey.of("polyp:item-damage", ItemEntityHealthConfig.class);
    /** One per world; unset = the server's own, {@code MinecraftServer.getDifficulty()}. */
    public static final ConfigKey<Difficulty> DIFFICULTY = ConfigKey.of("polyp:difficulty", Difficulty.class);
    public static final ConfigKey<ExplosionConfig> EXPLOSION = ConfigKey.of("polyp:explosion", ExplosionConfig.class);
    /** The primed-TNT knobs (fuse/wire/bounce/place-ignition); ignition sources resolve it per scope and prime. */
    public static final ConfigKey<TntConfig> TNT = ConfigKey.of("polyp:tnt", TntConfig.class);
    public static final ConfigKey<CompatConfig> COMPAT = ConfigKey.of("polyp:compat", CompatConfig.class);
    public static final ConfigKey<ItemRegistry> ITEMS = ConfigKey.of("polyp:items", ItemRegistry.class);
    public static final ConfigKey<MobsConfig> MOBS = ConfigKey.of("polyp:mobs", MobsConfig.class);
    public static final ConfigKey<FluidsConfig> FLUIDS = ConfigKey.of("polyp:fluids", FluidsConfig.class);
}
