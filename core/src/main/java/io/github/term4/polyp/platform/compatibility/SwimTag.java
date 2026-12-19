package io.github.term4.polyp.platform.compatibility;

import net.minestom.server.MinecraftServer;
import net.minestom.server.network.packet.server.common.TagsPacket;
import net.minestom.server.registry.Registries;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;

/**
 * The 26.4+ swim lever: a play-state tags packet whose {@code minecraft:swimmable} holds what vanilla's does or nothing. The client
 * swaps a registry's tags whole, and Via fills in any registry a tags packet lacks with only its new tags, so this
 * is the full packet with one tag changed, never the fluid registry alone.
 */
final class SwimTag {

    static final String FLUID_REGISTRY = "minecraft:fluid";
    static final String SWIMMABLE = "minecraft:swimmable";

    private SwimTag() {}

    static @NotNull TagsPacket packet(boolean swimmable) {
        TagsPacket all = Registries.tagsPacket(MinecraftServer.getRegistries());
        if (swimmable) return all;
        List<TagsPacket.Registry> registries = new ArrayList<>(all.registries().size());
        for (TagsPacket.Registry registry : all.registries()) {
            registries.add(registry.registry().equals(FLUID_REGISTRY) ? emptied(registry) : registry);
        }
        return new TagsPacket(registries);
    }

    private static TagsPacket.Registry emptied(TagsPacket.Registry fluids) {
        List<TagsPacket.Tag> tags = new ArrayList<>(fluids.tags().size() + 1);
        for (TagsPacket.Tag tag : fluids.tags()) if (!tag.identifier().equals(SWIMMABLE)) tags.add(tag);
        tags.add(new TagsPacket.Tag(SWIMMABLE, new int[0]));
        return new TagsPacket.Registry(fluids.registry(), tags);
    }
}
