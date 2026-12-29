package io.github.term4.polyp.loot;

import com.google.gson.JsonElement;

@FunctionalInterface
public interface LootParser<T> {
    T parse(JsonElement json, LootReader reader);
}
