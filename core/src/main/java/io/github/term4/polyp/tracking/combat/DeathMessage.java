package io.github.term4.polyp.tracking.combat;

import io.github.term4.polyp.config.FieldFns;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.minestom.server.MinecraftServer;
import net.minestom.server.component.DataComponents;
import net.minestom.server.entity.Entity;
import net.minestom.server.entity.LivingEntity;
import net.minestom.server.entity.Player;
import net.minestom.server.entity.damage.DamageType;
import net.minestom.server.entity.damage.DamageTypeTags;
import net.minestom.server.item.ItemStack;
import net.minestom.server.registry.TagKey;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Set;

/** The line a death to a log's last hit reads, in the client's own language; null is no message. */
@FunctionalInterface
public interface DeathMessage {

    @Nullable Component of(@NotNull CombatLog log);

    DeathMessage MODERN = new Vanilla(false);
    DeathMessage LEGACY = new Vanilla(true);

    static void registerFactories() {
        FieldFns.register(DeathMessage.class, "modern", "26's death messages", args -> MODERN);
        FieldFns.register(DeathMessage.class, "legacy", "1.8's death messages", args -> LEGACY);
    }

    /** {@code CombatTracker.getDeathMessage}, both eras'. */
    record Vanilla(boolean legacy) implements DeathMessage {

        // the client's lang file has no other
        private static final Set<String> LEGACY_ESCAPES = Set.of("inFire", "onFire", "lava", "drown", "cactus", "explosion");
        private static final Set<String> LEGACY_ITEMS = Set.of("player", "arrow", "fireball", "thrown", "indirectMagic");
        private static final Set<String> LEGACY_CLIMBS = Set.of("ladder", "vines", "water");
        private static final String BED_BUG = "MCPE-28723";

        @Override
        public Component of(@NotNull CombatLog log) {
            Component victim = name(log.victim());
            Hit blow = log.lastHit();
            if (blow == null) return Component.translatable("death.attack.generic", victim);
            DamageType type = type(blow);
            if (legacy ? "fall".equals(type.messageId()) : "fall_variants".equals(type.deathMessageType())) {
                Hit knockOff = knockOff(log);
                if (knockOff != null) return fall(victim, blow, knockOff);
            }
            if ("intentional_game_design".equals(type.deathMessageType())) return bedBug(victim, type);
            return attack(log, victim, blow, "death.attack." + type.messageId(), type.messageId());
        }

        private Component attack(CombatLog log, Component victim, Hit blow, String key, String id) {
            Entity by = blow.snapshot().source();
            if (by == null && blow.snapshot().detail() instanceof Entity direct) by = direct; // a dispenser's arrow
            if (by == null) {
                LivingEntity fought = log.killer();
                return fought != null && (!legacy || LEGACY_ESCAPES.contains(id))
                        ? Component.translatable(key + ".player", victim, name(fought)) : Component.translatable(key, victim);
            }
            Component item = !legacy || LEGACY_ITEMS.contains(id) ? namedItem(by) : null;
            return item != null ? Component.translatable(key + ".item", victim, name(by), item)
                    : Component.translatable(key, victim, name(by));
        }

        private Component fall(Component victim, Hit blow, Hit knockOff) {
            if (falls(knockOff)) {
                String from = knockOff.climbing();
                return Component.translatable("death.fell.accident."
                        + (from == null || legacy && !LEGACY_CLIMBS.contains(from) ? "generic" : from), victim);
            }
            Entity pusher = knockOff.snapshot().source(), finisher = blow.snapshot().source();
            if (pusher != null && pusher != finisher) return fell("death.fell.assist", victim, pusher);
            return finisher != null ? fell("death.fell.finish", victim, finisher) : Component.translatable("death.fell.killer", victim);
        }

        private static Component fell(String key, Component victim, Entity by) {
            Component item = namedItem(by);
            return item != null ? Component.translatable(key + ".item", victim, name(by), item) : Component.translatable(key, victim, name(by));
        }

        /** {@code getMostSignificantFall}: what came before the worst fall, else the worst hit taken on a climb or in water. */
        private @Nullable Hit knockOff(CombatLog log) {
            Hit before = null, climbed = null, previous = null;
            float worst = 0;
            for (Hit hit : log.hits()) {
                // 1.8 weighs a fall by its damage, 26 by its distance
                float depth = legacy ? hit.amount() : isVoid(hit) ? Float.MAX_VALUE : hit.fallDistance();
                if (falls(hit) && depth > worst) {
                    before = previous != null ? previous : hit;
                    worst = depth;
                }
                if (hit.climbing() != null && (climbed == null || hit.amount() > climbed.amount())) climbed = hit;
                previous = hit;
            }
            if (worst > 5) return before;
            // 1.8 never updates the damage it compares here, so it never picks one
            return !legacy && climbed != null && climbed.amount() > 5 ? climbed : null;
        }

        private boolean falls(Hit hit) {
            if (isVoid(hit)) return true;
            return legacy ? "fall".equals(type(hit).messageId()) : tagged(hit, DamageTypeTags.IS_FALL);
        }

        private static boolean isVoid(Hit hit) { return tagged(hit, DamageTypeTags.ALWAYS_MOST_SIGNIFICANT_FALL); }

        private static boolean tagged(Hit hit, TagKey<DamageType> key) {
            var tag = MinecraftServer.getRegistries().damageType().getTag(key);
            return tag != null && tag.contains(hit.snapshot().minecraftType());
        }

        private static DamageType type(Hit hit) {
            return MinecraftServer.getDamageTypeRegistry().get(hit.snapshot().minecraftType());
        }

        private static Component bedBug(Component victim, DamageType type) {
            String key = "death.attack." + type.messageId();
            Component link = Component.text("[").append(Component.translatable(key + ".link")).append(Component.text("]"))
                    .clickEvent(ClickEvent.openUrl("https://bugs.mojang.com/browse/" + BED_BUG))
                    .hoverEvent(HoverEvent.showText(Component.text(BED_BUG)));
            return Component.translatable(key + ".message", victim, link);
        }

        private static @Nullable Component namedItem(Entity by) {
            if (!(by instanceof LivingEntity living)) return null;
            ItemStack held = living.getItemInMainHand();
            Component name = held.get(DataComponents.CUSTOM_NAME);
            return name == null ? null : Component.text("[").append(name).append(Component.text("]")).hoverEvent(held);
        }

        private static Component name(Entity entity) {
            if (entity instanceof Player player) return player.getDisplayName() != null ? player.getDisplayName() : player.getName();
            Component custom = entity.get(DataComponents.CUSTOM_NAME);
            Key type = entity.getEntityType().key();
            return custom != null ? custom : Component.translatable("entity." + type.namespace() + "." + type.value());
        }
    }
}
