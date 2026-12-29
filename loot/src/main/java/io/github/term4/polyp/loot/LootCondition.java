package io.github.term4.polyp.loot;

import java.util.List;

@FunctionalInterface
public interface LootCondition {

    boolean test(LootContext ctx);

    static boolean all(List<LootCondition> conditions, LootContext ctx) {
        for (LootCondition c : conditions) if (!c.test(ctx)) return false;
        return true;
    }
}
