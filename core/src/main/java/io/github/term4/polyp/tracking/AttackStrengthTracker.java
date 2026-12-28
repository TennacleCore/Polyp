package io.github.term4.polyp.tracking;

import io.github.term4.polyp.mechanics.attribute.Attribute;
import io.github.term4.polyp.mechanics.attribute.AttributeSystem;
import io.github.term4.polyp.platform.player.PlayListeners;
import io.github.term4.polyp.util.tick.TickSystem;
import net.minestom.server.component.DataComponents;
import net.minestom.server.entity.Entity;
import net.minestom.server.entity.LivingEntity;
import net.minestom.server.entity.Player;
import net.minestom.server.event.EventFilter;
import net.minestom.server.event.EventNode;
import net.minestom.server.event.player.PlayerTickEvent;
import net.minestom.server.event.trait.PlayerEvent;
import net.minestom.server.item.ItemStack;
import net.minestom.server.item.Material;
import net.minestom.server.listener.AnimationListener;
import net.minestom.server.listener.PlayerActionListener;
import net.minestom.server.network.packet.client.play.ClientPlayerActionPacket;
import net.minestom.server.network.packet.client.play.ClientPunchPacket;
import net.minestom.server.tag.Tag;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.concurrent.atomic.AtomicBoolean;

/** The modern attack charge: ticks since the last swing, attack, held-item change or drop, over the attack delay. */
public final class AttackStrengthTracker implements Tracker {

    private static final Tag<Long> RESET = Tag.Transient("polyp:attack-strength-reset");
    private static final Tag<Material> HELD = Tag.Transient("polyp:attack-strength-held");
    private static final AtomicBoolean INSTALLED = new AtomicBoolean();

    public AttackStrengthTracker() {
        if (INSTALLED.compareAndSet(false, true)) {
            TickSystem.onClockChange(e -> e.removeTag(RESET));
            PlayListeners.wrap(ClientPunchPacket.class, AnimationListener::punchListener, (packet, player, next) -> {
                next.accept(packet, player);
                reset(player);
            });
            PlayListeners.wrap(ClientPlayerActionPacket.class, PlayerActionListener::playerActionListener, (packet, player, next) -> {
                next.accept(packet, player);
                if (packet.status() == ClientPlayerActionPacket.Status.DROP_ITEM
                        || packet.status() == ClientPlayerActionPacket.Status.DROP_ITEM_STACK) reset(player);
            });
        }
    }

    @Override
    public EventNode<@NotNull PlayerEvent> node() {
        EventNode<@NotNull PlayerEvent> node = EventNode.type("polyp:attack-strength", EventFilter.PLAYER);
        // vanilla compares in the player's tick, after that tick's count: a change reads one tick less than a swing
        node.addListener(PlayerTickEvent.class, e -> {
            Player p = e.getPlayer();
            Material held = p.getItemInMainHand().material();
            Material last = p.getTag(HELD);
            if (last != held) {
                p.setTag(HELD, held);
                if (last != null) p.setTag(RESET, TickSystem.tick(p) + 1);
            }
        });
        return node;
    }

    public static void reset(Entity entity) {
        entity.setTag(RESET, TickSystem.tick(entity));
    }

    /** Vanilla's {@code getAttackStrengthScale(0.5)}; 1 with no reset seen. */
    public static float strength(Entity entity, @Nullable AttributeSystem attributes) {
        Long reset = entity.getTag(RESET);
        if (reset == null || !(entity instanceof LivingEntity living)) return 1f;
        return Math.clamp((ticksSince(entity, reset) + 0.5F) / delay(living, attributes), 0f, 1f);
    }

    /** Vanilla's {@code cannotAttackWithItem}: under the item's {@code minimum_attack_charge}, {@code tolerance} ticks early. */
    public static boolean belowMinimum(Entity entity, ItemStack item, int tolerance, @Nullable AttributeSystem attributes) {
        float required = item.get(DataComponents.MINIMUM_ATTACK_CHARGE, 0f);
        Long reset = entity.getTag(RESET);
        if (required <= 0f || reset == null || !(entity instanceof LivingEntity living)) return false;
        return (ticksSince(entity, reset) + tolerance) / delay(living, attributes) < required;
    }

    private static long ticksSince(Entity entity, long reset) {
        return Math.max(0, TickSystem.tick(entity) - reset);
    }

    private static float delay(LivingEntity living, @Nullable AttributeSystem attributes) {
        double speed = living.getAttributeValue(net.minestom.server.entity.attribute.Attribute.ATTACK_SPEED);
        if (attributes != null) speed = attributes.context(living, null).value(Attribute.ATTACK_SPEED, speed);
        return (float) (1.0 / speed * 20.0);
    }
}
