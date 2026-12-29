package io.github.term4.polyp.loot.vanilla;

import io.github.term4.polyp.loot.Entries;
import io.github.term4.polyp.loot.LootReader;
import io.github.term4.polyp.loot.LootTable;
import io.github.term4.polyp.loot.LootTypes;
import io.github.term4.polyp.loot.NumberProvider;

import static io.github.term4.polyp.loot.LootReader.object;
import static io.github.term4.polyp.loot.LootReader.require;
import static io.github.term4.polyp.loot.LootReader.string;

/** Vanilla 26.1's loot vocabulary. */
public final class VanillaLoot {

    private VanillaLoot() {}

    public static void register(LootTypes t) {
        t.numbers.register("minecraft:constant", (json, r) -> NumberProvider.constant(object(json).get("value").getAsFloat()));
        t.numbers.register("minecraft:uniform", (json, r) ->
                NumberProvider.uniform(r.number(require(object(json), "min")), r.number(require(object(json), "max"))));
        t.numbers.register("minecraft:binomial", (json, r) ->
                NumberProvider.binomial(r.number(require(object(json), "n")), r.number(require(object(json), "p"))));

        t.entries.register("minecraft:item", (json, r) -> Entries.item(r.single(object(json)), r.material(string(object(json), "name", ""))));
        t.entries.register("minecraft:tag", (json, r) -> Entries.tag(r.single(object(json)),
                LootReader.key(string(object(json), "name", "")), LootReader.bool(object(json), "expand", false)));
        t.entries.register("minecraft:loot_table", (json, r) -> {
            var value = require(object(json), "value");
            var ref = value.isJsonPrimitive() ? new LootTable.Ref(LootReader.key(value.getAsString()), null) : new LootTable.Ref(null, r.table(value));
            return Entries.table(r.single(object(json)), ref);
        });
        t.entries.register("minecraft:dynamic", (json, r) -> Entries.dynamic(r.single(object(json)), LootReader.key(string(object(json), "name", ""))));
        t.entries.register("minecraft:empty", (json, r) -> Entries.empty(r.single(object(json))));
        t.entries.register("minecraft:alternatives", (json, r) -> Entries.alternatives(r.children(object(json)), r.conditions(object(json), "conditions")));
        t.entries.register("minecraft:group", (json, r) -> Entries.group(r.children(object(json)), r.conditions(object(json), "conditions")));
        t.entries.register("minecraft:sequence", (json, r) -> Entries.sequence(r.children(object(json)), r.conditions(object(json), "conditions")));

        VanillaConditions.register(t);
        VanillaFunctions.register(t);
        VanillaPredicates.register(t);
    }
}
