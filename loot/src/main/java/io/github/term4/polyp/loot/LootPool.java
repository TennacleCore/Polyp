package io.github.term4.polyp.loot;

import io.github.term4.polyp.loot.LootEntry.Choice;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

public record LootPool(List<LootEntry> entries, List<LootCondition> conditions, List<LootFunction> functions,
                       NumberProvider rolls, NumberProvider bonusRolls) {

    public void roll(Consumer<Drop> out, LootContext ctx) {
        if (!LootCondition.all(conditions, ctx)) return;
        Consumer<Drop> decorated = LootFunction.decorate(functions, out, ctx);
        int count = rolls.getInt(ctx) + (int) Math.floor(bonusRolls.getFloat(ctx) * ctx.luck());
        for (int i = 0; i < count; i++) pick(decorated, ctx);
    }

    private void pick(Consumer<Drop> out, LootContext ctx) {
        List<Choice> valid = new ArrayList<>();
        int total = 0;
        for (LootEntry entry : entries) {
            List<Choice> found = new ArrayList<>();
            entry.expand(ctx, found::add);
            for (Choice c : found) {
                int w = c.weight(ctx.luck());
                if (w > 0) {
                    valid.add(c);
                    total += w;
                }
            }
        }
        if (total == 0 || valid.isEmpty()) return;
        if (valid.size() == 1) {
            valid.getFirst().create(out, ctx);
            return;
        }
        int index = ctx.random().nextInt(total);
        for (Choice c : valid) {
            index -= c.weight(ctx.luck());
            if (index < 0) {
                c.create(out, ctx);
                return;
            }
        }
    }
}
