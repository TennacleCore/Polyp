package io.github.term4.polyp.presets.vanilla;

import io.github.term4.polyp.mechanics.projectile.shootables.Shootable;
import io.github.term4.polyp.vri.fishing.FishingRules;
import io.github.term4.polyp.mechanics.projectile.ProjectileConfig;
import io.github.term4.polyp.mechanics.projectile.shootables.Bow;
import io.github.term4.polyp.mechanics.projectile.shootables.FishingRod;
import io.github.term4.polyp.mechanics.projectile.types.WindCharge;
import io.github.term4.polyp.mechanics.projectile.types.Arrow;
import io.github.term4.polyp.mechanics.projectile.types.Egg;
import io.github.term4.polyp.mechanics.projectile.types.FishingBobber;
import io.github.term4.polyp.mechanics.projectile.types.Pearl;
import io.github.term4.polyp.mechanics.projectile.types.ProjectileTypeConfig;
import io.github.term4.polyp.mechanics.projectile.types.ProjectileTypeConfig.HitResponse;
import io.github.term4.polyp.mechanics.projectile.types.ProjectileTypeConfig.PhysicsOrder;
import io.github.term4.polyp.mechanics.projectile.types.ProjectileTypeConfig.RodDurability;
import io.github.term4.polyp.mechanics.projectile.types.ProjectileTypeConfig.RodPull;
import io.github.term4.polyp.mechanics.projectile.types.ProjectileTypeConfig.WireGrid;
import io.github.term4.polyp.mechanics.projectile.types.Snowball;
import io.github.term4.polyp.mechanics.projectile.types.IceBall;
import io.github.term4.polyp.mechanics.projectile.types.SpectralArrow;
import io.github.term4.polyp.mechanics.projectile.types.ExperienceBottle;
import io.github.term4.polyp.mechanics.projectile.types.SplashPotion;
import io.github.term4.polyp.mechanics.attribute.catalog.enchant.Channeling;
import io.github.term4.polyp.mechanics.attribute.catalog.enchant.Impaling;
import io.github.term4.polyp.mechanics.projectile.types.ThrownTrident;
import io.github.term4.polyp.mechanics.projectile.shootables.DrawPower;
import io.github.term4.polyp.mechanics.projectile.shootables.RocketUse;
import io.github.term4.polyp.mechanics.projectile.shootables.TridentThrow;
import io.github.term4.polyp.mechanics.damage.types.projectile.TridentDamage;
import io.github.term4.polyp.mechanics.attribute.catalog.enchant.Loyalty;
import io.github.term4.polyp.item.Enchants;
import net.minestom.server.coordinate.Vec;
import io.github.term4.polyp.mechanics.projectile.shootables.Crossbow;
import io.github.term4.polyp.mechanics.projectile.shootables.CrossbowConfig;
import io.github.term4.polyp.mechanics.attribute.catalog.enchant.Multishot;
import io.github.term4.polyp.mechanics.attribute.catalog.enchant.Piercing;
import io.github.term4.polyp.mechanics.attribute.catalog.enchant.QuickCharge;
import net.minestom.server.entity.ItemEntity;
import net.minestom.server.entity.Player;
import net.minestom.server.item.ItemStack;
import net.minestom.server.item.Material;
import net.minestom.server.sound.SoundEvent;
import java.util.Map;
import io.github.term4.polyp.mechanics.projectile.SpreadShape;
import io.github.term4.polyp.mechanics.projectile.cloud.CloudConfig;
import io.github.term4.polyp.mechanics.projectile.types.LingeringPotion;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.ToIntFunction;
import io.github.term4.polyp.mechanics.projectile.types.FireworkRocket;
import net.minestom.server.component.DataComponents;
import net.minestom.server.item.component.FireworkList;
import java.util.function.Predicate;
import io.github.term4.polyp.presets.vanilla18.Vanilla18;
import net.minestom.server.potion.CustomPotionEffect;
import net.minestom.server.potion.PotionEffect;

import java.util.List;

/** Modern (26.1) projectiles: the 1.8 baseline ({@code vanilla18.Projectiles}) with the 26.1 deltas applied. */
public final class Projectiles {

    private Projectiles() {}

    private static final Shootable[] LAUNCHERS =
            {new Bow(), new FishingRod(), new TridentThrow(), new Crossbow(crossbow()), new RocketUse()};

    private static final ProjectileConfig BASE_18 = Vanilla18.projectiles();

    /** A type entry's presence enables that type. */
    public static ProjectileConfig config() {
        return ProjectileConfig.builder()
                .defaults(defaults())
                .typeConfigs(
                        ProjectileTypeConfig.builder(Snowball.KEY).build(),
                        ProjectileTypeConfig.builder(Egg.KEY).build(),
                        ProjectileTypeConfig.builder(IceBall.KEY).damage(1.3).build(),
                        ProjectileTypeConfig.builder(Pearl.KEY).selfHit(HitResponse.PASS_THROUGH)
                                .shooterDeathDespawnTicks(0).build(), // enderPearlsVanishOnDeath
                        windCharge(),
                        arrow(),
                        spectralArrow(),
                        trident(),
                        fireworkRocket(),
                        splashPotion(),
                        experienceBottle(),
                        lingeringPotion(),
                        fishingBobber())
                .shootables(LAUNCHERS)
                .build();
    }

    /** The 26.1 throwable baseline: the 1.8 baseline with the shared modern deltas. */
    public static ProjectileTypeConfig defaults() {
        return projectileKnockback(modernDeltas(ProjectileTypeConfig.builder(BASE_18.defaults())))
                .gravity(0.03) // 26.1 getDefaultGravity is a plain double (the 1.8 0.03F widens differently)
                .build();
    }

    /**
     * The 1.8 arrow with the 26.1 deltas: {@code DEFLECT} covers both the creative-target and invul-window rejects (no
     * creative pass-through, unlike 1.8).
     */
    public static ProjectileTypeConfig arrow() {
        return projectileKnockback(modernDeltas(ProjectileTypeConfig.builder(BASE_18.typeConfig(Arrow.KEY))))
                .gravity(0.05)
                .physicsOrder(PhysicsOrder.DRAG_AFTER_MOVE) // 26.1 arrows kept the 1.8 order; only throwables flipped
                .invulnHit(HitResponse.DEFLECT)
                .deflect(-0.1, 0, -10, 10) // 26.3+ REVERSE at power 0.2 (26.1: 0.5)
                .build();
    }

    private static final SoundEvent[] QUICK_CHARGE_STARTS = {SoundEvent.ITEM_CROSSBOW_QUICK_CHARGE_1,
            SoundEvent.ITEM_CROSSBOW_QUICK_CHARGE_2, SoundEvent.ITEM_CROSSBOW_QUICK_CHARGE_3};

    /** {@code CrossbowItem} with the quick_charge, multishot and piercing enchantment data. */
    public static CrossbowConfig crossbow() {
        Predicate<ItemStack> arrows = s -> s.material() == Material.ARROW || s.material() == Material.TIPPED_ARROW
                || s.material() == Material.SPECTRAL_ARROW;
        Predicate<ItemStack> rockets = s -> s.material() == Material.FIREWORK_ROCKET;
        return CrossbowConfig.builder()
                .chargeTicks(item -> (int) Math.floor((1.25f - 0.25f * Enchants.level(item, QuickCharge.KEY)) * 20.0f))
                .projectiles(item -> 1 + 2 * Enchants.level(item, Multishot.KEY))
                .spread(item -> 10.0 * Enchants.level(item, Multishot.KEY))
                .pierce(item -> Enchants.level(item, Piercing.KEY))
                .heldAmmo(arrows.or(rockets)).storedAmmo(arrows)
                .ammo(Map.of(Material.ARROW, Arrow.INSTANCE, Material.TIPPED_ARROW, Arrow.INSTANCE,
                        Material.SPECTRAL_ARROW, SpectralArrow.INSTANCE, Material.FIREWORK_ROCKET, FireworkRocket.INSTANCE))
                .speed(load -> load.stream().anyMatch(s -> s.material() == Material.FIREWORK_ROCKET) ? 1.6 : 3.15)
                .crits(shooter -> shooter instanceof Player)
                .sounds(item -> {
                    int quick = Enchants.level(item, QuickCharge.KEY);
                    return quick > 0
                            ? new CrossbowConfig.Sounds(QUICK_CHARGE_STARTS[Math.min(quick, 3) - 1], null, SoundEvent.ITEM_CROSSBOW_LOADING_END)
                            : new CrossbowConfig.Sounds(SoundEvent.ITEM_CROSSBOW_LOADING_START,
                                    SoundEvent.ITEM_CROSSBOW_LOADING_MIDDLE, SoundEvent.ITEM_CROSSBOW_LOADING_END);
                })
                .build();
    }

    /** A crossbow's rocket: from 0.15 under the eye, straight with no gravity or drag; the burst is 5 + 2 per star.
     *  A starless one only bursts on a body or its fuse. */
    public static ProjectileTypeConfig fireworkRocket() {
        return modernDeltas(ProjectileTypeConfig.builder(FireworkRocket.KEY))
                .gravity(0.0).horizontalDrag(1.0).verticalDrag(1.0).waterDrag(1.0).waterPush(0.0)
                .speed(1.6)
                .launcherWear(new ProjectileTypeConfig.LauncherWear(3, false))
                .spawnOffsetForward(0.0).spawnOffsetVertical(-0.15)
                .damage(0.0).entityHit(HitResponse.DESTROY).removeOnBlockHit(true)
                .rocket(rocket(Projectiles::rocketFuse))
                .build();
    }

    public static ProjectileTypeConfig.Rocket rocket(ToIntFunction<ItemStack> fuse) {
        return new ProjectileTypeConfig.Rocket(fuse, 5.0, Projectiles::rocketDamage, Math::sqrt, true,
                rocket -> rocketDamage(rocket) > 0,
                new ProjectileTypeConfig.Climb(0.15, 0.002297, 0.05, 1.15, 1.0, 0.04),
                new ProjectileTypeConfig.Boost(0.1, 1.5, 0.5));
    }

    /** 1 + the stack's flight duration. */
    public static int rocketFlight(ItemStack rocket) {
        FireworkList fireworks = rocket.get(DataComponents.FIREWORKS);
        return 1 + (fireworks != null ? fireworks.flightDuration() : 0);
    }

    private static int rocketFuse(ItemStack rocket) {
        ThreadLocalRandom r = ThreadLocalRandom.current();
        return 10 * rocketFlight(rocket) + r.nextInt(6) + r.nextInt(7);
    }

    private static double rocketDamage(ItemStack rocket) {
        FireworkList fireworks = rocket.get(DataComponents.FIREWORKS);
        int stars = fireworks != null ? fireworks.explosions().size() : 0;
        return stars == 0 ? 0.0 : 5.0 + stars * 2;
    }

    /** {@code TridentItem.releaseUsing}: 2.5 from the eye after 10 ticks; 8 flat; Loyalty homes per level. */
    public static ProjectileTypeConfig trident() {
        return ProjectileTypeConfig.builder(arrow()).key(ThrownTrident.KEY)
                .speed(2.5)
                .launcherWear(new ProjectileTypeConfig.LauncherWear(1, true))
                .drawPower(DrawPower.heldFor(0.5f))
                .waterDrag(0.99)
                .damage(ctx -> 8.0 + Impaling.bonus(Enchants.level(ctx.item(), Impaling.KEY), ctx.target()))
                .damageType(TridentDamage.INSTANCE)
                .removeOnEntityHit(false).stuckInBody(false)
                .hitRecoil(new Vec(-0.01, -0.1, -0.01))
                .behavior(ctx -> Enchants.level(ctx.item(), Channeling.KEY) > 0 ? Channeling.VANILLA : null)
                .homing(ctx -> {
                    int level = Enchants.level(ctx.snap().item(), Loyalty.KEY);
                    return level > 0 ? new ProjectileTypeConfig.Homing(0.015 * level, 0.05 * level, 0.95) : null;
                })
                .build();
    }

    public static ProjectileTypeConfig spectralArrow() {
        return ProjectileTypeConfig.builder(arrow()).key(SpectralArrow.KEY)
                .hitEffects(List.of(new CustomPotionEffect(PotionEffect.GLOWING, 0, 200, false, true, true)))
                .build();
    }

    /** {@code WindChargeItem.use}: from the eye at 1.5, inaccuracy 1; a hurting projectile with no gravity or drag. */
    public static ProjectileTypeConfig windCharge() {
        return projectileKnockback(modernDeltas(ProjectileTypeConfig.builder(WindCharge.KEY)))
                .gravity(0.0).horizontalDrag(1.0).verticalDrag(1.0).waterDrag(1.0)
                .speed(1.5)
                .spawnOffsetForward(0.0).spawnOffsetVertical(0.0)
                .damage(1.0)
                .postAttack(true)
                .build();
    }

    /** {@code ThrownLingeringPotion.onHitAsPotion}: radius 3 shrinking to nothing over its 600 ticks, half a block per body. */
    public static ProjectileTypeConfig lingeringPotion() {
        return ProjectileTypeConfig.builder(splashPotion()).key(LingeringPotion.KEY)
                .cloud(CloudConfig.builder()
                        .radius(3.0f).radiusOnUse(-0.5f).duration(600).waitTime(10).radiusPerTick(-3.0f / 600)
                        .reapplyDelay(20).applyEvery(5).minRadius(0.5f).instantStrength(0.5)
                        .build())
                .build();
    }

    public static ProjectileTypeConfig experienceBottle() {
        return modernDeltas(ProjectileTypeConfig.builder(BASE_18.typeConfig(ExperienceBottle.KEY)))
                .gravity(0.07)
                .build();
    }

    public static ProjectileTypeConfig splashPotion() {
        return modernDeltas(ProjectileTypeConfig.builder(BASE_18.typeConfig(SplashPotion.KEY)))
                .gravity(0.05)
                .legacyPotionColors(false)
                .modernSplash(true)
                .build();
    }

    /**
     * The 1.8 bobber with the 26.1 deltas plus its own launch shape ({@code FishingHook} ctor: 0.3 forward yaw-only at
     * eye height, speed {@code 0.6 + 0.5/cos(pitch)} along the aim - tan clamped ±5 - no shooter momentum) and the 26.1
     * retrieve (no sqrt Y boost, durability 5/2). Spread approximates 26.1's per-axis triangle(0.0103365).
     */
    public static ProjectileTypeConfig fishingBobber() {
        return modernDeltas(ProjectileTypeConfig.builder(BASE_18.typeConfig(FishingBobber.KEY)))
                .gravity(0.03).horizontalDrag(0.92).verticalDrag(0.92)
                .momentum(0.0, 0.0)
                .spawnOffsetVertical(0.0)
                // forward is scaled by the 3D aim; /cos(pitch) restores the yaw-only 0.3 (floored near straight up/down)
                .spawnOffsetForward(ctx -> 0.3 / Math.max(0.1, Math.cos(Math.toRadians(ctx.shooter().getPosition().pitch()))))
                .speed(ctx -> {
                    double tan = Math.tan(Math.toRadians(ctx.shooter().getPosition().pitch()));
                    return 0.6 + 0.5 * Math.sqrt(1 + Math.min(tan * tan, 25.0));
                })
                .spread(0.0103365)
                .rodPull(RodPull.MODERN)
                .rodDurability(RodDurability.MODERN)
                .fishing(FishingRules.MODERN)
                .hookedMetadata(true) // native 26.1: the glued-bobber hooked visual
                // FishingHook.onHitEntity hooks with no hurt and no push; 1.8 hooks only on a landed 0-damage hit
                .entityHit(HitResponse.IMPACT)
                // FishingHook.canHitEntity; a 1.8 EntityItem isn't collidable
                .hits(ctx -> ctx.target() instanceof ItemEntity item && !item.isRemoved() ? Boolean.TRUE : null)
                .build();
    }

    // LivingEntity.hurtServer pushes along the projectile's motion, not away from the shooter
    private static ProjectileTypeConfig.Builder projectileKnockback(ProjectileTypeConfig.Builder b) {
        return b.knockback(Knockback.projectile()).knockbackSource(ProjectileTypeConfig.KnockbackSource.PROJECTILE);
    }

    /** The shared 1.8 -&gt; 26.1 deltas, applied over a 1.8 base. */
    private static ProjectileTypeConfig.Builder modernDeltas(ProjectileTypeConfig.Builder b) {
        return b
                .lightsTnt(true)
                .waterModel(ProjectileTypeConfig.WaterModel.MODERN) // fluid-height sensing: no 1.8 inset flicker
                .spawnOffsetSideways(0.0)
                .spreadShape(SpreadShape.TRIANGLE).spread(0.0172275)
                .momentumHorizontal(1.0)
                // momentum = the shooter's client motion, read at launch
                .momentumVertical(ctx -> ctx.shooter().isOnGround() ? 0.0 : 1.0)
                .deflect(-0.5, 0, -10, 10)
                .physicsOrder(PhysicsOrder.DRAG_BEFORE_MOVE)
                .wireGrid(WireGrid.MODERN)
                .leftOwnerImmunity(true)
                .despawnsOutsideHeight(false) // hasChunkAt reads the column only
                .shooterDeathDespawnTicks(-1); // a removed owner resolves to nothing, which keeps it flying
    }
}
