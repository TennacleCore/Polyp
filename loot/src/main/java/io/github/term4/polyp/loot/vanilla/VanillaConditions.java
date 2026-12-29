package io.github.term4.polyp.loot.vanilla;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import io.github.term4.polyp.item.Enchants;
import io.github.term4.polyp.loot.IntRange;
import io.github.term4.polyp.loot.LootCondition;
import io.github.term4.polyp.loot.LootContext;
import io.github.term4.polyp.loot.LootException;
import io.github.term4.polyp.loot.LootParam;
import io.github.term4.polyp.loot.LootTypes;
import io.github.term4.polyp.loot.NumberProvider;
import io.github.term4.polyp.world.MechanicsWorld;
import net.kyori.adventure.key.Key;
import net.minestom.server.coordinate.Point;
import net.minestom.server.entity.Entity;
import net.minestom.server.entity.damage.Damage;
import net.minestom.server.instance.Weather;
import net.minestom.server.instance.block.Block;
import net.minestom.server.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiPredicate;
import java.util.function.IntToDoubleFunction;
import java.util.function.Predicate;

import static io.github.term4.polyp.loot.LootReader.bool;
import static io.github.term4.polyp.loot.LootReader.key;
import static io.github.term4.polyp.loot.LootReader.object;
import static io.github.term4.polyp.loot.LootReader.require;
import static io.github.term4.polyp.loot.LootReader.string;

final class VanillaConditions {

    private VanillaConditions() {}

    static void register(LootTypes t) {
        var c = t.conditions;
        c.register("minecraft:inverted", (json, r) -> {
            LootCondition term = r.condition(require(object(json), "term"));
            return ctx -> !term.test(ctx);
        });
        c.register("minecraft:any_of", (json, r) -> {
            List<LootCondition> terms = r.conditions(object(json), "terms");
            return ctx -> {
                for (LootCondition term : terms) if (term.test(ctx)) return true;
                return false;
            };
        });
        c.register("minecraft:all_of", (json, r) -> {
            List<LootCondition> terms = r.conditions(object(json), "terms");
            return ctx -> LootCondition.all(terms, ctx);
        });
        c.register("minecraft:random_chance", (json, r) -> {
            NumberProvider chance = r.number(require(object(json), "chance"));
            return ctx -> ctx.random().nextFloat() < chance.getFloat(ctx);
        });
        c.register("minecraft:random_chance_with_enchanted_bonus", (json, r) -> {
            JsonObject o = object(json);
            Key enchant = key(string(o, "enchantment", ""));
            float unenchanted = require(o, "unenchanted_chance").getAsFloat();
            IntToDoubleFunction enchanted = levelBased(require(o, "enchanted_chance"));
            return ctx -> {
                int level = Levels.of(ctx.get(LootParam.ATTACKING_ENTITY), enchant);
                double chance = level > 0 ? enchanted.applyAsDouble(level) : unenchanted;
                return ctx.random().nextFloat() < chance;
            };
        });
        c.register("minecraft:killed_by_player", (json, r) -> ctx -> ctx.has(LootParam.LAST_DAMAGE_PLAYER));
        c.register("minecraft:survives_explosion", (json, r) -> ctx -> {
            Float radius = ctx.get(LootParam.EXPLOSION_RADIUS);
            return radius == null || ctx.random().nextFloat() <= 1.0f / radius;
        });
        c.register("minecraft:table_bonus", (json, r) -> {
            JsonObject o = object(json);
            Key enchant = key(string(o, "enchantment", ""));
            List<Float> chances = new ArrayList<>();
            for (JsonElement e : o.getAsJsonArray("chances")) chances.add(e.getAsFloat());
            return ctx -> {
                int level = Enchants.level(ctx.get(LootParam.TOOL), enchant);
                return ctx.random().nextFloat() < chances.get(Math.min(level, chances.size() - 1));
            };
        });
        c.register("minecraft:block_state_property", (json, r) -> {
            JsonObject o = object(json);
            Key block = key(string(o, "block", ""));
            Predicate<Block> state = o.has("properties") ? VanillaPredicates.state(object(o.get("properties")), r) : b -> true;
            return ctx -> {
                Block b = ctx.get(LootParam.BLOCK_STATE);
                return b != null && b.key().equals(block) && state.test(b);
            };
        });
        c.register("minecraft:match_tool", (json, r) -> {
            JsonObject o = object(json);
            Predicate<ItemStack> item = o.has("predicate") ? r.item(o.get("predicate")) : s -> true;
            return ctx -> {
                ItemStack tool = ctx.get(LootParam.TOOL);
                return tool != null && item.test(tool);
            };
        });
        c.register("minecraft:entity_properties", (json, r) -> {
            JsonObject o = object(json);
            LootParam<? extends Entity> target = target(string(o, "entity", ""));
            if (!o.has("predicate")) return ctx -> true;
            BiPredicate<LootContext, Entity> entity = r.entity(o.get("predicate"));
            return ctx -> entity.test(ctx, ctx.get(target));
        });
        c.register("minecraft:damage_source_properties", (json, r) -> {
            JsonObject o = object(json);
            BiPredicate<LootContext, Damage> damage = o.has("predicate") ? r.damage(o.get("predicate")) : (ctx, d) -> true;
            return ctx -> {
                Damage d = ctx.get(LootParam.DAMAGE_SOURCE);
                return d != null && ctx.has(LootParam.ORIGIN) && damage.test(ctx, d);
            };
        });
        c.register("minecraft:location_check", (json, r) -> {
            JsonObject o = object(json);
            int dx = o.has("offsetX") ? o.get("offsetX").getAsInt() : 0;
            int dy = o.has("offsetY") ? o.get("offsetY").getAsInt() : 0;
            int dz = o.has("offsetZ") ? o.get("offsetZ").getAsInt() : 0;
            BiPredicate<LootContext, Point> location = o.has("predicate") ? r.location(o.get("predicate")) : (ctx, p) -> true;
            return ctx -> {
                Point origin = ctx.get(LootParam.ORIGIN);
                return origin != null && location.test(ctx, origin.add(dx, dy, dz));
            };
        });
        c.register("minecraft:weather_check", (json, r) -> {
            JsonObject o = object(json);
            Boolean raining = o.has("raining") ? bool(o, "raining", false) : null;
            Boolean thundering = o.has("thundering") ? bool(o, "thundering", false) : null;
            return ctx -> {
                MechanicsWorld world = ctx.world();
                if (world == null) return false;
                Weather w = world.instance().getWeather();
                // ServerLevel.isThundering: thunder level past 0.9
                return (raining == null || raining == w.isRaining()) && (thundering == null || thundering == w.thunderLevel() > 0.9f);
            };
        });
        c.register("minecraft:value_check", (json, r) -> {
            JsonObject o = object(json);
            NumberProvider value = r.number(require(o, "value"));
            IntRange range = r.intRange(require(o, "range"));
            return ctx -> range.test(ctx, value.getInt(ctx));
        });
    }

    static LootParam<? extends Entity> target(String name) {
        LootParam<? extends Entity> target = LootParam.entity(name);
        if (target == null) throw new LootException("unknown entity target '" + name + "'");
        return target;
    }

    /** Vanilla's {@code LevelBasedValue}: a number or {@code linear}. */
    static IntToDoubleFunction levelBased(JsonElement json) {
        if (json.isJsonPrimitive()) {
            double v = json.getAsDouble();
            return level -> v;
        }
        JsonObject o = object(json);
        String type = key(string(o, "type", "")).asString();
        if (type.equals("minecraft:linear")) {
            double base = o.get("base").getAsDouble(), per = o.get("per_level_above_first").getAsDouble();
            return level -> base + per * (level - 1);
        }
        throw new LootException("unknown level-based value '" + type + "'");
    }
}
