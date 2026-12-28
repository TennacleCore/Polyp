package io.github.term4.polyp.mechanics.attack;

import net.minestom.server.item.Material;
import net.minestom.server.event.item.PlayerCancelItemUseEvent;
import io.github.term4.polyp.util.tick.TickPhase;
import net.minestom.server.entity.Player;
import net.minestom.server.component.DataComponents;
import net.minestom.server.event.player.PlayerUseItemEvent;
import net.minestom.server.event.player.PlayerStabEvent;
import io.github.term4.polyp.tracking.AttackStrengthTracker;
import io.github.term4.polyp.entity.Corpses;
import io.github.term4.polyp.MechanicsKeys;
import io.github.term4.polyp.MechanicsProfiles;
import io.github.term4.polyp.Polyp;
import io.github.term4.polyp.ScopedSystem;
import io.github.term4.polyp.Services;
import io.github.term4.polyp.api.event.attack.AttackAppliedEvent;
import io.github.term4.polyp.api.event.attack.AttackEvent;
import io.github.term4.polyp.api.event.attack.PreAttackEvent;
import io.github.term4.polyp.util.tick.TickScaler;
import io.github.term4.polyp.util.tick.TickSystem;
import net.kyori.adventure.key.Key;
import net.minestom.server.collision.BoundingBox;
import net.minestom.server.coordinate.Pos;
import io.github.term4.polyp.util.geometry.Sightline;
import io.github.term4.polyp.world.MechanicsWorld;
import net.minestom.server.coordinate.Point;
import net.minestom.server.entity.Entity;
import net.minestom.server.entity.LivingEntity;
import net.minestom.server.entity.attribute.Attribute;
import net.minestom.server.event.Event;
import net.minestom.server.event.EventDispatcher;
import net.minestom.server.event.EventNode;
import net.minestom.server.event.ListenerHandle;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;


/**
 * Attack pipeline: {@link HitDetection} turns raw input into snapshots, then the system fires the {@link AttackEvent}
 * API and runs the configured ruleset. No invul window or hit buffering of its own - every hit is processed and the
 * damage/knockback systems gate themselves. Preset behaviors (e.g. Mmc18's hit queue) live in custom rulesets/detections.
 */
public final class AttackSystem extends ScopedSystem<AttackConfig> {

    /** This system's identity for per-module TPS scaling (its {@code referenceTps} feel-baseline). */
    public static final Key KEY = Key.key("polyp:attack");

    private final MechanicsProfiles profiles;
    private final Services services;
    private final EventNode<@NotNull Event> node;

    // Pre/Applied fire only when listened to; main always fires
    private static final ListenerHandle<PreAttackEvent> PRE_ATTACK = EventDispatcher.getHandle(PreAttackEvent.class);
    private static final ListenerHandle<AttackAppliedEvent> ATTACK_APPLIED = EventDispatcher.getHandle(AttackAppliedEvent.class);


    /**
     * @param detection how hits are detected; none given installs {@link HitDetection#PACKET}. Always live - {@code enabled}
     *                  gates per hit, so a disabled install config can be switched live by assigning an enabled profile.
     */
    public AttackSystem(Polyp polyp, AttackConfig config, HitDetection... detection) {
        super(polyp, MechanicsKeys.ATTACK, config);
        this.profiles = polyp.profiles();
        this.services = polyp.services();
        this.node = EventNode.all("polyp:attack");

        if (detection.length == 0) detection = new HitDetection[]{HitDetection.PACKET};
        for (HitDetection d : detection) d.install(node, this::apply);
        node.addListener(PlayerStabEvent.class, e -> {
            if (e.getItemStack().has(DataComponents.PIERCING_WEAPON)) {
                AttackEvent.AttackRule rule = spearRule(e.getPlayer());
                if (rule != null) rule.processStab(e.getPlayer());
            }
        });
        node.addListener(PlayerUseItemEvent.class, e -> {
            if (e.getItemStack().material() == Material.TRIDENT) {
                RiptideConfig riptide = riptide(e.getPlayer());
                if (riptide != null) Riptide.onUse(e, riptide);
                return;
            }
            if (!e.getItemStack().has(DataComponents.KINETIC_WEAPON)) return;
            AttackEvent.AttackRule rule = spearRule(e.getPlayer());
            if (rule != null) rule.startKinetic(e);
        });
        node.addListener(PlayerCancelItemUseEvent.class, e -> {
            if (e.getItemStack().material() != Material.TRIDENT) return;
            RiptideConfig riptide = riptide(e.getPlayer());
            if (riptide != null) Riptide.onRelease(e, riptide, services);
        });
        Corpses.install();
        if (KINETIC_HOOK.compareAndSet(false, true)) {
            TickSystem.register(TickPhase.DEFAULT, ctx -> {
                AttackSystem live = polyp.module(AttackSystem.class);
                if (live == null) return;
                for (Player p : ctx.world().players()) {
                    if (!ctx.owns(p)) continue;
                    if (Riptide.spinning(p)) Riptide.tick(p, live);
                    if (!p.isUsingItem() || p.getItemUseHand() == null) continue;
                    if (!p.getItemInHand(p.getItemUseHand()).has(DataComponents.KINETIC_WEAPON)) continue;
                    AttackEvent.AttackRule rule = live.spearRule(p);
                    if (rule != null) rule.kineticTick(p);
                }
            });
        }
    }

    private static final java.util.concurrent.atomic.AtomicBoolean KINETIC_HOOK = new java.util.concurrent.atomic.AtomicBoolean();

    /** The attacker's ruleset when its scope turns {@code weaponUses} on. */
    private AttackEvent.@Nullable AttackRule spearRule(Player player) {
        var resolved = resolvedFor(player);
        if (resolved == null || !resolved.enabled() || !resolved.weaponUses() || resolved.ruleset() == null) return null;
        return resolved.ruleset().create(services);
    }

    private @Nullable RiptideConfig riptide(Player player) {
        var resolved = resolvedFor(player);
        return resolved != null && resolved.enabled() ? resolved.riptide() : null;
    }

    private AttackConfigResolver.@Nullable ResolvedAttackConfig resolvedFor(Player player) {
        AttackConfig scoped = profiles.resolve(player, MechanicsKeys.ATTACK);
        AttackConfig effective = scoped != null ? scoped : config;
        if (effective == null) return null;
        AttackSnapshot snap = new AttackSnapshot(player, null, effective);
        return AttackConfigResolver.resolve(effective, AttackConfigResolver.AttackContext.of(snap, services));
    }

    // vanilla's cannotAttackWithItem(item, 5): five ticks of slack on the minimum charge
    private static final int CHARGE_TOLERANCE = 5;

    /**
     * Feeds a detected hit through the pipeline: config chain (snapshot -> attacker scope -> install) -> {@link AttackEvent}
     * -> ruleset. Public so custom hit detection submits hits exactly like the built-in packet detection.
     */
    public void apply(AttackSnapshot snap) {
        if (PRE_ATTACK.hasListener()) {
            PreAttackEvent pre = new PreAttackEvent(snap, services);
            EventDispatcher.call(pre);
            if (pre.isCancelled()) return;
            snap = pre.finalSnap();
        }
        // none = inert, empty = vanilla floor
        AttackConfig effective = snap.config();
        if (effective == null) {
            AttackConfig scoped = profiles.resolve(snap.attacker(), MechanicsKeys.ATTACK);
            effective = scoped != null ? scoped : config;
        }
        if (effective == null) return;
        if (snap.config() == null) snap = snap.withConfig(effective);

        AttackEvent api = new AttackEvent(snap, services);
        if (!withinReach(snap, api.resolvedConfig().reachPadding())) return;
        if (api.resolvedConfig().legacySightGate() && !withinSight(snap)) return;
        if (deadTooLong(snap.attacker(), api.resolvedConfig().deadHitTicks())) return;
        if (api.resolvedConfig().charge()) {
            if (AttackStrengthTracker.belowMinimum(snap.attacker(), api.item(), CHARGE_TOLERANCE, services.attributes())) return;
            api.strength(AttackStrengthTracker.strength(snap.attacker(), services.attributes()));
        }
        EventDispatcher.call(api);
        // enabled read live: a listener can swap in an enabled config to let the hit through
        if (api.isCancelled() || !api.process() || !api.resolvedConfig().enabled()) return;
        AttackStrengthTracker.reset(snap.attacker());

        AttackEvent.AttackRule proc = api.processor() != null
                ? api.processor().create(services)
                : api.resolvedConfig().ruleset().create(services);
        proc.processAttack(api);

        if (ATTACK_APPLIED.hasListener()) EventDispatcher.call(new AttackAppliedEvent(api.finalSnap(), services));
    }

    /** Installs inert (no install-level config): a detected hit with no scoped or snapshot config is dropped. Pass an empty config to process at the vanilla floor. */
    // vanilla's server gate: 1.8 takes 6 blocks center to center, modern range + 3 from the eye to the box
    private static boolean withinReach(AttackSnapshot snap, @Nullable Double padding) {
        if (padding == null || padding < 0 || snap.target() == null || !(snap.attacker() instanceof LivingEntity p)) return true;
        double max = p.getAttributeValue(Attribute.ENTITY_INTERACTION_RANGE) + padding;
        return eyeToBoxSquared(p, snap.target()) < max * max;
    }

    // 1.8 EntityLiving.hasLineOfSight: a block ray between the two eyes; Entity.h is the squared feet distance
    private static boolean withinSight(AttackSnapshot snap) {
        if (snap.target() == null || !(snap.attacker() instanceof LivingEntity p)) return true;
        Entity target = snap.target();
        Point eye = p.getPosition().add(0, p.getEyeHeight(), 0);
        Point theirs = target.getPosition().add(0, target.getEyeHeight(), 0);
        double max = Sightline.blocked(MechanicsWorld.of(p), eye, theirs) ? 9.0 : 36.0;
        return p.getPosition().distanceSquared(target.getPosition()) < max;
    }

    // the death unseen or on another clock: past the window
    private static boolean deadTooLong(@Nullable Entity attacker, @Nullable Integer ticks) {
        if (ticks == null || ticks < 0 || !(attacker instanceof LivingEntity living) || !living.isDead()) return false;
        Long diedAt = Corpses.diedAt(living);
        return diedAt == null || TickSystem.tick(living) - diedAt >= TickScaler.duration(living, ticks, KEY);
    }

    private static double eyeToBoxSquared(LivingEntity from, Entity to) {
        Pos eye = from.getPosition().add(0, from.getEyeHeight(), 0);
        Pos at = to.getPosition();
        BoundingBox box = to.getBoundingBox();
        double dx = eye.x() - Math.clamp(eye.x(), at.x() + box.minX(), at.x() + box.maxX());
        double dy = eye.y() - Math.clamp(eye.y(), at.y() + box.minY(), at.y() + box.maxY());
        double dz = eye.z() - Math.clamp(eye.z(), at.z() + box.minZ(), at.z() + box.maxZ());
        return dx * dx + dy * dy + dz * dz;
    }

    public static AttackSystem install(Polyp polyp, HitDetection... detection) {
        return install(polyp, (AttackConfig) null, detection);
    }

    /** Installs the system. {@code detection} as in {@link #AttackSystem(Polyp, AttackConfig, HitDetection...)}. */
    public static AttackSystem install(Polyp polyp, AttackConfig config, HitDetection... detection) {
        return polyp.installModule(new AttackSystem(polyp, config, detection));
    }

    /** This system's listener node ({@code polyp:attack}); detection listeners mount here. */
    public EventNode<@NotNull Event> node() { return node; }
}
