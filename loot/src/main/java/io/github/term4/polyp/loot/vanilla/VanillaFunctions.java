package io.github.term4.polyp.loot.vanilla;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import io.github.term4.polyp.item.Enchants;
import io.github.term4.polyp.loot.IntRange;
import io.github.term4.polyp.loot.KeyList;
import io.github.term4.polyp.loot.LootException;
import io.github.term4.polyp.loot.LootParam;
import io.github.term4.polyp.loot.LootReader;
import io.github.term4.polyp.loot.LootTypes;
import io.github.term4.polyp.loot.NumberProvider;
import io.github.term4.polyp.mechanics.enchanting.ModernEnchants;
import io.github.term4.polyp.mechanics.enchanting.RandomEnchanting;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.minestom.server.MinecraftServer;
import net.minestom.server.codec.Codec;
import net.minestom.server.component.DataComponent;
import net.minestom.server.component.DataComponents;
import net.minestom.server.entity.Entity;
import net.minestom.server.instance.block.Block;
import net.minestom.server.item.ItemStack;
import net.minestom.server.item.Material;
import net.minestom.server.item.component.ItemBlockState;
import net.minestom.server.item.component.SuspiciousStewEffects;
import net.minestom.server.item.enchant.Enchantment;
import net.minestom.server.potion.PotionEffect;
import net.minestom.server.potion.PotionType;
import net.minestom.server.item.component.PotionContents;
import net.minestom.server.registry.RegistryKey;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.random.RandomGenerator;

import static io.github.term4.polyp.loot.LootReader.bool;
import static io.github.term4.polyp.loot.LootReader.key;
import static io.github.term4.polyp.loot.LootReader.object;
import static io.github.term4.polyp.loot.LootReader.require;
import static io.github.term4.polyp.loot.LootReader.string;

final class VanillaFunctions {

    private VanillaFunctions() {}

    static void register(LootTypes t) {
        var f = t.functions;
        f.register("minecraft:set_count", (json, r) -> {
            JsonObject o = object(json);
            NumberProvider count = r.number(require(o, "count"));
            boolean add = bool(o, "add", false);
            return (drop, ctx) -> drop.count((add ? drop.count() : 0) + count.getInt(ctx));
        });
        f.register("minecraft:limit_count", (json, r) -> {
            IntRange limit = r.intRange(require(object(json), "limit"));
            return (drop, ctx) -> drop.count(limit.clamp(ctx, drop.count()));
        });
        f.register("minecraft:explosion_decay", (json, r) -> (drop, ctx) -> {
            Float radius = ctx.get(LootParam.EXPLOSION_RADIUS);
            if (radius == null) return;
            float chance = 1.0f / radius;
            int kept = 0;
            for (int i = 0; i < drop.count(); i++) if (ctx.random().nextFloat() <= chance) kept++;
            drop.count(kept);
        });
        f.register("minecraft:apply_bonus", (json, r) -> {
            JsonObject o = object(json);
            Key enchant = key(string(o, "enchantment", ""));
            Bonus bonus = bonus(key(string(o, "formula", "")).asString(), o.has("parameters") ? object(o.get("parameters")) : new JsonObject());
            return (drop, ctx) -> {
                ItemStack tool = ctx.get(LootParam.TOOL);
                if (tool != null) drop.count(bonus.apply(ctx.random(), drop.count(), Enchants.level(tool, enchant)));
            };
        });
        f.register("minecraft:enchanted_count_increase", (json, r) -> {
            JsonObject o = object(json);
            Key enchant = key(string(o, "enchantment", ""));
            NumberProvider count = r.number(require(o, "count"));
            int limit = o.has("limit") ? o.get("limit").getAsInt() : 0;
            return (drop, ctx) -> {
                int level = Levels.of(ctx.get(LootParam.ATTACKING_ENTITY), enchant);
                if (level == 0) return;
                drop.count(drop.count() + Math.round(level * count.getFloat(ctx)));
                if (limit > 0 && drop.count() > limit) drop.count(limit);
            };
        });
        f.register("minecraft:set_damage", (json, r) -> {
            JsonObject o = object(json);
            NumberProvider damage = r.number(require(o, "damage"));
            boolean add = bool(o, "add", false);
            return (drop, ctx) -> {
                ItemStack item = drop.item();
                Integer max = item.get(DataComponents.MAX_DAMAGE);
                if (max == null || item.has(DataComponents.UNBREAKABLE)) return;
                float base = add ? 1.0f - (float) item.get(DataComponents.DAMAGE, 0) / max : 0.0f;
                float left = 1.0f - Math.clamp(damage.getFloat(ctx) + base, 0.0f, 1.0f);
                drop.item(item.with(DataComponents.DAMAGE, (int) Math.floor(left * max)));
            };
        });
        f.register("minecraft:enchant_with_levels", (json, r) -> {
            JsonObject o = object(json);
            NumberProvider levels = r.number(require(o, "levels"));
            RandomEnchanting.Catalog catalog = ModernEnchants.of(enchantments(o.get("options"), r));
            return (drop, ctx) -> drop.item(new RandomEnchanting(catalog, ctx.tables().enchanting())
                    .enchant(drop.item(), levels.getInt(ctx), ctx.random()));
        });
        f.register("minecraft:enchant_randomly", (json, r) -> {
            JsonObject o = object(json);
            var options = enchantments(o.get("options"), r);
            boolean onlyCompatible = bool(o, "only_compatible", true);
            return (drop, ctx) -> {
                ItemStack item = drop.item();
                boolean book = item.material() == Material.BOOK;
                var registry = MinecraftServer.getEnchantmentRegistry();
                List<RegistryKey<Enchantment>> fits = new ArrayList<>();
                for (RegistryKey<Enchantment> key : options.get()) {
                    Enchantment e = registry.get(key);
                    if (e == null) continue;
                    if (!book && onlyCompatible && !e.supportedItems().contains(Material.staticRegistry(), item.material())) continue;
                    fits.add(key);
                }
                if (fits.isEmpty()) return;
                RegistryKey<Enchantment> pick = fits.get(ctx.random().nextInt(fits.size()));
                int max = registry.get(pick).maxLevel();
                int level = max <= 1 ? 1 : ctx.random().nextInt(max) + 1;
                if (book) item = ItemStack.of(Material.ENCHANTED_BOOK);
                drop.item(Levels.set(item, pick.key(), level));
            };
        });
        f.register("minecraft:set_enchantments", (json, r) -> {
            JsonObject o = object(json);
            boolean add = bool(o, "add", false);
            List<Map.Entry<Key, NumberProvider>> enchants = new ArrayList<>();
            for (var e : object(require(o, "enchantments")).entrySet()) enchants.add(Map.entry(key(e.getKey()), r.number(e.getValue())));
            return (drop, ctx) -> {
                ItemStack item = Levels.unbook(drop.item());
                for (var e : enchants) {
                    int level = (add ? Levels.get(item, e.getKey()) : 0) + e.getValue().getInt(ctx);
                    item = Levels.set(item, e.getKey(), Math.clamp(level, 0, 255));
                }
                drop.item(item);
            };
        });
        f.register("minecraft:furnace_smelt", (json, r) -> (drop, ctx) -> {
            if (drop.isEmpty()) return;
            ItemStack result = ctx.tables().smelting().smelt(drop.material());
            if (result == null) return;
            drop.item(result);
            drop.count(Math.min(drop.count() * result.amount(), result.maxStackSize()));
        });
        f.register("minecraft:set_potion", (json, r) -> {
            PotionType potion = PotionType.fromKey(key(string(object(json), "id", "")));
            if (potion == null) throw new LootException("unknown potion " + json);
            return (drop, ctx) -> {
                PotionContents old = drop.item().get(DataComponents.POTION_CONTENTS, PotionContents.EMPTY);
                drop.item(drop.item().with(DataComponents.POTION_CONTENTS, new PotionContents(potion, old.customColor(), old.customEffects(), old.customName())));
            };
        });
        f.register("minecraft:set_stew_effect", (json, r) -> {
            List<PotionEffect> effects = new ArrayList<>();
            List<NumberProvider> durations = new ArrayList<>();
            for (JsonElement e : object(json).getAsJsonArray("effects")) {
                PotionEffect effect = PotionEffect.fromKey(key(string(object(e), "type", "")));
                if (effect == null) throw new LootException("unknown effect " + e);
                effects.add(effect);
                durations.add(r.number(require(object(e), "duration")));
            }
            return (drop, ctx) -> {
                if (drop.material() != Material.SUSPICIOUS_STEW || effects.isEmpty()) return;
                int i = ctx.random().nextInt(effects.size());
                int duration = durations.get(i).getInt(ctx);
                if (!effects.get(i).instantaneous()) duration *= 20;
                var stew = drop.item().get(DataComponents.SUSPICIOUS_STEW_EFFECTS, new SuspiciousStewEffects(List.of()));
                List<SuspiciousStewEffects.Effect> all = new ArrayList<>(stew.effects());
                all.add(new SuspiciousStewEffects.Effect(effects.get(i), duration));
                drop.item(drop.item().with(DataComponents.SUSPICIOUS_STEW_EFFECTS, new SuspiciousStewEffects(all)));
            };
        });
        f.register("minecraft:set_ominous_bottle_amplifier", (json, r) -> {
            NumberProvider amplifier = r.number(require(object(json), "amplifier"));
            return (drop, ctx) -> drop.item(drop.item().with(DataComponents.OMINOUS_BOTTLE_AMPLIFIER, Math.clamp(amplifier.getInt(ctx), 0, 4)));
        });
        f.register("minecraft:set_instrument", (json, r) -> {
            KeyList options = r.keys(require(object(json), "options"), MinecraftServer.getInstrumentRegistry()::getTag);
            return (drop, ctx) -> {
                List<Key> all = options.keys();
                if (all.isEmpty()) return;
                Key pick = all.get(ctx.random().nextInt(all.size()));
                drop.item(drop.item().with(DataComponents.INSTRUMENT, RegistryKey.of(pick)));
            };
        });
        f.register("minecraft:set_name", (json, r) -> {
            JsonObject o = object(json);
            if (!o.has("name")) return (drop, ctx) -> {};
            Component name = r.decode(Codec.COMPONENT, o.get("name"), "name");
            var target = string(o, "target", "custom_name").equals("item_name") ? DataComponents.ITEM_NAME : DataComponents.CUSTOM_NAME;
            return (drop, ctx) -> drop.item(drop.item().with(target, name));
        });
        f.register("minecraft:set_components", (json, r) -> {
            List<Function<ItemStack, ItemStack>> edits = new ArrayList<>();
            for (var e : object(require(object(json), "components")).entrySet()) {
                boolean remove = e.getKey().startsWith("!");
                DataComponent<?> component = component(e.getKey().substring(remove ? 1 : 0));
                edits.add(remove ? stack -> stack.without(component) : setter(component, r.component(component, e.getValue())));
            }
            return (drop, ctx) -> {
                ItemStack item = drop.item();
                for (var edit : edits) item = edit.apply(item);
                drop.item(item);
            };
        });
        f.register("minecraft:copy_components", (json, r) -> {
            JsonObject o = object(json);
            String source = string(o, "source", "block_entity");
            List<DataComponent<?>> include = components(o.get("include"));
            List<DataComponent<?>> exclude = components(o.get("exclude"));
            LootParam<? extends Entity> entity = source.equals("block_entity") ? null : VanillaConditions.target(source);
            return (drop, ctx) -> {
                var from = entity == null ? ctx.get(LootParam.BLOCK_ENTITY) : ctx.get(entity);
                if (from == null) return;
                ItemStack item = drop.item();
                for (DataComponent<?> c : include != null ? include : List.copyOf(DataComponent.values())) {
                    if (exclude != null && exclude.contains(c)) continue;
                    item = copy(from, c, item);
                }
                drop.item(item);
            };
        });
        f.register("minecraft:copy_state", (json, r) -> {
            List<String> properties = new ArrayList<>();
            for (JsonElement e : object(json).getAsJsonArray("properties")) properties.add(e.getAsString());
            return (drop, ctx) -> {
                Block state = ctx.get(LootParam.BLOCK_STATE);
                if (state == null) return;
                ItemBlockState item = drop.item().get(DataComponents.BLOCK_STATE, new ItemBlockState(Map.of()));
                for (String p : properties) {
                    String value = state.getProperty(p);
                    if (value != null) item = item.with(p, value);
                }
                drop.item(drop.item().with(DataComponents.BLOCK_STATE, item));
            };
        });
        // no structures to point at: vanilla returns the blank map when none is found
        f.register("minecraft:exploration_map", (json, r) -> (drop, ctx) -> {});
    }

    private interface Bonus {
        int apply(RandomGenerator random, int count, int level);
    }

    // ApplyBonusCount's formulas
    private static Bonus bonus(String formula, JsonObject p) {
        return switch (formula) {
            case "minecraft:binomial_with_bonus_count" -> {
                int extra = p.get("extra").getAsInt();
                float probability = p.get("probability").getAsFloat();
                yield (random, count, level) -> {
                    for (int i = 0; i < level + extra; i++) if (random.nextFloat() < probability) count++;
                    return count;
                };
            }
            case "minecraft:ore_drops" -> (random, count, level) -> {
                if (level <= 0) return count;
                return count * (Math.max(random.nextInt(level + 2) - 1, 0) + 1);
            };
            case "minecraft:uniform_bonus_count" -> {
                int multiplier = p.get("bonusMultiplier").getAsInt();
                yield (random, count, level) -> count + random.nextInt(multiplier * level + 1);
            }
            default -> throw new LootException("unknown apply_bonus formula '" + formula + "'");
        };
    }

    /** Absent options: every enchantment the server has. */
    private static Supplier<List<RegistryKey<Enchantment>>> enchantments(@Nullable JsonElement options, LootReader r) {
        if (options == null) return () -> List.copyOf(MinecraftServer.getEnchantmentRegistry().keys());
        KeyList keys = r.keys(options, MinecraftServer.getEnchantmentRegistry()::getTag);
        return () -> keys.keys().stream().map(RegistryKey::<Enchantment>of).toList();
    }

    private static DataComponent<?> component(String id) {
        DataComponent<?> c = DataComponent.fromKey(key(id));
        if (c == null) throw new LootException("unknown component '" + id + "'");
        return c;
    }

    private static @Nullable List<DataComponent<?>> components(@Nullable JsonElement json) {
        if (json == null) return null;
        List<DataComponent<?>> out = new ArrayList<>();
        for (JsonElement e : json.getAsJsonArray()) out.add(component(e.getAsString()));
        return out;
    }

    private static <T> Function<ItemStack, ItemStack> setter(DataComponent<T> component, Object value) {
        @SuppressWarnings("unchecked") T typed = (T) value;
        return stack -> stack.with(component, typed);
    }

    private static <T> ItemStack copy(DataComponent.Holder from, DataComponent<T> component, ItemStack item) {
        T value = from.get(component);
        return value == null ? item : item.with(component, value);
    }
}
