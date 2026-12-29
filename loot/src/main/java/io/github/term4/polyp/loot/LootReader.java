package io.github.term4.polyp.loot;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import net.kyori.adventure.key.Key;
import net.minestom.server.MinecraftServer;
import net.minestom.server.codec.Codec;
import net.minestom.server.codec.Result;
import net.minestom.server.codec.Transcoder;
import net.minestom.server.component.DataComponent;
import net.minestom.server.coordinate.Point;
import net.minestom.server.entity.Entity;
import net.minestom.server.entity.damage.Damage;
import net.minestom.server.item.ItemStack;
import net.minestom.server.item.Material;
import net.minestom.server.registry.RegistryTag;
import net.minestom.server.registry.RegistryTranscoder;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiPredicate;
import java.util.function.DoublePredicate;
import java.util.function.Function;
import java.util.function.Predicate;

/** Turns vanilla loot JSON into the model, asking {@link LootTypes} for every typed part. */
public final class LootReader {

    private final LootTypes types;

    public LootReader(LootTypes types) {
        this.types = types;
    }

    public LootTypes types() {
        return types;
    }

    public LootTable table(JsonElement json) {
        JsonObject o = object(json);
        List<LootPool> pools = new ArrayList<>();
        for (JsonElement p : array(o, "pools")) pools.add(pool(p));
        return new LootTable(List.copyOf(pools), functions(o, "functions"));
    }

    public LootPool pool(JsonElement json) {
        JsonObject o = object(json);
        List<LootEntry> entries = new ArrayList<>();
        for (JsonElement e : array(o, "entries")) entries.add(entry(e));
        return new LootPool(List.copyOf(entries), conditions(o, "conditions"), functions(o, "functions"),
                number(require(o, "rolls")), o.has("bonus_rolls") ? number(o.get("bonus_rolls")) : NumberProvider.constant(0));
    }

    public LootEntry entry(JsonElement json) {
        return typed(types.entries, object(json), "type", null);
    }

    /** The weight, quality, conditions and functions every singleton entry carries. */
    public Entries.Single single(JsonObject o) {
        return new Entries.Single(o.has("weight") ? o.get("weight").getAsInt() : 1, o.has("quality") ? o.get("quality").getAsInt() : 0,
                conditions(o, "conditions"), functions(o, "functions"));
    }

    public List<LootEntry> children(JsonObject o) {
        List<LootEntry> out = new ArrayList<>();
        for (JsonElement e : array(o, "children")) out.add(entry(e));
        return List.copyOf(out);
    }

    /** A bare number is a constant; an object without {@code type} is uniform, as vanilla's codec reads it. */
    public NumberProvider number(JsonElement json) {
        if (json.isJsonPrimitive()) return NumberProvider.constant(json.getAsFloat());
        return typed(types.numbers, object(json), "type", "minecraft:uniform");
    }

    public IntRange intRange(JsonElement json) {
        if (json.isJsonPrimitive()) {
            NumberProvider exact = NumberProvider.constant(json.getAsInt());
            return new IntRange(exact, exact);
        }
        JsonObject o = object(json);
        return new IntRange(o.has("min") ? number(o.get("min")) : null, o.has("max") ? number(o.get("max")) : null);
    }

    /** A list of conditions is all of them. */
    public LootCondition condition(JsonElement json) {
        if (json.isJsonArray()) {
            List<LootCondition> all = new ArrayList<>();
            for (JsonElement e : json.getAsJsonArray()) all.add(condition(e));
            List<LootCondition> list = List.copyOf(all);
            return ctx -> LootCondition.all(list, ctx);
        }
        return typed(types.conditions, object(json), "condition", null);
    }

    public List<LootCondition> conditions(JsonObject o, String field) {
        if (!o.has(field)) return List.of();
        List<LootCondition> out = new ArrayList<>();
        for (JsonElement e : o.getAsJsonArray(field)) out.add(condition(e));
        return List.copyOf(out);
    }

    /** A list of functions runs in order; an object's own {@code conditions} gate it. */
    public LootFunction function(JsonElement json) {
        if (json.isJsonArray()) {
            List<LootFunction> list = new ArrayList<>();
            for (JsonElement e : json.getAsJsonArray()) list.add(function(e));
            List<LootFunction> all = List.copyOf(list);
            return (drop, ctx) -> all.forEach(f -> f.apply(drop, ctx));
        }
        JsonObject o = object(json);
        return LootFunction.when(conditions(o, "conditions"), typed(types.functions, o, "function", null));
    }

    public List<LootFunction> functions(JsonObject o, String field) {
        if (!o.has(field)) return List.of();
        List<LootFunction> out = new ArrayList<>();
        for (JsonElement e : o.getAsJsonArray(field)) out.add(function(e));
        return List.copyOf(out);
    }

    /** Null entity never matches. */
    public BiPredicate<LootContext, Entity> entity(JsonElement json) {
        BiPredicate<LootContext, Entity> all = fields(types.entityFields, object(json));
        return (ctx, e) -> e != null && all.test(ctx, e);
    }

    public Predicate<ItemStack> item(JsonElement json) {
        List<Predicate<ItemStack>> checks = new ArrayList<>();
        for (Map.Entry<String, JsonElement> f : object(json).entrySet()) checks.add(types.itemFields.parser(f.getKey()).parse(f.getValue(), this));
        return stack -> {
            for (Predicate<ItemStack> c : checks) if (!c.test(stack)) return false;
            return true;
        };
    }

    public BiPredicate<LootContext, Point> location(JsonElement json) {
        return fields(types.locationFields, object(json));
    }

    public BiPredicate<LootContext, Damage> damage(JsonElement json) {
        return fields(types.damageFields, object(json));
    }

    /** Every field of {@code o} through {@code kind}, all of which must hold. */
    public <C, T> BiPredicate<C, T> fields(LootTypes.Kind<BiPredicate<C, T>> kind, JsonObject o) {
        List<BiPredicate<C, T>> checks = new ArrayList<>();
        for (Map.Entry<String, JsonElement> f : o.entrySet()) checks.add(kind.parser(f.getKey()).parse(f.getValue(), this));
        return (c, t) -> {
            for (BiPredicate<C, T> check : checks) if (!check.test(c, t)) return false;
            return true;
        };
    }

    /** A JSON {@code id}, {@code #tag} or list, tags looked up through {@code lookup}. */
    public KeyList keys(JsonElement json, Function<Key, @Nullable RegistryTag<?>> lookup) {
        Set<Key> ids = new LinkedHashSet<>();
        List<Key> tags = new ArrayList<>();
        List<JsonElement> all = new ArrayList<>();
        if (json.isJsonArray()) json.getAsJsonArray().forEach(all::add);
        else all.add(json);
        for (JsonElement e : all) {
            String s = e.getAsString();
            if (s.startsWith("#")) tags.add(key(s.substring(1)));
            else ids.add(key(s));
        }
        return new KeyList(Set.copyOf(ids), List.copyOf(tags), lookup);
    }

    public KeyList items(JsonElement json) {
        return keys(json, Material.staticRegistry()::getTag);
    }

    public static Key key(String id) {
        return Key.key(id.contains(":") ? id : "minecraft:" + id);
    }

    public Material material(String id) {
        Material m = Material.fromKey(key(id));
        if (m == null) throw new LootException("unknown item '" + id + "'");
        return m;
    }

    /** Vanilla's {@code MinMaxBounds}: a number or {@code {min, max}}. */
    public DoublePredicate bounds(JsonElement json) {
        if (json.isJsonPrimitive()) {
            double exact = json.getAsDouble();
            return v -> v == exact;
        }
        JsonObject o = object(json);
        double min = o.has("min") ? o.get("min").getAsDouble() : Double.NEGATIVE_INFINITY;
        double max = o.has("max") ? o.get("max").getAsDouble() : Double.POSITIVE_INFINITY;
        return v -> v >= min && v <= max;
    }

    /** A component value as its vanilla JSON codec reads it. */
    public <T> T component(DataComponent<T> component, JsonElement json) {
        Codec<T> codec = component.codec();
        if (codec == null) throw new LootException("component " + component.key() + " has no codec");
        return decode(codec, json, component.key().asString());
    }

    public <T> T decode(Codec<T> codec, JsonElement json, String what) {
        Result<T> result = codec.decode(new RegistryTranscoder<>(Transcoder.JSON, MinecraftServer.getRegistries()), json);
        if (result instanceof Result.Ok<T>(T value)) return value;
        throw new LootException("bad " + what + ": " + result);
    }

    public static JsonObject object(JsonElement json) {
        if (!json.isJsonObject()) throw new LootException("expected an object, got " + json);
        return json.getAsJsonObject();
    }

    public static JsonElement require(JsonObject o, String field) {
        JsonElement e = o.get(field);
        if (e == null) throw new LootException("missing '" + field + "' in " + o);
        return e;
    }

    public static JsonArray array(JsonObject o, String field) {
        return o.has(field) ? o.getAsJsonArray(field) : new JsonArray();
    }

    public static String string(JsonObject o, String field, String fallback) {
        JsonElement e = o.get(field);
        return e instanceof JsonPrimitive p ? p.getAsString() : fallback;
    }

    public static boolean bool(JsonObject o, String field, boolean fallback) {
        JsonElement e = o.get(field);
        return e instanceof JsonPrimitive p ? p.getAsBoolean() : fallback;
    }

    private <T> T typed(LootTypes.Kind<T> kind, JsonObject o, String field, @Nullable String fallback) {
        String id = string(o, field, fallback);
        if (id == null) throw new LootException("missing '" + field + "' in " + o);
        return kind.parser(key(id).asString()).parse(o, this);
    }
}
