package io.github.term4.polyp.presets.vanilla;

import net.minestom.server.entity.damage.DamageType;
import io.github.term4.polyp.mechanics.damage.types.projectile.ProjectileDamage;
import io.github.term4.polyp.mechanics.projectile.entities.ManagedProjectile;
import net.minestom.server.entity.Player;
import net.minestom.server.item.ItemStack;
import net.minestom.server.item.Material;
import net.minestom.server.item.MaterialTags;
import net.minestom.server.registry.RegistryTag;
import org.jetbrains.annotations.Nullable;
import java.util.Map;
import net.minestom.server.registry.RegistryKey;
import net.minestom.server.sound.SoundEvent;
import io.github.term4.polyp.config.KeySet;
import io.github.term4.polyp.mechanics.damage.types.floor.HotFloorDamage;
import io.github.term4.polyp.mechanics.damage.DamageConfig;
import io.github.term4.polyp.mechanics.damage.types.DamageTypeConfig;
import io.github.term4.polyp.mechanics.damage.types.breathing.BreathingConfig;
import io.github.term4.polyp.mechanics.damage.types.breathing.DrowningDamage;
import io.github.term4.polyp.mechanics.damage.types.freezing.FreezeConfig;
import io.github.term4.polyp.mechanics.damage.types.freezing.FreezeDamage;
import io.github.term4.polyp.mechanics.damage.types.breathing.SuffocationDamage;
import io.github.term4.polyp.mechanics.damage.types.burning.BurningConfig;
import io.github.term4.polyp.mechanics.damage.types.burning.BurningDamage;
import io.github.term4.polyp.mechanics.damage.types.burning.InFireDamage;
import io.github.term4.polyp.mechanics.damage.types.burning.LavaDamage;
import io.github.term4.polyp.mechanics.damage.types.cactus.CactusDamage;
import io.github.term4.polyp.mechanics.damage.types.fall.FallDamageConfig;
import io.github.term4.polyp.mechanics.damage.types.fall.Landing;
import io.github.term4.polyp.mechanics.damage.types.falling.FallingBlockConfig;
import io.github.term4.polyp.mechanics.damage.types.falling.FallingHit;
import net.minestom.server.instance.block.Block;
import io.github.term4.polyp.mechanics.damage.types.world.VoidDamage;
import io.github.term4.polyp.mechanics.damage.types.world.BorderDamage;
import io.github.term4.polyp.mechanics.damage.types.world.CrammingDamage;
import io.github.term4.polyp.mechanics.damage.types.burning.CampfireDamage;
import io.github.term4.polyp.mechanics.damage.types.bush.SweetBerryDamage;
import io.github.term4.polyp.mechanics.damage.types.fall.StalagmiteDamage;
import io.github.term4.polyp.mechanics.damage.types.falling.FallingAnvilDamage;
import io.github.term4.polyp.mechanics.damage.types.falling.FallingStalactiteDamage;
import io.github.term4.polyp.mechanics.damage.types.melee.MeleeDamageConfig;
import io.github.term4.polyp.mechanics.damage.types.starvation.StarvationDamage;
import net.minestom.server.entity.LivingEntity;
import net.minestom.server.entity.attribute.Attribute;

/** Modern (26.1) damage config: the modern fall formula ({@code MODERN_FLOOR}) and 26.1 burning behaviour. */
public final class Damage {

    private Damage() {}

    // the damage types' "effects"
    private static final Map<RegistryKey<DamageType>, SoundEvent> PLAYER_HURT_SOUNDS = Map.ofEntries(
            Map.entry(DamageType.IN_FIRE, SoundEvent.ENTITY_PLAYER_HURT_ON_FIRE),
            Map.entry(DamageType.ON_FIRE, SoundEvent.ENTITY_PLAYER_HURT_ON_FIRE),
            Map.entry(DamageType.LAVA, SoundEvent.ENTITY_PLAYER_HURT_ON_FIRE),
            Map.entry(DamageType.HOT_FLOOR, SoundEvent.ENTITY_PLAYER_HURT_ON_FIRE),
            Map.entry(DamageType.CAMPFIRE, SoundEvent.ENTITY_PLAYER_HURT_ON_FIRE),
            Map.entry(DamageType.FIREBALL, SoundEvent.ENTITY_PLAYER_HURT_ON_FIRE),
            Map.entry(DamageType.UNATTRIBUTED_FIREBALL, SoundEvent.ENTITY_PLAYER_HURT_ON_FIRE),
            Map.entry(DamageType.DROWN, SoundEvent.ENTITY_PLAYER_HURT_DROWN),
            Map.entry(DamageType.FREEZE, SoundEvent.ENTITY_PLAYER_HURT_FREEZE),
            Map.entry(DamageType.SWEET_BERRY_BUSH, SoundEvent.ENTITY_PLAYER_HURT_SWEET_BERRY_BUSH),
            Map.entry(DamageType.THORNS, SoundEvent.ENCHANT_THORNS_HIT));

    public static DamageConfig config() {
        return DamageConfig.builder()
                .invulTicks(10)
                .enableOverdamage(true)
                .syncHurtVelocity(true)
                // markHurt sends the motion for every hit; dealDefaultKnockback pushes for all but #no_knockback
                .hurtKnockback(ctx -> ctx.snap().noKnockback() ? Knockback.hurt() : Knockback.melee())
                .hurtTilt(true)
                .enabledTypes(KeySet.ALL)
                .playerHurtSound(ctx -> PLAYER_HURT_SOUNDS.getOrDefault(ctx.snap().minecraftType(), SoundEvent.ENTITY_PLAYER_HURT))
                .typeConfigs(
                        DamageTypeConfig.builder(HotFloorDamage.KEY).baseAmount(1.0).exhaustion(0.1f).build(),
                        DamageTypeConfig.builder(CactusDamage.KEY).baseAmount(1.0).exhaustion(0.1f).build(),
                        DamageTypeConfig.builder(CampfireDamage.KEY).exhaustion(0.1f)
                                .baseAmount(ctx -> ctx.detail() instanceof Block b && b.compare(Block.SOUL_CAMPFIRE) ? 2.0 : 1.0).build(),
                        DamageTypeConfig.builder(SweetBerryDamage.KEY).baseAmount(SweetBerryDamage.moving(0.003, 1.0)).exhaustion(0.1f).build(),
                        DamageTypeConfig.builder(CrammingDamage.KEY).baseAmount(CrammingDamage.over(24, 4, 6.0)).bypassArmor(true).build(),
                        voidDamage(),
                        borderDamage(),
                        fallDamage().build(),
                        fallDamage().key(StalagmiteDamage.KEY).build(),
                        fallingAnvil(0.1f),
                        FallingBlockConfig.builder().key(FallingStalactiteDamage.KEY)
                                .perBlock(ctx -> ctx.detail() instanceof FallingHit hit ? Math.max(hit.length(), 6.0) : 0.0)
                                .maxDamage(40.0).helmetFactor(0.75).exhaustion(0.1f).build(),
                        inFireDamage(),
                        lavaDamage(),
                        burningDamage(),
                        drownDamage(),
                        suffocationDamage(),
                        freezeDamage(),
                        starvationDamage(),
                        playerAttackDamage(),
                        thrownDamage()
                )
                .build();
    }

    /** 26.4 {@code Player.hurtServer}: a 0-damage hit lands on a player only from a {@code #knocks_back_players_even_with_zero_damage} item. */
    private static DamageTypeConfig thrownDamage() {
        return DamageTypeConfig.builder(ProjectileDamage.KEY)
                .triggersInvul(ctx -> !(ctx.snap().target() instanceof Player) || knocksBackAtZero(ctx.snap().detail()))
                .build();
    }

    private static final RegistryTag<Material> ZERO_DAMAGE_KNOCKBACK =
            Material.staticRegistry().getTag(MaterialTags.KNOCKS_BACK_PLAYERS_EVEN_WITH_ZERO_DAMAGE);

    private static boolean knocksBackAtZero(@Nullable Object detail) {
        ItemStack item = detail instanceof ManagedProjectile shot ? shot.item() : null;
        return item != null && ZERO_DAMAGE_KNOCKBACK != null && ZERO_DAMAGE_KNOCKBACK.contains(item.material());
    }

    /** Produced by the hunger food tick; starve is in BYPASSES_ARMOR and charges no exhaustion. */
    private static DamageTypeConfig starvationDamage() {
        return DamageTypeConfig.builder(StarvationDamage.KEY).baseAmount(1.0).bypassArmor(true).build();
    }

    private static MeleeDamageConfig playerAttackDamage() {
        return MeleeDamageConfig.builder().critMultiplier(1.5).exhaustion(0.1f).build();
    }

    /** Damages at air {@code <= -20}; modern air recovers {@code +4}/tick. */
    private static BreathingConfig drownDamage() {
        return BreathingConfig.builder()
                .key(DrowningDamage.KEY)
                .baseAmount(2.0)
                .airRefill(BreathingConfig.AirRefill.MODERN)
                .bypassArmor(true)
                .build();
    }

    // LivingEntity.aiStep + PowderSnowBlock; FREEZE is in #bypasses_armor
    private static FreezeConfig freezeDamage() {
        return FreezeConfig.builder()
                .key(FreezeDamage.KEY)
                .baseAmount(1.0)
                .bypassArmor(true)
                .effectDamage(1.5)
                .ticksToFreeze(140)
                .thawRate(2)
                .damageInterval(40)
                .slowdown(0.05)
                .fireMelts(true)
                .build();
    }

    /** Per tick while the head is in a solid block. */
    private static DamageTypeConfig suffocationDamage() {
        return DamageTypeConfig.builder(SuffocationDamage.KEY).baseAmount(1.0).bypassArmor(true).build();
    }

    /** 4 a tick from 64 blocks under the floor, on creative too; only the hurt window slows it. */
    public static DamageTypeConfig voidDamage() {
        return DamageTypeConfig.builder(VoidDamage.KEY)
                .baseAmount(ctx -> ctx.detail() instanceof Double depth && depth > 64 ? 4.0 : 0.0)
                .bypassAll(true)
                .bypassImmune(true)
                .build();
    }

    /** Vanilla's default border: 5 safe blocks, then 0.2 a block. */
    public static DamageTypeConfig borderDamage() {
        return DamageTypeConfig.builder(BorderDamage.KEY).baseAmount(BorderDamage.perBlock(5, 0.2)).bypassArmor(true).build();
    }

    public static DamageTypeConfig fallingAnvil(float exhaustion) {
        return FallingBlockConfig.builder()
                .key(FallingAnvilDamage.KEY)
                .perBlock(2.0)
                .maxDamage(40.0)
                .chipChance(ctx -> ctx.detail() instanceof FallingHit hit ? 0.05 + hit.blocks() * 0.05 : 0.0)
                .helmetFactor(0.75)
                .exhaustion(exhaustion)
                .build();
    }

    private static FallDamageConfig.Builder fallDamage() {
        return FallDamageConfig.builder()
                .formula(FallDamageConfig.Formula.MODERN_FLOOR)
                .bypassArmor(true) // 26 BYPASSES_ARMOR tag; only Feather Falling (EPF) reduces it
                // Jump Boost pushes +1/level onto SAFE_FALL_DISTANCE
                .threshold(ctx -> ctx.snap().target() instanceof LivingEntity le
                        ? le.getAttributeValue(Attribute.SAFE_FALL_DISTANCE) : 3.0)
                .damageModifier(1.0)
                .fallDamageMultiplier(1.0)
                .countsTouchdown(true)
                .landing(Landing.MODERN);
    }

    private static BurningConfig inFireDamage() {
        return BurningConfig.builder()
                .key(InFireDamage.KEY)
                .baseAmount(1.0)
                .igniteTicks(160)
                .igniteWarmupInvulMult(3)
                .contactIntervalTicks(1)
                .exhaustion(0.1f) // DamageTypes registry; on_fire (burn ticks) is 0.0
                .build();
    }

    private static BurningConfig lavaDamage() {
        return BurningConfig.builder()
                .key(LavaDamage.KEY)
                .baseAmount(4.0)
                .igniteTicks(300)
                .igniteWarmupTicks(1)
                .contactIntervalTicks(1)
                .exhaustion(0.1f)
                .build();
    }

    private static BurningConfig burningDamage() {
        return BurningConfig.builder()
                .key(BurningDamage.KEY)
                .baseAmount(1.0)
                .intervalTicks(20)
                .skipBurnWhileInLava(true)
                .bypassArmor(true) // 26 BYPASSES_ARMOR tag; in_fire/lava aren't
                .build();
    }
}
