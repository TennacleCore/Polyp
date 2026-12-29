package io.github.term4.polyp.loot;

import io.github.term4.polyp.world.MechanicsWorld;
import net.kyori.adventure.key.Key;
import net.minestom.server.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.function.Consumer;
import java.util.random.RandomGenerator;

/** One roll's inputs. */
public final class LootContext {

    private final LootTables tables;
    private final Map<LootParam<?>, Object> params;
    private final Map<Key, List<ItemStack>> dynamic;
    private final @Nullable MechanicsWorld world;
    private final RandomGenerator random;
    private final float luck;
    private final Set<Object> visiting = Collections.newSetFromMap(new IdentityHashMap<>());

    private LootContext(Builder b) {
        this.tables = b.tables;
        this.params = Map.copyOf(b.params);
        this.dynamic = Map.copyOf(b.dynamic);
        this.world = b.world;
        this.random = b.random;
        this.luck = b.luck;
    }

    public static Builder builder(LootTables tables) {
        return new Builder(tables);
    }

    public LootTables tables() {
        return tables;
    }

    @SuppressWarnings("unchecked")
    public <T> @Nullable T get(LootParam<T> param) {
        return (T) params.get(param);
    }

    public boolean has(LootParam<?> param) {
        return params.containsKey(param);
    }

    public @Nullable MechanicsWorld world() {
        return world;
    }

    public RandomGenerator random() {
        return random;
    }

    public float luck() {
        return luck;
    }

    /** A {@code dynamic} entry's items, such as a shulker box's {@code minecraft:contents}. */
    public void dynamic(Key name, Consumer<Drop> out) {
        for (ItemStack stack : dynamic.getOrDefault(name, List.of())) out.accept(new Drop(stack, stack.amount()));
    }

    /** False when {@code element} is already being rolled: a table or reference that loops. */
    boolean enter(Object element) {
        return visiting.add(element);
    }

    void leave(Object element) {
        visiting.remove(element);
    }

    public static final class Builder {
        private final LootTables tables;
        private final Map<LootParam<?>, Object> params = new HashMap<>();
        private final Map<Key, List<ItemStack>> dynamic = new HashMap<>();
        private @Nullable MechanicsWorld world;
        private RandomGenerator random = new Random();
        private float luck;

        private Builder(LootTables tables) {
            this.tables = tables;
        }

        /** A null value leaves the param unset. */
        public <T> Builder with(LootParam<T> param, @Nullable T value) {
            if (value != null) params.put(param, value);
            return this;
        }

        public Builder dynamic(Key name, List<ItemStack> items) {
            dynamic.put(name, new ArrayList<>(items));
            return this;
        }

        public Builder world(@Nullable MechanicsWorld world) {
            this.world = world;
            return this;
        }

        public Builder random(RandomGenerator random) {
            this.random = random;
            return this;
        }

        /** Vanilla's {@code withOptionalRandomSeed}: 0 keeps the builder's random. */
        public Builder seed(long seed) {
            if (seed != 0) this.random = new Random(seed);
            return this;
        }

        public Builder luck(float luck) {
            this.luck = luck;
            return this;
        }

        public LootContext build() {
            return new LootContext(this);
        }
    }
}
