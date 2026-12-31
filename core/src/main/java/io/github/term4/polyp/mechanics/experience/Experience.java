package io.github.term4.polyp.mechanics.experience;

import io.github.term4.polyp.MechanicsKeys;
import io.github.term4.polyp.Polyp;
import io.github.term4.polyp.config.FieldValue;
import io.github.term4.polyp.entity.ExperienceOrbEntity;
import io.github.term4.polyp.fx.Fx;
import io.github.term4.polyp.fx.FxContext;
import io.github.term4.polyp.mechanics.attribute.AttributeSystem;
import io.github.term4.polyp.mechanics.durability.DurabilitySystem;
import io.github.term4.polyp.mechanics.experience.ExperienceConfig.ExperienceContext;
import io.github.term4.polyp.world.WorldPolicy;
import net.minestom.server.component.DataComponents;
import net.minestom.server.entity.EquipmentSlot;
import net.minestom.server.entity.ExperienceOrb;
import net.minestom.server.entity.Player;
import net.minestom.server.event.Event;
import net.minestom.server.event.EventNode;
import net.minestom.server.event.item.PickupExperienceEvent;
import net.minestom.server.item.ItemStack;
import net.minestom.server.item.enchant.Enchantment;
import net.minestom.server.network.packet.server.play.CollectItemPacket;
import net.minestom.server.registry.RegistryKey;
import net.minestom.server.tag.Tag;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

/** Orb pickup as vanilla's {@code playerTouch}: Mending first, the rest to the player's bar. */
public final class Experience {

    private static final Tag<Long> LAST_PICKUP = Tag.Transient("polyp:xp.last_pickup");
    private static final Tag<Long> LAST_LEVEL_SOUND = Tag.Transient("polyp:xp.level_sound");

    private Experience() {}

    public static void install(Polyp polyp) {
        EventNode<@NotNull Event> node = EventNode.all("polyp:experience");
        node.addListener(PickupExperienceEvent.class, Experience::pickup);
        polyp.install(node);
    }

    private static void pickup(PickupExperienceEvent event) {
        Player player = event.getPlayer();
        ExperienceConfig cfg = config(player);
        if (cfg == null) return;
        ExperienceOrb orb = event.getExperienceOrb();
        if (!WorldPolicy.canAffect(player, orb)) { // Minestom's pickup scan is instance-wide
            event.setCancelled(true);
            return;
        }
        ExperienceContext ctx = new ExperienceContext(player, player.getLevel());
        long now = player.getAliveTicks();
        Long last = player.getTag(LAST_PICKUP);
        if (last != null && now - last < FieldValue.resolve(cfg.pickupInterval, ctx, 2)) {
            event.setCancelled(true);
            return;
        }
        player.setTag(LAST_PICKUP, now);
        player.sendPacketToViewersAndSelf(new CollectItemPacket(orb.getEntityId(), player.getEntityId(), 1));
        Fx.play(Polyp.getInstance().services(), Fx.XP_PICKUP, FxContext.of(player));
        int left = repair(player, orb.getExperienceCount());
        if (left > 0 && FieldValue.resolve(cfg.gains, ctx, true)) give(player, left);
        if (orb instanceof ExperienceOrbEntity merged && merged.take()) event.setCancelled(true);
    }

    // ExperienceOrb.repairPlayerItems: a random damaged repairer, again with what the repair left
    private static int repair(Player player, int xp) {
        AttributeSystem attrs = Polyp.getInstance().services().attributes();
        DurabilitySystem durability = Polyp.getInstance().services().durability();
        if (attrs == null || durability == null) return xp;
        record Pick(EquipmentSlot slot, ItemStack item, XpRepair repair, int level) {}
        List<Pick> picks = new ArrayList<>();
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            ItemStack item = player.getEquipment(slot);
            Integer damage = item.get(DataComponents.DAMAGE);
            if (damage == null || damage <= 0) continue;
            var enchants = item.get(DataComponents.ENCHANTMENTS);
            if (enchants == null) continue;
            for (Map.Entry<RegistryKey<Enchantment>, Integer> e : enchants.enchantments().entrySet()) {
                if (attrs.itemSourceFor(player, e.getKey().key()) instanceof XpRepair r && e.getValue() > 0) {
                    picks.add(new Pick(slot, item, r, e.getValue()));
                }
            }
        }
        if (picks.isEmpty()) return xp;
        Pick pick = picks.get(ThreadLocalRandom.current().nextInt(picks.size()));
        int bought = Math.max(0, pick.repair().durability(xp, pick.level()));
        int repaired = durability.repair(player, pick.slot(), bought);
        if (bought > 0 && repaired == 0) return xp; // refused: the bar takes it
        if (repaired <= 0) return 0;
        int left = xp - repaired * xp / bought;
        return left > 0 ? repair(player, left) : 0;
    }

    /** {@code giveExperiencePoints}: fills the bar, levelling up through the scope's curve. */
    public static void give(@NotNull Player player, int points) {
        ExperienceConfig cfg = config(player);
        float progress = player.getExp() + (float) points / toNext(cfg, player);
        while (progress >= 1.0f) {
            progress = (progress - 1.0f) * toNext(cfg, player);
            player.setLevel(player.getLevel() + 1);
            levelSound(player);
            progress /= toNext(cfg, player);
        }
        player.setExp(Math.max(0f, progress));
    }

    private static int toNext(@Nullable ExperienceConfig cfg, Player player) {
        int level = player.getLevel();
        int vanilla = level >= 30 ? 112 + (level - 30) * 9 : level >= 15 ? 37 + (level - 15) * 5 : 7 + level * 2;
        if (cfg == null) return vanilla;
        return Math.max(1, FieldValue.resolve(cfg.toNextLevel, new ExperienceContext(player, level), vanilla));
    }

    // every fifth level, at most once per 100 ticks
    private static void levelSound(Player player) {
        int level = player.getLevel();
        long now = player.getAliveTicks();
        Long last = player.getTag(LAST_LEVEL_SOUND);
        if (level % 5 != 0 || (last != null && now - last <= 100)) return;
        player.setTag(LAST_LEVEL_SOUND, now);
        Fx.play(Polyp.getInstance().services(), Fx.LEVEL_UP, FxContext.of(player).withDetail(level));
    }

    private static @Nullable ExperienceConfig config(Player p) {
        Polyp polyp = Polyp.getInstance();
        return polyp.isInitialized() ? polyp.profiles().resolve(p, MechanicsKeys.EXPERIENCE) : null;
    }
}
