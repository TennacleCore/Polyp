package io.github.term4.polyp.tracking.combat;

import io.github.term4.polyp.MechanicsKeys;
import io.github.term4.polyp.MechanicsProfiles;
import io.github.term4.polyp.api.event.combat.CombatEnterEvent;
import io.github.term4.polyp.api.event.combat.CombatLeaveEvent;
import io.github.term4.polyp.config.FieldValue;
import io.github.term4.polyp.mechanics.damage.DamageSnapshot;
import io.github.term4.polyp.mechanics.damage.types.fall.FallDamage;
import io.github.term4.polyp.mechanics.damage.types.fall.FallDetail;
import io.github.term4.polyp.tracking.Tracker;
import io.github.term4.polyp.tracking.combat.CombatConfig.CombatContext;
import io.github.term4.polyp.util.BlockContact;
import io.github.term4.polyp.util.tick.TickSystem;
import io.github.term4.polyp.world.MechanicsWorld;
import net.kyori.adventure.text.Component;
import net.minestom.server.entity.LivingEntity;
import net.minestom.server.entity.Player;
import net.minestom.server.event.Event;
import net.minestom.server.event.EventDispatcher;
import net.minestom.server.event.EventNode;
import net.minestom.server.event.entity.EntityDeathEvent;
import net.minestom.server.event.player.PlayerRespawnEvent;
import net.minestom.server.event.player.PlayerTickEvent;
import net.minestom.server.instance.block.Block;
import net.minestom.server.tag.Tag;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Every hit the damage system lands, kept per victim until the fight goes quiet: {@link #of} answers who gets a
 * kill, who helped and what the death reads. A decided death (a cancelled {@code FatalDamageEvent} included) stays
 * readable until the victim's next hit or respawn.
 */
public final class CombatTracker implements Tracker {

    private static final Tag<Entries> ENTRIES = Tag.Transient("polyp:combat-log");
    private static final AtomicReference<CombatTracker> CLOCK_HOOK = new AtomicReference<>();

    private static final int COMBAT_TICKS = 300;
    private static final int FORGET_TICKS = 100;
    private static final KillCredit CREDIT = KillCredit.lastHit(100);

    private static final class Entries {
        final List<Hit> hits = new ArrayList<>();
        long enteredAt = -1;
        boolean decided;
    }

    private final MechanicsProfiles profiles;

    public CombatTracker(MechanicsProfiles profiles) {
        this.profiles = profiles;
        // another world's clock: the old ticks mean nothing on it
        if (CLOCK_HOOK.getAndSet(this) == null) TickSystem.onClockChange(e -> {
            if (e instanceof LivingEntity living) CLOCK_HOOK.get().clear(living);
        });
    }

    @Override
    public EventNode<@NotNull Event> node() {
        EventNode<@NotNull Event> node = EventNode.all("polyp:combat-tracker");
        node.addListener(PlayerTickEvent.class, e -> expire(e.getPlayer()));
        node.addListener(EntityDeathEvent.class, e -> { if (e.getEntity() instanceof LivingEntity living) decided(living); });
        node.addListener(PlayerRespawnEvent.class, e -> clear(e.getPlayer()));
        return node;
    }

    /** {@code victim}'s recent hits; an empty log when there are none. */
    public @NotNull CombatLog of(@NotNull LivingEntity victim) {
        expire(victim);
        CombatConfig cfg = config(victim);
        CombatContext ctx = new CombatContext(victim);
        KillCredit credit = cfg != null ? FieldValue.resolve(cfg.killCredit, ctx, CREDIT) : CREDIT;
        DeathMessage message = cfg != null ? FieldValue.resolve(cfg.deathMessage, ctx, DeathMessage.MODERN) : DeathMessage.MODERN;
        long now = TickSystem.tick(victim);
        Entries entries = victim.getTag(ENTRIES);
        if (entries == null) return new CombatLog(victim, List.of(), now, -1, credit, message);
        synchronized (entries) {
            return new CombatLog(victim, entries.hits, now, entries.enteredAt < 0 ? -1 : now - entries.enteredAt, credit, message);
        }
    }

    public boolean inCombat(@NotNull LivingEntity victim) { return of(victim).inCombat(); }

    /**
     * Logs a hit the damage system didn't deal, before its damage. {@code fatal}: it kills, so it starts no combat.
     */
    public void record(@NotNull DamageSnapshot snap, float amount, boolean fatal) {
        if (!(snap.target() instanceof LivingEntity victim) || victim.getInstance() == null) return;
        expire(victim);
        float fallen = snap.detail() instanceof FallDetail fall ? fall.distance() : FallDamage.fallDistance(victim);
        Hit hit = new Hit(snap, amount, TickSystem.tick(victim), fallen, climbing(victim));
        Entries entries = victim.updateAndGetTag(ENTRIES, held -> held != null ? held : new Entries());
        boolean entered = false;
        synchronized (entries) {
            if (entries.decided) {
                entries.hits.clear();
                entries.decided = false;
            }
            entries.hits.add(hit);
            if (!fatal && entries.enteredAt < 0 && hit.attacker() != null) {
                entries.enteredAt = hit.tick();
                entered = true;
            }
        }
        if (entered && victim instanceof Player p) EventDispatcher.call(new CombatEnterEvent(p, hit.attacker()));
    }

    /** Forgets {@code victim}'s hits: for a game that respawns players without Minestom's respawn. */
    public void clear(@NotNull LivingEntity victim) {
        Entries entries = victim.getTag(ENTRIES);
        if (entries == null) return;
        victim.removeTag(ENTRIES);
        leave(victim, entries, false);
    }

    /** {@code victim} died, or a game took the death over: combat ends, the log stays until the next hit. */
    public void decided(@NotNull LivingEntity victim) {
        Entries entries = victim.getTag(ENTRIES);
        if (entries == null) return;
        synchronized (entries) { entries.decided = true; }
        leave(victim, entries, true);
    }

    /** The configured line for {@code victim}'s death, or {@code fallback} when the profile names none. */
    public @Nullable Component deathMessage(@NotNull LivingEntity victim, @Nullable Component fallback) {
        CombatConfig cfg = config(victim);
        return cfg != null && cfg.deathMessage != null ? of(victim).deathMessage() : fallback;
    }

    private void expire(LivingEntity victim) {
        Entries entries = victim.getTag(ENTRIES);
        if (entries == null || victim.getInstance() == null) return;
        CombatConfig cfg = config(victim);
        CombatContext ctx = new CombatContext(victim);
        synchronized (entries) {
            int keep = entries.enteredAt >= 0
                    ? cfg != null ? FieldValue.resolve(cfg.combatTicks, ctx, COMBAT_TICKS) : COMBAT_TICKS
                    : cfg != null ? FieldValue.resolve(cfg.forgetTicks, ctx, FORGET_TICKS) : FORGET_TICKS;
            if (!entries.hits.isEmpty() && TickSystem.tick(victim) - entries.hits.getLast().tick() <= keep) return;
        }
        clear(victim);
    }

    private static void leave(LivingEntity victim, Entries entries, boolean died) {
        long ticks;
        synchronized (entries) {
            if (entries.enteredAt < 0) return;
            ticks = TickSystem.tick(victim) - entries.enteredAt;
            entries.enteredAt = -1;
        }
        if (victim instanceof Player p) EventDispatcher.call(new CombatLeaveEvent(p, Math.max(0, ticks), died));
    }

    private @Nullable CombatConfig config(LivingEntity victim) { return profiles.resolve(victim, MechanicsKeys.COMBAT); }

    private static @Nullable String climbing(LivingEntity victim) {
        if (!BlockContact.climbing(victim)) return BlockContact.inWater(victim) ? "water" : null;
        Block block = MechanicsWorld.of(victim).getBlock(victim.getPosition(), Block.Getter.Condition.TYPE);
        String id = block.key().value();
        return switch (id) {
            case "ladder", "scaffolding" -> id;
            case "vine" -> "vines";
            case "weeping_vines", "weeping_vines_plant" -> "weeping_vines";
            case "twisting_vines", "twisting_vines_plant" -> "twisting_vines";
            default -> id.endsWith("_trapdoor") ? "ladder" : "other_climbable";
        };
    }
}
