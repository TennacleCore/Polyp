package io.github.term4.polyp.loot;

import net.kyori.adventure.key.Key;
import net.minestom.server.item.ItemStack;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.random.RandomGenerator;

public record LootTable(List<LootPool> pools, List<LootFunction> functions) {

    private static final Logger LOGGER = LoggerFactory.getLogger(LootTable.class);

    public static final LootTable EMPTY = new LootTable(List.of(), List.of());

    /** A table by id, resolved at roll time, or one written inline. */
    public record Ref(@Nullable Key id, @Nullable LootTable inline) {
        public LootTable resolve(LootContext ctx) {
            return inline != null ? inline : ctx.tables().get(id);
        }
    }

    /** Before stack splitting; what a nested table hands its parent. */
    public void rollRaw(LootContext ctx, Consumer<Drop> out) {
        if (!ctx.enter(this)) {
            LOGGER.warn("Detected infinite loop in loot tables");
            return;
        }
        try {
            Consumer<Drop> decorated = LootFunction.decorate(functions, out, ctx);
            for (LootPool pool : pools) pool.roll(decorated, ctx);
        } finally {
            ctx.leave(this);
        }
    }

    /** {@code getRandomItems}: stacks past their max size come out split. */
    public List<ItemStack> roll(LootContext ctx) {
        List<ItemStack> out = new ArrayList<>();
        rollRaw(ctx, drop -> {
            if (drop.isEmpty()) return;
            ItemStack stack = drop.item();
            int max = stack.maxStackSize();
            for (int left = drop.count(); left > 0; left -= max) out.add(stack.withAmount(Math.min(max, left)));
        });
        return out;
    }

    /** {@code fill}: the rolled stacks split and scattered over {@code slots}' empty slots, in place. */
    public void fill(ItemStack[] slots, LootContext ctx) {
        List<ItemStack> items = roll(ctx);
        RandomGenerator random = ctx.random();
        List<Integer> free = new ArrayList<>();
        for (int i = 0; i < slots.length; i++) if (slots[i] == null || slots[i].isAir()) free.add(i);
        shuffle(free, random);
        shuffleAndSplit(items, free.size(), random);
        for (ItemStack stack : items) {
            if (free.isEmpty()) {
                LOGGER.warn("Tried to over-fill a container");
                return;
            }
            slots[free.removeLast()] = stack;
        }
    }

    private static void shuffleAndSplit(List<ItemStack> result, int slots, RandomGenerator random) {
        List<ItemStack> splittable = new ArrayList<>();
        result.removeIf(stack -> {
            if (stack.amount() <= 1) return false;
            splittable.add(stack);
            return true;
        });
        while (slots - result.size() - splittable.size() > 0 && !splittable.isEmpty()) {
            ItemStack stack = splittable.remove(splittable.size() == 1 ? 0 : random.nextInt(splittable.size()));
            int half = stack.amount() / 2;
            int take = half <= 1 ? 1 : random.nextInt(half) + 1;
            ItemStack copy = stack.withAmount(take), rest = stack.withAmount(stack.amount() - take);
            if (rest.amount() > 1 && random.nextBoolean()) splittable.add(rest);
            else result.add(rest);
            if (copy.amount() > 1 && random.nextBoolean()) splittable.add(copy);
            else result.add(copy);
        }
        result.addAll(splittable);
        shuffle(result, random);
    }

    // Util.shuffle
    static <T> void shuffle(List<T> list, RandomGenerator random) {
        for (int i = list.size(); i > 1; i--) {
            int swap = random.nextInt(i);
            list.set(i - 1, list.set(swap, list.get(i - 1)));
        }
    }
}
