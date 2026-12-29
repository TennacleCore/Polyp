package io.github.term4.polyp.loot;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.kyori.adventure.key.Key;
import net.minestom.server.item.ItemStack;
import net.minestom.server.item.Material;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;

/** What {@code furnace_smelt} turns an item into; Minestom carries no recipes, so the app's datapack supplies them. */
@FunctionalInterface
public interface Smelting {

    Smelting NONE = material -> null;

    @Nullable ItemStack smelt(Material input);

    /** A table filled from {@code minecraft:smelting} recipe JSON. */
    final class Recipes implements Smelting {
        private final Map<Material, ItemStack> results = new HashMap<>();

        /** Ignores any recipe that isn't {@code minecraft:smelting}. */
        public void add(JsonElement json, LootReader reader) {
            JsonObject o = LootReader.object(json);
            if (!LootReader.key(LootReader.string(o, "type", "")).equals(Key.key("minecraft:smelting"))) return;
            JsonObject result = LootReader.object(LootReader.require(o, "result"));
            ItemStack out = ItemStack.of(reader.material(LootReader.string(result, "id", "")),
                    result.has("count") ? result.get("count").getAsInt() : 1);
            for (Key key : reader.items(LootReader.require(o, "ingredient")).keys()) {
                Material in = Material.fromKey(key);
                if (in != null) results.put(in, out);
            }
        }

        @Override public @Nullable ItemStack smelt(Material input) {
            return results.get(input);
        }
    }
}
