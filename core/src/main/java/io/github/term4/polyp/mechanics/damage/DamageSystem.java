package io.github.term4.polyp.mechanics.damage;

import net.kyori.adventure.text.Component;
import io.github.term4.polyp.MechanicsKeys;
import io.github.term4.polyp.ScopedSystem;
import io.github.term4.polyp.Polyp;
import io.github.term4.polyp.Services;
import io.github.term4.polyp.fx.FxContext;
import io.github.term4.polyp.fx.FxEffect;
import io.github.term4.polyp.mechanics.damage.DeathConfig;
import io.github.term4.polyp.mechanics.damage.DeathConfig.DeathContext;
import io.github.term4.polyp.mechanics.blocking.BlockingSystem;
import io.github.term4.polyp.mechanics.attribute.AttributeSystem;
import io.github.term4.polyp.mechanics.attribute.defense.Bypass;
import io.github.term4.polyp.mechanics.attribute.defense.MitigationRequest;
import io.github.term4.polyp.mechanics.attribute.defense.ProtectionCategory;
import io.github.term4.polyp.api.event.damage.DamageEvent;
import io.github.term4.polyp.api.event.damage.FatalDamageEvent;
import io.github.term4.polyp.api.event.damage.PreDamageEvent;
import io.github.term4.polyp.api.event.damage.DamageAppliedEvent;
import io.github.term4.polyp.config.FieldValue;
import io.github.term4.polyp.config.KeySet;
import io.github.term4.polyp.mechanics.damage.DamageCalculator.DamageResult;
import io.github.term4.polyp.mechanics.damage.DamageConfigResolver.DamageContext;
import io.github.term4.polyp.mechanics.damage.DamageConfigResolver.ResolvedDamageConfig;
import io.github.term4.polyp.mechanics.damage.silent.HurtSuppression;
import io.github.term4.polyp.mechanics.damage.silent.SilentDamage;
import io.github.term4.polyp.mechanics.damage.types.breathing.DrowningDamage;
import io.github.term4.polyp.mechanics.damage.types.DamageType;
import io.github.term4.polyp.mechanics.damage.types.DamageTypeConfig;
import io.github.term4.polyp.mechanics.damage.types.explosion.ExplosionDamage;
import io.github.term4.polyp.mechanics.damage.types.melee.MeleeDamage;
import io.github.term4.polyp.mechanics.damage.types.projectile.ProjectileDamage;
import io.github.term4.polyp.mechanics.knockback.KnockbackConfig;
import io.github.term4.polyp.mechanics.knockback.KnockbackSnapshot;
import io.github.term4.polyp.mechanics.knockback.KnockbackSystem;
import io.github.term4.polyp.mechanics.projectile.entities.arrow.StuckArrows;
import io.github.term4.polyp.util.tick.TickSystem;
import io.github.term4.polyp.util.tick.TickScaler;
import io.github.term4.polyp.util.tick.TickState;
import io.github.term4.polyp.world.Recipients;
import io.github.term4.polyp.platform.player.HitHold;
import io.github.term4.polyp.platform.player.PacketDelay;
import io.github.term4.polyp.platform.player.PolypPlayer;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.sound.Sound;
import net.minestom.server.adventure.AdventurePacketConvertor;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.sound.SoundEvent;
import net.minestom.server.coordinate.Vec;
import net.minestom.server.entity.Entity;
import net.minestom.server.entity.GameMode;
import net.minestom.server.entity.LivingEntity;
import net.minestom.server.entity.attribute.Attribute;
import net.minestom.server.entity.Player;
import net.minestom.server.entity.PlayerHand;
import net.minestom.server.entity.damage.Damage;
import net.minestom.server.item.ItemStack;
import net.minestom.server.network.packet.server.play.DamageEventPacket;
import net.minestom.server.network.packet.server.play.HitAnimationPacket;
import net.minestom.server.coordinate.Point;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.coordinate.Vec;
import io.github.term4.polyp.tracking.ClientFact;
import net.minestom.server.event.Event;
import net.minestom.server.event.EventDispatcher;
import net.minestom.server.event.ListenerHandle;
import net.minestom.server.event.EventNode;
import net.minestom.server.event.entity.EntityDamageEvent;
import net.minestom.server.event.entity.EntityDeathEvent;
import net.minestom.server.event.player.PlayerRespawnEvent;
import net.minestom.server.event.player.PlayerSpawnEvent;
import net.minestom.server.timer.TaskSchedule;
import net.minestom.server.tag.Tag;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Supplier;

/**
 * Main damage system: resolves config, computes the amount, fires {@link DamageEvent}, applies the 1.8 overdamage
 * rule, and applies the damage. Mirrors KnockbackSystem.
 *
 * <p>Every fresh hit except drowning broadcasts the victim's server-tracked velocity. Non-melee hits route it through
 * the {@link KnockbackSystem} with {@link DamageConfig#hurtKnockback}; melee's broadcast is its own knockback.
 */
public final class DamageSystem extends ScopedSystem<DamageConfig> {

    /** This system's identity for per-module TPS scaling (its {@code referenceTps} feel-baseline). */
    public static final Key KEY = Key.key("polyp:damage");

    private static final Tag<TickState> INVUL_DAMAGE = Tag.Transient("polyp:invul-damage");
    /** Set around a replacement hit's {@code damage()} call: the listener below strips the hurt animation and sound. */
    private static final Tag<Boolean> REPLACEMENT = Tag.Transient("polyp:replacement-hit");
    /** Amount of the hit that opened the current invulnerability window (for overdamage replacement). */
    private static final Tag<Float> LAST_DAMAGE = Tag.Transient("polyp:last-damage");
    private static final Tag<DamageType> LAST_DAMAGE_TYPE = Tag.Transient("polyp:last-damage-type");
    /** Melee weapon that opened the current invulnerability window ({@code null} = fist / non-melee). */
    private static final Tag<ItemStack> OPENING_ITEM = Tag.Transient("polyp:opening-hit-item");

    /** Default invul ticks (vanilla 1.8) when nothing resolves; scaled to live TPS at the stamp site. */
    public static final int DEFAULT_INVUL_TICKS = 10;

    /** Fallback death-animation length when a scoped {@link DeathConfig#deathAnimationTicks} is unset (vanilla {@code deathTime} 20). */
    private static final int DEATH_ANIMATION_TICKS = 20;

    // Pre/Applied/Fatal fire only when listened to; main always fires
    private static final ListenerHandle<PreDamageEvent> PRE_DAMAGE = EventDispatcher.getHandle(PreDamageEvent.class);
    private static final ListenerHandle<DamageAppliedEvent> DAMAGE_APPLIED = EventDispatcher.getHandle(DamageAppliedEvent.class);
    private static final ListenerHandle<FatalDamageEvent> FATAL_DAMAGE = EventDispatcher.getHandle(FatalDamageEvent.class);
    private static final AtomicBoolean CLOCK_RESET = new AtomicBoolean();

    private final DamageCalculator calc;
    private final DamageTypeRegistry registry;
    private final Services services;
    private final EventNode<@NotNull Event> node;

    public DamageSystem(Polyp polyp, DamageConfig config) {
        super(polyp, MechanicsKeys.DAMAGE, config);
        this.node = EventNode.all("polyp:damage");
        this.services = polyp.services();
        this.calc = new DamageCalculator(this.services);
        this.registry = new DamageTypeRegistry(this, polyp).registerVanillaDefaults();
        // window stamps ride the victim's per-instance clock; the TickState future-guard misses a coinciding long-lived instance
        this.node.addListener(PlayerSpawnEvent.class, e -> clearDamageWindow(e.getPlayer()));
        // vanilla sends the hurt sound to everyone EXCEPT the victim, whose own client predicts it
        // (EntityPlayerSP/LocalPlayer override playSound; a remote entity's playSound is a client no-op in both
        // eras). Minestom sends viewers AND self - re-emit to viewers only, or the victim doubles / attackers hear nothing
        this.node.addListener(EntityDamageEvent.class, e -> {
            Entity victim = e.getEntity();
            // vanilla's replacement hit moves the health and nothing else (attackEntityFrom's flag is false); the
            // victim's own client still flashes on the drop, in both eras, off the health packet alone
            if (Boolean.TRUE.equals(victim.getTag(REPLACEMENT))) {
                e.setAnimation(false);
                e.setSound(null);
                return;
            }
            SoundEvent sound = e.getSound();
            if (sound == null || !e.shouldAnimate()) return;
            e.setSound(null);
            HurtSound pending = HURT_SOUND.get();
            if (pending != null && pending.victim == victim) pending.sound = sound;
            else hurtSound(victim, sound);
        });
        if (CLOCK_RESET.compareAndSet(false, true)) {
            TickSystem.onClockChange(e -> {
                if (e instanceof LivingEntity le) clearDamageWindow(le);
            });
        }
        // vanilla clears effects + transient combat state on death; Minestom's kill() does not and the Player object
        // survives respawn. An unset DeathConfig knob defaults to vanilla (on / 20-tick animation).
        this.node.addListener(EntityDeathEvent.class, e -> {
            if (!(e.getEntity() instanceof LivingEntity dead)) return;
            DeathContext ctx = new DeathContext(dead);
            DeathConfig death = effectiveDeath(polyp.profiles().resolve(dead, MechanicsKeys.DEATH), ctx);
            if (dead instanceof Player p) DeathDrops.spill(p, death, ctx);
            AttributeSystem attrs = services.attributes();
            if (attrs != null) attrs.died(dead);
            // a player's (EntityPlayerMP.onDeath); a mob's corpse keeps its swirl for its animation (captured)
            if (dead instanceof Player && deathFlag(death != null ? death.clearEffects(ctx) : null)) dead.clearEffects();
            if (deathFlag(death != null ? death.resetMechanicsState(ctx) : null)) resetMechanicsState(dead);
            // Minestom keeps the health-0 entity in the world (1.8/Via replays the death smoke on chunk reload); hide it
            // only AFTER the animation plays, and guard so a fast respawn doesn't hide the live player
            if (deathFlag(death != null ? death.hideCorpse(ctx) : null) && dead instanceof Player p) {
                Integer knob = death != null ? death.deathAnimationTicks(ctx) : null;
                int ticks = knob != null ? knob : DEATH_ANIMATION_TICKS;
                p.scheduler().buildTask(() -> {
                    if (!p.isDead()) return;
                    p.setTag(CORPSE_HIDDEN, true);
                    p.setAutoViewable(false);
                }).delay(TaskSchedule.tick(TickScaler.duration(p, ticks, KEY))).schedule();
            }
        });
        // re-show the respawned player NEXT tick (after the respawn teleport, else viewers re-see them at the death
        // spot); keyed on the hide itself, never on the scope the respawn lands under. The tag is read on that
        // tick, not here: this event fires while isDead still stands, so the hide above can land between the two
        // - and a respawn inside one instance raises no spawn event to catch what is left over
        this.node.addListener(PlayerRespawnEvent.class, e -> e.getPlayer().scheduleNextTick(DamageSystem::reshow));
        this.node.addListener(PlayerSpawnEvent.class, e -> { // alive and still tagged: a respawn this node never saw
            if (!e.getPlayer().isDead()) reshow(e.getPlayer());
        });
    }

    /** On while the corpse is hidden: what the restore keys on. */
    private static final Tag<Boolean> CORPSE_HIDDEN = Tag.Transient("polyp:corpse-hidden");

    private static void reshow(Entity body) {
        if (!body.hasTag(CORPSE_HIDDEN)) return; // whoever else hid them owns their own restore
        body.removeTag(CORPSE_HIDDEN);
        body.setAutoViewable(true);
    }

    /**
     * Resolution context for a snapshot, applying the config chain (snapshot -> victim scope -> install) when the
     * snapshot carries none. Producers use this to read per-type knobs before emitting.
     */
    public DamageContext contextFor(DamageSnapshot snap) {
        DamageSnapshot working = snap.config() != null ? snap : snap.withConfig(configFor(snap.target()));
        return DamageContext.of(working, services);
    }

    /** Whether {@code type} is enabled for {@code target} under its effective config chain. */
    public boolean typeEnabled(DamageType type, Entity target) {
        return typeEnabled(contextFor(DamageSnapshot.of(target, type)));
    }

    /** The scope's type selection ({@code damage/enabledTypes}) - the one switch a type has, producers included. */
    public static boolean typeEnabled(DamageContext ctx) {
        DamageConfig scoped = ctx.snap().config();
        return FieldValue.resolve(scoped != null ? scoped.enabledTypes : null, ctx, KeySet.ALL).admits(ctx.snap().type().key());
    }

    /**
     * Outcome of {@link #apply}, mirroring vanilla {@code damageEntity}: rulesets gate effects on it (knockback on
     * {@link #FRESH_DAMAGE}, sprint reset on {@link #landed()}).
     */
    public enum DamageOutcome {
        /** Absorbed by the i-frame window, or zero / disabled. Distinct from {@link #IMMUNE}. */
        BLOCKED,
        /** Fundamentally immune (creative/spectator), or a listener refused the hit (protection, a dead seat, a teammate):
         *  no damage and no knockback. Kept distinct from {@link #BLOCKED} so a projectile can react differently - a 1.8
         *  arrow passes through an immune target but deflects off an i-frame one. */
        IMMUNE,
        /** Overdamage replacement inside the i-frame window: damage dealt, but the fresh effects are skipped. */
        OVERDAMAGE,
        /** Fresh damage - full effects (knockback, opens the i-frame window). */
        FRESH_DAMAGE;

        /** Damage was dealt (fresh or replacement). */
        public boolean landed() { return this == OVERDAMAGE || this == FRESH_DAMAGE; }
    }

    /** The delay a hit of {@code snap} waits on for its victim's client, or {@code null}: it lands at once. */
    public @Nullable PacketDelay holdFor(DamageSnapshot snap) {
        if (!(snap.target() instanceof PolypPlayer)) return null;
        DamageConfig effective = snap.config() != null ? snap.config() : configFor(snap.target());
        if (effective == null) return null;
        DamageContext ctx = DamageContext.of(snap.config() != null ? snap : snap.withConfig(effective), services);
        PacketDelay delay = FieldValue.resolve(effective.withOverlay(ctx).hitHold, ctx);
        return delay != null && !delay.holdsNothing() && ctx.typeConfig().held(ctx) ? delay : null;
    }

    /** Runs {@code landing} as one hit on {@code snap}'s victim, held per {@link #holdFor}: the damage and the producer's knockback leave together. */
    public <T> T land(DamageSnapshot snap, Supplier<T> landing) {
        PacketDelay delay = holdFor(snap);
        if (delay == null) return landing.get();
        List<T> out = new ArrayList<>(1);
        HitHold.hold((PolypPlayer) snap.target(), delay, () -> out.add(landing.get()));
        return out.getFirst();
    }

    /**
     * Applies damage from a snapshot. Base amount comes from the {@link DamageCalculator}; type-specific modifiers are
     * baked into the snapshot beforehand. Returns the {@link DamageOutcome} so rulesets can gate effects.
     */
    public DamageOutcome apply(DamageSnapshot snap) {
        return land(snap, () -> applyNow(snap));
    }

    // the events as for a living target, then the entity's own hurtServer
    private DamageOutcome hurt(Hurtable hurtable, DamageSnapshot snap) {
        DamageSnapshot working = snap;
        if (PRE_DAMAGE.hasListener()) {
            PreDamageEvent pre = new PreDamageEvent(working, services);
            EventDispatcher.call(pre);
            if (pre.isCancelled()) return DamageOutcome.IMMUNE;
            working = pre.finalSnap();
        }
        DamageEvent event = new DamageEvent(working, calc.compute(working).amount(), services);
        EventDispatcher.call(event);
        if (event.isCancelled()) return DamageOutcome.IMMUNE;
        return hurtable.hurt(event.finalSnap().withAmount(event.amount()), services)
                ? DamageOutcome.FRESH_DAMAGE : DamageOutcome.BLOCKED;
    }

    private DamageOutcome applyNow(DamageSnapshot snap) {
        if (snap.target() instanceof Hurtable hurtable) return hurt(hurtable, snap);
        if (!(snap.target() instanceof LivingEntity)) return DamageOutcome.BLOCKED;

        // config: snapshot -> victim scope -> install
        DamageConfig effective = snap.config() != null ? snap.config() : configFor(snap.target());
        if (effective == null) return DamageOutcome.BLOCKED;

        DamageSnapshot working = snap.config() != null ? snap : snap.withConfig(effective);

        if (PRE_DAMAGE.hasListener()) {
            PreDamageEvent pre = new PreDamageEvent(working, services);
            EventDispatcher.call(pre);
            if (pre.isCancelled()) return DamageOutcome.IMMUNE;
            working = pre.finalSnap();
            if (!(working.target() instanceof LivingEntity)) return DamageOutcome.BLOCKED;
        }

        DamageResult result = calc.compute(working);

        float amount = result.amount();

        DamageEvent event = new DamageEvent(working, amount, services);
        EventDispatcher.call(event);
        if (event.isCancelled()) return DamageOutcome.IMMUNE;

        DamageSnapshot finalSnap = event.finalSnap();
        if (!(finalSnap.target() instanceof LivingEntity living)) return DamageOutcome.BLOCKED;

        DamageType type = finalSnap.type();
        DamageContext typeCtx = contextFor(finalSnap);
        DamageTypeConfig typeCfg = typeCtx.typeConfig();
        // read off the final snap so a listener can swap in a config
        if (!typeEnabled(typeCtx)) return DamageOutcome.BLOCKED;
        amount = event.amount();
        boolean bypassImmune = event.bypassImmune() || typeCfg.bypassImmune(typeCtx);
        boolean bypassInvul = event.bypassInvul() || typeCfg.bypassInvul(typeCtx);

        if (!bypassImmune && isImmune(living)) return DamageOutcome.IMMUNE;

        // Fire Resistance blocks at the hit entry (1.8 damageEntity / 26 hurtServer return false): before i-frames and
        // mitigation, so it consumes no invul window and never flashes. Not gated by the i-frame bypass.
        AttributeSystem fireAttrs = services.attributes();
        if (fireAttrs != null && type.protectionCategories().contains(ProtectionCategory.FIRE) && fireAttrs.fireResistant(living)) {
            return DamageOutcome.BLOCKED;
        }
        if (!bypassImmune && fireAttrs != null && fireAttrs.armorImmune(living, type.key())) return DamageOutcome.BLOCKED;

        // the same snapshot the base amount came from, unless a listener swapped the config under us
        ResolvedDamageConfig resolved = typeCtx.snap() == working
                ? result.config() : calc.resolveConfig(typeCtx.snap());

        boolean overdamage = Boolean.TRUE.equals(pick(typeCfg.overdamage(typeCtx), resolved.enableOverdamage()));
        boolean generalSilent = Boolean.TRUE.equals(pick(typeCfg.silent(typeCtx), resolved.silent()));

        boolean replacement = event.invulnerable() && !bypassInvul;
        if (replacement && !overdamage) return DamageOutcome.BLOCKED;

        amount = applyComponents(typeCtx, event, amount, replacement);
        Double helmet = typeCfg.helmetFactor(typeCtx);
        if (helmet != null && amount > 0 && !living.getHelmet().isAir()) {
            var durability = services.durability();
            if (durability != null) durability.helmet(living, amount, type);
            amount *= helmet.floatValue();
        }
        // vanilla gates and subtracts raw amounts; blocking and mitigation see only the difference, with a fresh roll
        float raw = amount;
        if (replacement) {
            if (raw <= event.stored()) return DamageOutcome.BLOCKED;
            amount = raw - event.stored();
        }
        // Blocking (sword/shield): vanilla reduces a blocked hit BEFORE armor (1.8 EntityHuman.damageEntity). The
        // BlockingSystem owns the decision entirely (is the player blocking, the behavior, what's blockable).
        boolean triggersInvul = typeCfg.triggersInvul(typeCtx);
        if (amount == 0f && !triggersInvul) return DamageOutcome.BLOCKED; // refused before a shield sees it
        BlockingSystem blocking = services.blocking();
        BlockingSystem.Block block = blocking != null ? blocking.reduce(living, typeCtx, amount) : null;
        boolean blocked = block != null && block.blocked();
        if (block != null) amount = block.amount();
        if (block != null && block.endsHit()) {
            // 26.4 hurtServer: no damage, no knockback, but the cooldown opens on lastHurt = 0
            if (!replacement && claimWindow(living, invulWindow(living, typeCfg, typeCtx, resolved, triggersInvul), bypassInvul)) {
                living.setTag(LAST_DAMAGE, 0f);
                living.setTag(LAST_DAMAGE_TYPE, type);
                if (living instanceof Player defender) blocking.playBlocked(defender, block.item());
            }
            return DamageOutcome.BLOCKED;
        }
        amount = applyMitigation(living, type, typeCfg, typeCtx, amount);

        if (replacement) {
            Boolean odSilent = pick(typeCfg.overdamageSilent(typeCtx), resolved.overdamageSilent());
            boolean replacementSilent = odSilent != null ? odSilent : generalSilent;
            // fully mitigated still counts: vanilla's damageEntity returns true
            float absorbed = absorbed(living, amount);
            boolean replaced = amount <= 0 || applyDamage(living, type, finalSnap, amount, replacementSilent, false);
            if (replaced) {
                living.setTag(LAST_DAMAGE, raw);
                living.setTag(LAST_DAMAGE_TYPE, type);
                // vanilla runs the post-hit enchant effects on ANY landed hit - an overdamage refresh included
                // (EntityHuman.attack applies fire aspect whenever damageEntity returns true)
                dispatchWeaponOnHit(living, finalSnap);
            }
            fireDamageApplied(finalSnap, replaced ? Math.max(amount, 0f) : 0f, replaced ? absorbed : 0f, DamageOutcome.OVERDAMAGE, blocked, !replaced);
            return DamageOutcome.OVERDAMAGE;
        }

        // fresh hit: a 0-damage hit still lands when its type triggers invul (snowball/egg); only negative or non-invul 0 is dropped
        if (amount < 0 || (amount == 0f && !triggersInvul)) return DamageOutcome.BLOCKED;

        int window = invulWindow(living, typeCfg, typeCtx, resolved, triggersInvul);
        // claimed before the hit lands, as vanilla stamps hurtResistantTime ahead of damageEntity0: two attackers
        // on different partition threads both read the gate above, only one opens the window
        if (!claimWindow(living, window, bypassInvul)) return DamageOutcome.BLOCKED;

        float absorbed = absorbed(living, amount);
        boolean landed = applyDamage(living, type, finalSnap, amount, generalSilent, true);
        if (blocked && living instanceof Player defender) blocking.playBlocked(defender, block.item());
        if (landed) {
            storeOpeningItem(living, finalSnap.item());
            living.setTag(LAST_DAMAGE, raw);
            living.setTag(LAST_DAMAGE_TYPE, type);
        }
        if (landed && !blocked && !generalSilent && Boolean.TRUE.equals(resolved.hurtTilt()) && !finalSnap.noKnockback()
                && living instanceof Player victim) {
            tilt(victim, finalSnap);
        }
        Boolean ownsFlag = typeCfg.ownsVelocityBroadcast(typeCtx);
        boolean ownsVelocity = ownsFlag != null ? ownsFlag : knockbackOwnsVelocity(type);
        if (Boolean.TRUE.equals(resolved.syncHurtVelocity())
                && !ownsVelocity
                && resolved.hurtKnockback() != null
                && !DROWN_KEY.equals(type.key())) {
            applyHurtKnockback(living, finalSnap, resolved.hurtKnockback());
        }
        // a cancelled kill took nothing: no enchant on-hit, and the feed says zero
        if (landed) dispatchWeaponOnHit(living, finalSnap);
        fireDamageApplied(finalSnap, landed ? amount : 0f, landed ? absorbed : 0f, DamageOutcome.FRESH_DAMAGE, blocked, !landed);
        return DamageOutcome.FRESH_DAMAGE;
    }

    private int invulWindow(LivingEntity living, DamageTypeConfig typeCfg, DamageContext typeCtx,
                            ResolvedDamageConfig resolved, boolean triggersInvul) {
        Integer invulTicks = pick(typeCfg.invulTicks(typeCtx), resolved.invulTicks());
        return triggersInvul && invulTicks != null && invulTicks > 0
                // a server-authoritative duration: the vanilla-tick count stretched to live TPS (identity at 20)
                ? TickScaler.duration(invulTicks, polyp.profiles().resolve(living, MechanicsKeys.TICK_SCALING), KEY) : 0;
    }

    // applyDamage is false only for a cancelled fatal
    private void fireDamageApplied(DamageSnapshot snap, float dealt, float absorbed, DamageOutcome outcome, boolean blocked,
                                   boolean fatalCancelled) {
        AttributeSystem attrs = services.attributes();
        if (attrs != null && !fatalCancelled && (!blocked || dealt > 0) && snap.target() instanceof LivingEntity victim) {
            attrs.hurt(victim, snap, dealt);
        }
        if (DAMAGE_APPLIED.hasListener()) {
            EventDispatcher.call(new DamageAppliedEvent(snap, dealt, absorbed, outcome, blocked, fatalCancelled, services));
        }
    }

    /** Weapon on-hit enchant side effects (Fire Aspect, ...): defined in the attribute catalog, triggered here. */
    private void dispatchWeaponOnHit(LivingEntity victim, DamageSnapshot snap) {
        AttributeSystem attrs = services.attributes();
        if (attrs == null || !(snap.source() instanceof LivingEntity attacker)) return;
        ItemStack weapon = snap.item();
        if (weapon == null || weapon.isAir()) return;
        attrs.dispatchWeaponOnHit(attacker, victim, weapon);
    }

    /** Default for the per-type {@code ownsVelocityBroadcast} knob: these deliver their own KB, so the generic hurt velocity isn't also sent. */
    private static boolean knockbackOwnsVelocity(DamageType type) {
        return MeleeDamage.KEY.equals(type.key()) || ProjectileDamage.KEY.equals(type.key()) || ExplosionDamage.KEY.equals(type.key());
    }

    private static <T> @Nullable T pick(@Nullable T typeValue, @Nullable T globalValue) {
        return typeValue != null ? typeValue : globalValue;
    }

    /** The inventory's death spill for a death a game decides itself, which never reaches {@code kill()}. */
    public void spill(@NotNull Player dead) {
        DeathContext ctx = new DeathContext(dead);
        DeathDrops.spill(dead, effectiveDeath(polyp.profiles().resolve(dead, MechanicsKeys.DEATH), ctx), ctx);
    }

    /** A nullable {@link DeathConfig} toggle: unset (or true) is on; only an explicit {@code false} disables. */
    private static boolean deathFlag(@Nullable Boolean v) { return !Boolean.FALSE.equals(v); }

    private static @Nullable DeathConfig effectiveDeath(@Nullable DeathConfig cfg, DeathContext ctx) {
        return cfg != null ? cfg.withOverlay(ctx) : null;
    }

    /** Vanilla {@code damageEntity}: drowning is the one source that never triggers {@code ac()}. */
    private static final Key DROWN_KEY = Key.key("minecraft:drown");

    /** Hands the hit to {@link AttributeSystem#mitigate} (armor → resistance → EPF, vanilla order; absorption is Minestom's). */
    private float applyMitigation(LivingEntity living, DamageType type, DamageTypeConfig typeCfg, DamageContext ctx, float amount) {
        AttributeSystem attrs = services.attributes();
        if (attrs == null || amount <= 0) return amount;
        // the damage type contributes the broad stage flags; the snapshot (item/attack) contributes targeted bypass
        Bypass bypass = Bypass.builder()
                .all(typeCfg.bypassAll(ctx))
                .armor(typeCfg.bypassArmor(ctx))
                .effects(typeCfg.bypassEffects(ctx))
                .enchants(typeCfg.bypassEnchants(ctx))
                .build()
                .merge(ctx.snap().bypass());
        MitigationRequest req = MitigationRequest.of(type.protectionCategories(), bypass, ThreadLocalRandom.current(), ctx.snap().item());
        var durability = services.durability();
        if (durability != null && !bypass.armorStage()) durability.armor(living, amount, type);
        return attrs.mitigate(living, amount, req);
    }

    private void tilt(Player victim, DamageSnapshot snap) {
        if (!polyp.clientInfo().has(victim, ClientFact.HURT_TILT)) return;
        Vec toSource = Vec.ZERO;
        Pos at = victim.getPosition();
        Point from = hurtOrigin(snap);
        if (snap.detail() instanceof Entity shot) toSource = shot.getVelocity().neg(); // a projectile's flight, not its place
        else if (from != null) toSource = new Vec(from.x() - at.x(), 0, from.z() - at.z());
        float yaw = (float) Math.toDegrees(Math.atan2(toSource.z(), toSource.x())) - at.yaw();
        victim.sendPacket(new HitAnimationPacket(victim.getEntityId(), yaw));
    }

    // DamageSource.getSourcePosition
    private static @Nullable Point hurtOrigin(DamageSnapshot snap) {
        if (snap.point() != null) return snap.point();
        return snap.source() != null ? snap.source().getPosition() : null;
    }

    /** The hurt velocity broadcast, routed through the {@link KnockbackSystem} so all velocity sends share one path. */
    private void applyHurtKnockback(LivingEntity living, DamageSnapshot hit, KnockbackConfig cfg) {
        KnockbackSystem kb = services.knockback();
        if (kb == null) return;
        Point from = hurtOrigin(hit);
        KnockbackSnapshot snap = new KnockbackSnapshot(living, false, null,
                from != null ? from : living.getPosition(), living.getPosition().direction(), cfg);
        AttributeSystem attrs = services.attributes();
        double resistance = attrs != null ? attrs.knockbackResistance(living)
                : living.getAttributeValue(Attribute.KNOCKBACK_RESISTANCE);
        // 1.8 rolls to negate; a config that scales does its own
        if (resistance > 0 && kb.resolveConfig(snap).resistance() == KnockbackConfig.Resistance.NONE
                && ThreadLocalRandom.current().nextDouble() < resistance) return;
        kb.apply(snap);
    }

    private float applyComponents(DamageContext ctx, DamageEvent event, float amount, boolean overdamage) {
        DamageConfig cfg = event.config();
        if (cfg == null) cfg = configFor(event.target());
        if (cfg == null) return amount;
        List<DamageComponent> components = cfg.withOverlay(ctx).customComponents;
        if (components == null || components.isEmpty()) return amount;
        for (DamageComponent component : components) {
            Float next = component.apply(ctx, event, amount, overdamage);
            if (next != null) amount = next;
        }
        return amount;
    }

    private static void storeOpeningItem(LivingEntity living, @Nullable ItemStack item) {
        if (item != null && !item.isAir()) living.setTag(OPENING_ITEM, item);
        else living.removeTag(OPENING_ITEM);
    }

    /** Melee weapon that opened the target's current damage-invul window, or {@code null} (fist / none). */
    public static @Nullable ItemStack openingHitItem(LivingEntity target) {
        return target.getTag(OPENING_ITEM);
    }

    private final class LoggedDamage extends Damage {
        LoggedDamage(DamageSnapshot snap, float amount) {
            super(snap.minecraftType(), snap.source(), snap.source(), snap.point(), amount);
        }

        @Override public @Nullable Component buildDeathMessage(Player killed) {
            return polyp.combat().deathMessage(killed, super.buildDeathMessage(killed));
        }

        @Override public @Nullable Component buildDeathScreenText(Player killed) {
            return polyp.combat().deathMessage(killed, super.buildDeathScreenText(killed));
        }
    }

    /** {@code false} when a {@link FatalDamageEvent} listener kept them up: nothing was applied. */
    private boolean applyDamage(LivingEntity living, DamageType type, DamageSnapshot snap, float amount, boolean silent,
                                boolean fresh) {
        boolean fatalBlow = wouldKill(living, amount);
        polyp.combat().record(snap, amount, fatalBlow);
        if (fatalBlow && saved(living, snap)) {
            if (fresh && !silent) hurtFlash(living, snap, amount); // hurtServer: a pop plays neither the hurt nor the death sound
            return true;
        }
        if (FATAL_DAMAGE.hasListener() && wouldKill(living, amount)) {
            FatalDamageEvent fatal = new FatalDamageEvent(snap, amount, services);
            FxContext at = FxContext.of(living); // a listener that respawns the victim moves them before the feedback
            EventDispatcher.call(fatal);
            if (fatal.isCancelled()) {
                polyp.combat().decided(living);
                // vanilla's replacement hit carries no hurt feedback, killing or not (attackEntityFrom's flag is false)
                if (fresh && !silent) hurtEffectsOnly(living, type, snap, amount, at);
                return false;
            }
        }
        // lethal hits fall through to living.damage() so Minestom handles death
        if (silent && living instanceof Player p) {
            // absorption absorbs first (Minestom's damage() does this; the silent path sets health directly, so replicate it)
            float absorb = p.getAdditionalHearts();
            float absorbed = Math.min(absorb, amount);
            float newHealth = p.getHealth() - (amount - absorbed);
            if (newHealth > 0) {
                if (absorbed > 0) p.setAdditionalHearts(absorb - absorbed);
                SilentDamage.setHealthWithoutHurtEffect(p, newHealth, polyp.clientInfo());
                return true;
            }
        }
        Entity source = snap.source();
        Damage damage = new LoggedDamage(snap, amount);
        if (fresh && wouldKill(living, amount)) {
            living.damage(damage);
            return true;
        }
        if (fresh) {
            // 1.8 sends the hurt, then its sound; the event's listeners run ahead of Minestom's hurt packet
            HurtSound pending = new HurtSound(living);
            HurtSound outer = HURT_SOUND.get();
            HURT_SOUND.set(pending);
            try {
                living.damage(damage);
            } finally {
                HURT_SOUND.set(outer);
            }
            if (pending.sound != null) hurtSound(living, playerHurtSound(living, snap, pending.sound));
            return true;
        }
        living.setTag(REPLACEMENT, true);
        try {
            living.damage(damage);
        } finally {
            living.removeTag(REPLACEMENT);
        }
        return true;
    }

    private static final ThreadLocal<HurtSound> HURT_SOUND = new ThreadLocal<>();

    private static final class HurtSound {
        final Entity victim;
        @Nullable SoundEvent sound;

        HurtSound(Entity victim) {
            this.victim = victim;
        }
    }

    private static void hurtSound(Entity victim, SoundEvent sound) {
        Pos at = victim.getPosition();
        Sound.Source category = victim instanceof Player ? Sound.Source.PLAYER : Sound.Source.HOSTILE;
        victim.sendPacketToViewers(AdventurePacketConvertor.createSoundPacket(
                Sound.sound(sound, category, 1.0f, voicePitch()), at.x(), at.y(), at.z()));
    }

    // getVoicePitch, both eras
    private static float voicePitch() {
        var r = ThreadLocalRandom.current();
        return (r.nextFloat() - r.nextFloat()) * 0.2f + 1.0f;
    }

    private SoundEvent playerHurtSound(LivingEntity victim, DamageSnapshot snap, SoundEvent fallback) {
        if (!(victim instanceof Player)) return fallback;
        DamageContext ctx = contextFor(snap);
        DamageConfig scoped = ctx.snap().config();
        return FieldValue.resolve(scoped != null ? scoped.playerHurtSound : null, ctx, fallback);
    }

    /** Mirrors Minestom's {@code damage()}: absorption hearts absorb first, then health. */
    private boolean saved(LivingEntity living, DamageSnapshot snap) {
        DeathContext ctx = new DeathContext(living);
        DeathConfig death = effectiveDeath(polyp.profiles().resolve(living, MechanicsKeys.DEATH), ctx);
        return death != null && Boolean.TRUE.equals(death.deathProtection(ctx)) && DeathProtections.save(living, snap, death, ctx);
    }

    private static float absorbed(LivingEntity living, float amount) {
        return living instanceof Player p ? Math.clamp(amount, 0f, p.getAdditionalHearts()) : 0f;
    }

    private static boolean wouldKill(LivingEntity living, float amount) {
        float absorb = living instanceof Player p ? p.getAdditionalHearts() : 0f;
        return amount >= living.getHealth() + absorb;
    }

    // a cancelled fatal still connected: hurt flash to everyone, hurt sound to viewers only (the victim's
    // client predicts its own - see the EntityDamageEvent listener)
    private void hurtEffectsOnly(LivingEntity living, DamageType type, DamageSnapshot snap, float amount, FxContext at) {
        SoundEvent sound = hurtFlash(living, snap, amount).getSound(living);
        if (sound == null) return;
        sound = playerHurtSound(living, snap, sound);
        Sound.Source category = living instanceof Player ? Sound.Source.PLAYER : Sound.Source.HOSTILE;
        at.emit(Recipients.VIEWERS, FxEffect.sound(sound, category, 1.0f, voicePitch()));
    }

    private static Damage hurtFlash(LivingEntity living, DamageSnapshot snap, float amount) {
        Entity source = snap.source();
        Damage damage = new Damage(snap.minecraftType(), source, source, snap.point(), amount);
        living.sendPacketToViewersAndSelf(new DamageEventPacket(
                living.getEntityId(), damage.getType(),
                source == null ? null : source.getEntityId(),
                source == null ? null : source.getEntityId(),
                damage.getSourcePosition()));
        return damage;
    }

    /**
     * Effective invul ticks for a type: per-type override, else the global value, else {@link #DEFAULT_INVUL_TICKS}.
     * A {@code null} type resolves the global value only.
     */
    public int defaultInvulTicks(@Nullable DamageType type) {
        // only constant invul values resolve without a snapshot
        if (type != null) {
            DamageConfig config = config();
            DamageTypeConfig tcfg = config != null ? config.typeConfig(type.key()) : null;
            if (tcfg == null) tcfg = type.defaultConfig();
            Integer v = tcfg.invulTicksConstant();
            if (v != null) return v;
        }
        DamageConfig config = config();
        Integer v = config != null && config.invulTicks != null ? config.invulTicks.constantOrNull() : null;
        return v != null ? v : DEFAULT_INVUL_TICKS;
    }

    /** The standard hit i-frame window (the {@code player_attack} type's invul), used to align other systems' windows. */
    public int defaultInvulTicks() {
        return defaultInvulTicks(registry.get(MeleeDamage.KEY));
    }

    /** Registry of damage types and their handlers. */
    public DamageTypeRegistry registry() { return registry; }

    public EventNode<@NotNull Event> node() { return node; }

    /**
     * Installs reading every config off the profiles, set before or after: a {@code typeConfigs} entry in any scope
     * starts that type's producer. A hit no scope configures is a no-op. {@code extraTypes} registers + enables custom types.
     */
    public static DamageSystem install(Polyp polyp, DamageType... extraTypes) {
        return install(polyp, (DamageConfig) null, extraTypes);
    }

    /** Whether {@code key}'s producer is running: a scoped config naming a disabled type is inert. */
    public boolean producerRunning(Key key) { return registry.isEnabled(key); }

    /** The enabled types run their own tick hooks and listeners, so a teardown has to stop them. */
    @Override public void uninstall() {
        for (Key key : registry.enabledKeys()) registry.disable(key);
        EnvironmentalDamageTicker.instance().unbind(this);
    }

    /** Installs from an explicit config (the modular path): enables its {@code typeConfigs} producers. */
    public static DamageSystem install(Polyp polyp, DamageConfig cfg, DamageType... extraTypes) {
        var system = new DamageSystem(polyp, cfg);
        EnvironmentalDamageTicker.instance().bind(system);
        HurtSuppression.install(system.node);
        polyp.installModule(system);
        for (DamageType type : extraTypes) {
            if (!system.registry.contains(type.key())) system.registry.register(type);
        }
        if (cfg != null) {
            for (Key key : cfg.typeConfigs.keySet()) {
                if (system.registry.contains(key)) system.registry.enable(key);
            }
        }
        for (DamageType type : extraTypes) system.registry.enable(type.key());
        // a scope naming a type starts its producer; enabledTypes keeps it off where another scope says so
        polyp.profiles().validator(MechanicsKeys.DAMAGE, scoped -> {
            for (Key key : scoped.typeConfigs.keySet()) {
                if (system.registry.contains(key)) system.registry.enable(key);
            }
        });
        return system;
    }

    /**
     * Pre-event early-out: while the target's window is active, an attempt that can't beat the stored highwater is
     * dropped before any {@link DamageEvent}. Repeating producers (fire, cactus) use this to avoid event spam.
     */
    public static boolean absorbedByWindow(LivingEntity target, float amount) {
        return isInvulnerableToDamage(target) && amount <= lastDamage(target);
    }

    /** The raw, pre-mitigation "last damage" of the target's current invul window ({@code 0} if none). */
    public static float lastDamage(LivingEntity le) {
        Float v = le.getTag(LAST_DAMAGE);
        return v != null ? v : 0f;
    }

    /** Type of the target's most recent LANDED damage (fresh or overdamage - a replacement overwrites it), or {@code null}. */
    public static @Nullable DamageType lastDamageType(LivingEntity le) {
        return le.getTag(LAST_DAMAGE_TYPE);
    }

    /** Opens (or re-opens) the target's damage-invulnerability window (i-frames) for {@code duration} ticks. */
    public static void setDamageInvulnerable(Entity e, int duration) {
        if (!(e instanceof LivingEntity le) || duration <= 0) return;
        // stamp against the instance-local combat clock so the window is opened and checked on one phase (see TickSystem)
        le.setTag(INVUL_DAMAGE, new TickState(TickSystem.tick(le), duration));
    }

    /** Whether the target is inside its i-frame window. Not fundamental immunity (creative/spectator). */
    public static boolean isInvulnerableToDamage(Entity e) {
        if (!(e instanceof LivingEntity le)) return false;
        TickState s = getDamageInvul(le);
        return s != null && s.isActive(TickSystem.tick(le));
    }

    /** Fundamental immunity - creative/spectator or the {@code setInvulnerable} flag: no damage AND no knockback
     *  (vanilla {@code abilities.isInvulnerable}). Types that harm creative (void) carry {@code bypassImmune}.
     *  Distinct from the i-frame window {@link #isInvulnerableToDamage}. */
    public static boolean isImmune(Entity e) {
        if (e instanceof LivingEntity le && le.isInvulnerable()) return true;
        return e instanceof Player p && (p.getGameMode() == GameMode.CREATIVE || p.getGameMode() == GameMode.SPECTATOR);
    }

    // tags only: a listener must never run under this monitor
    private static boolean claimWindow(LivingEntity living, int ticks, boolean bypassInvul) {
        synchronized (living) {
            if (!bypassInvul && isInvulnerableToDamage(living)) return false;
            if (ticks > 0) setDamageInvulnerable(living, ticks);
            return true;
        }
    }

    /** Ticks left in the target's damage-invulnerability window ({@code 0} if none). */
    public static int remainingDamageInvul(LivingEntity le) {
        TickState s = getDamageInvul(le);
        return s != null ? s.remainingTicks(TickSystem.tick(le)) : 0;
    }

    /** Clears the i-frame window state (the window, its overdamage highwater, its type, and its opening item) as one unit. */
    public static void clearDamageWindow(LivingEntity le) {
        le.removeTag(INVUL_DAMAGE);
        le.removeTag(LAST_DAMAGE);
        le.removeTag(LAST_DAMAGE_TYPE);
        le.removeTag(OPENING_ITEM);
    }

    /**
     * Clears the transient state vanilla starts fresh after death - fire, residual velocity, drowning air, stuck arrows,
     * in-progress item use. Minestom reuses the Player object, so none of it resets on its own.
     *
     * <p>Also the reset seam for a round restart / kit swap / tick-domain move (a timer armed on one clock means nothing
     * on another). Fx are NOT touched - {@link DeathConfig#clearEffects} owns those.
     */
    public static void resetMechanicsState(@NotNull LivingEntity entity) {
        clearDamageWindow(entity); // a respawn inside the killing blow's window would start blocked
        entity.setFireTicks(0);
        entity.setVelocity(Vec.ZERO);
        DrowningDamage.resetAir(entity);
        StuckArrows.clear(entity);
        // vanilla die() calls stopUsingItem; Minestom's kill() leaves the use timer armed, so an eat/drink
        // finishes on the corpse (effects applied, item consumed) and a block survives the death
        if (entity instanceof Player p && p.isUsingItem()) {
            p.refreshActiveHand(false, p.getItemUseHand() == PlayerHand.OFF, false);
            p.clearItemUse();
        }
    }

    private static @Nullable TickState getDamageInvul(LivingEntity le) {
        return le.getTag(INVUL_DAMAGE);
    }
}
