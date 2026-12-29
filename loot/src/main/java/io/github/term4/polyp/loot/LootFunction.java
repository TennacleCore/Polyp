package io.github.term4.polyp.loot;

import java.util.List;
import java.util.function.Consumer;

@FunctionalInterface
public interface LootFunction {

    void apply(Drop drop, LootContext ctx);

    static Consumer<Drop> decorate(List<LootFunction> functions, Consumer<Drop> out, LootContext ctx) {
        if (functions.isEmpty()) return out;
        return drop -> {
            for (LootFunction f : functions) f.apply(drop, ctx);
            out.accept(drop);
        };
    }

    /** A function's own {@code conditions}: skipped, not failed, when they don't hold. */
    static LootFunction when(List<LootCondition> conditions, LootFunction function) {
        if (conditions.isEmpty()) return function;
        return (drop, ctx) -> {
            if (LootCondition.all(conditions, ctx)) function.apply(drop, ctx);
        };
    }
}
