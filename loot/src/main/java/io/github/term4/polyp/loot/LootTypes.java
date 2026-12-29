package io.github.term4.polyp.loot;

import io.github.term4.polyp.loot.vanilla.VanillaLoot;
import net.minestom.server.coordinate.Point;
import net.minestom.server.entity.Entity;
import net.minestom.server.entity.damage.Damage;
import net.minestom.server.item.ItemStack;

import java.util.HashMap;
import java.util.Map;
import java.util.function.BiPredicate;
import java.util.function.Predicate;

/**
 * What a table's JSON may name, each id bound to code. An id no kind knows fails the load, so a table never rolls
 * with a part silently skipped.
 */
public final class LootTypes {

    public final Kind<NumberProvider> numbers = new Kind<>("number provider", "numbers");
    public final Kind<LootEntry> entries = new Kind<>("entry type", "entries");
    public final Kind<LootCondition> conditions = new Kind<>("condition", "conditions");
    public final Kind<LootFunction> functions = new Kind<>("function", "functions");
    /** Entity predicate fields ({@code type}, {@code flags}, ...). */
    public final Kind<BiPredicate<LootContext, Entity>> entityFields = new Kind<>("entity predicate field", "entityFields");
    /** {@code type_specific}'s {@code type}. */
    public final Kind<BiPredicate<LootContext, Entity>> entityKinds = new Kind<>("type_specific type", "entityKinds");
    public final Kind<Predicate<ItemStack>> itemFields = new Kind<>("item predicate field", "itemFields");
    /** An item predicate's {@code predicates} map. */
    public final Kind<Predicate<ItemStack>> itemChecks = new Kind<>("item sub-predicate", "itemChecks");
    public final Kind<BiPredicate<LootContext, Point>> locationFields = new Kind<>("location predicate field", "locationFields");
    public final Kind<BiPredicate<LootContext, Damage>> damageFields = new Kind<>("damage predicate field", "damageFields");

    /** Every vanilla 26.1 type the shipped tables use. */
    public static LootTypes vanilla() {
        LootTypes types = new LootTypes();
        VanillaLoot.register(types);
        return types;
    }

    public static final class Kind<T> {
        private final String what, field;
        private final Map<String, LootParser<? extends T>> parsers = new HashMap<>();

        private Kind(String what, String field) {
            this.what = what;
            this.field = field;
        }

        /** Replaces any parser already under {@code id}. */
        public Kind<T> register(String id, LootParser<? extends T> parser) {
            parsers.put(id, parser);
            return this;
        }

        public boolean has(String id) {
            return parsers.containsKey(id);
        }

        /** Throws naming the kind when {@code id} is unknown. */
        public LootParser<? extends T> parser(String id) {
            LootParser<? extends T> p = parsers.get(id);
            if (p == null) throw new LootException("unknown " + what + " '" + id + "' (register it on LootTypes." + field + ")");
            return p;
        }
    }
}
