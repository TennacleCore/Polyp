package io.github.term4.polyp.mechanics.attack;

import io.github.term4.polyp.MechanicsKeys;
import io.github.term4.polyp.Polyp;
import io.github.term4.polyp.util.tick.TickSystem;
import io.github.term4.polyp.world.MechanicsWorld;
import io.github.term4.polyp.world.WorldPolicy;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.entity.Entity;
import net.minestom.server.entity.Player;
import net.minestom.server.entity.PlayerHand;
import net.minestom.server.event.Event;
import net.minestom.server.event.EventNode;
import net.minestom.server.event.entity.EntityAttackEvent;
import net.minestom.server.event.player.PlayerBlockInteractEvent;
import net.minestom.server.event.player.PlayerEntityInteractEvent;
import net.minestom.server.event.player.PlayerHandAnimationEvent;
import net.minestom.server.event.player.PlayerStartDiggingEvent;
import net.minestom.server.event.player.PlayerUseItemEvent;
import net.minestom.server.tag.Tag;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Swing strikes ({@link AttackConfig#swingStrikes}): a left click that reaches the server while the entity exists
 * hits it through the attack pipeline, though the client never had its id. The ray is the server's look, which is
 * the previous tick's: the client sends its look after the swing. A click before the entity exists is not kept.
 */
public final class SwingStrikes {

    private static final AtomicBoolean INSTALLED = new AtomicBoolean();
    private static final Tag<Long> USE_TICK = Tag.Transient("polyp:strike-use");
    private static final Tag<Long> ATTACK_TICK = Tag.Transient("polyp:strike-attack");

    private SwingStrikes() {}

    public static void install(Polyp polyp) {
        if (!INSTALLED.compareAndSet(false, true)) return;
        EventNode<@NotNull Event> node = EventNode.all("polyp:swing-strikes");
        node.addListener(PlayerBlockInteractEvent.class, e -> used(polyp, e.getPlayer()));
        node.addListener(PlayerUseItemEvent.class, e -> used(polyp, e.getPlayer()));
        node.addListener(PlayerEntityInteractEvent.class, e -> used(polyp, e.getPlayer()));
        // a modern client sends its attack, then its swing; an attack handled on arrival leaves the swing to the tick
        node.addListener(EntityAttackEvent.class, e -> {
            if (e.getEntity() instanceof Player p && configFor(polyp, p) != null) p.setTag(ATTACK_TICK, TickSystem.tick(p));
        });
        node.addListener(PlayerHandAnimationEvent.class, e -> {
            if (e.getHand() != PlayerHand.MAIN) return;
            Player p = e.getPlayer();
            SwingStrikeConfig cfg = configFor(polyp, p);
            if (cfg == null) return;
            long now = TickSystem.tick(p);
            Long use = p.getTag(USE_TICK);
            if (cfg.ownSwing() && use != null && now - use <= 1) {
                p.removeTag(USE_TICK);
                return;
            }
            Long attack = p.getTag(ATTACK_TICK);
            if (attack != null && now - attack <= 1) {
                p.removeTag(ATTACK_TICK);
                return;
            }
            strike(polyp, p, cfg);
        });
        node.addListener(PlayerStartDiggingEvent.class, e -> {
            SwingStrikeConfig cfg = configFor(polyp, e.getPlayer());
            if (cfg != null && cfg.digStarts()) strike(polyp, e.getPlayer(), cfg);
        });
        polyp.install(node);
    }

    private static void used(Polyp polyp, Player p) {
        if (configFor(polyp, p) != null) p.setTag(USE_TICK, TickSystem.tick(p));
    }

    private static @Nullable SwingStrikeConfig configFor(Polyp polyp, Player p) {
        AttackConfig cfg = polyp.profiles().resolve(p, MechanicsKeys.ATTACK);
        if (cfg == null) {
            AttackSystem sys = polyp.module(AttackSystem.class);
            cfg = sys != null ? sys.config() : null;
        }
        return cfg != null ? cfg.swingStrikes : null;
    }

    private static void strike(Polyp polyp, Player p, SwingStrikeConfig cfg) {
        AttackSystem attack = polyp.module(AttackSystem.class);
        if (attack == null || p.getInstance() == null) return;
        Pos from = p.getPosition();
        Entity best = null;
        double bestDist = Double.MAX_VALUE;
        for (Entity e : MechanicsWorld.of(p).nearbyEntities(from, cfg.reach() + 3)) {
            if (e == p || e.isRemoved() || !cfg.targets().contains(e.getEntityType()) || !WorldPolicy.canAffect(p, e)) continue;
            double dist = AttackLog.pickReach(p, e, polyp.clientInfo(), cfg.reach(), from);
            if (dist >= 0 && dist < bestDist) {
                best = e;
                bestDist = dist;
            }
        }
        if (best != null) attack.apply(new AttackSnapshot(p, best, null, from));
    }
}
