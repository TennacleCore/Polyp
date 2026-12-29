package io.github.term4.polyp.loot;

import io.github.term4.polyp.loot.LootEntry.Choice;
import net.kyori.adventure.key.Key;
import net.minestom.server.item.Material;
import net.minestom.server.registry.RegistryKey;
import net.minestom.server.registry.RegistryTag;

import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/** Vanilla's entry kinds. */
public final class Entries {

    private Entries() {}

    /** Weight and quality, conditions, functions: what every non-composite entry carries. */
    public record Single(int weight, int quality, List<LootCondition> conditions, List<LootFunction> functions) {
        public static final Single DEFAULT = new Single(1, 0, List.of(), List.of());

        // LootPoolSingletonContainer.EntryBase.getWeight
        int weight(float luck) {
            return Math.max((int) Math.floor(weight + quality * luck), 0);
        }
    }

    /** {@code produce} emits the entry's drops before its functions run. */
    public static LootEntry single(Single s, BiConsumer<Consumer<Drop>, LootContext> produce) {
        Choice choice = choice(s, produce);
        return (ctx, out) -> {
            if (!LootCondition.all(s.conditions(), ctx)) return false;
            out.accept(choice);
            return true;
        };
    }

    private static Choice choice(Single s, BiConsumer<Consumer<Drop>, LootContext> produce) {
        return new Choice() {
            @Override public int weight(float luck) {
                return s.weight(luck);
            }

            @Override public void create(Consumer<Drop> out, LootContext ctx) {
                produce.accept(LootFunction.decorate(s.functions(), out, ctx), ctx);
            }
        };
    }

    public static LootEntry item(Single s, Material material) {
        return single(s, (out, ctx) -> out.accept(Drop.of(material)));
    }

    /** {@code expand} false drops one of every item in the tag; true makes each item its own choice. */
    public static LootEntry tag(Single s, Key tag, boolean expand) {
        if (!expand) return single(s, (out, ctx) -> items(tag, m -> out.accept(Drop.of(m))));
        return (ctx, out) -> {
            if (!LootCondition.all(s.conditions(), ctx)) return false;
            items(tag, m -> out.accept(choice(s, (o, c) -> o.accept(Drop.of(m)))));
            return true;
        };
    }

    private static void items(Key tag, Consumer<Material> each) {
        RegistryTag<Material> items = Material.staticRegistry().getTag(tag);
        if (items == null) return;
        for (RegistryKey<Material> key : items) {
            Material m = Material.fromKey(key.key());
            if (m != null) each.accept(m);
        }
    }

    public static LootEntry table(Single s, LootTable.Ref table) {
        return single(s, (out, ctx) -> table.resolve(ctx).rollRaw(ctx, out));
    }

    public static LootEntry dynamic(Single s, Key name) {
        return single(s, (out, ctx) -> ctx.dynamic(name, out));
    }

    public static LootEntry empty(Single s) {
        return single(s, (out, ctx) -> {});
    }

    /** The first child that expands. */
    public static LootEntry alternatives(List<LootEntry> children, List<LootCondition> conditions) {
        return (ctx, out) -> {
            if (!LootCondition.all(conditions, ctx)) return false;
            for (LootEntry child : children) if (child.expand(ctx, out)) return true;
            return false;
        };
    }

    public static LootEntry group(List<LootEntry> children, List<LootCondition> conditions) {
        return (ctx, out) -> {
            if (!LootCondition.all(conditions, ctx)) return false;
            for (LootEntry child : children) child.expand(ctx, out);
            return true;
        };
    }

    /** Children in order until one fails. */
    public static LootEntry sequence(List<LootEntry> children, List<LootCondition> conditions) {
        return (ctx, out) -> {
            if (!LootCondition.all(conditions, ctx)) return false;
            for (LootEntry child : children) if (!child.expand(ctx, out)) return false;
            return true;
        };
    }
}
