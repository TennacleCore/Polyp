package io.github.term4.polyp.loot;

import net.kyori.adventure.key.Key;
import net.minestom.server.component.DataComponentMap;
import net.minestom.server.coordinate.Point;
import net.minestom.server.entity.Entity;
import net.minestom.server.entity.Player;
import net.minestom.server.entity.damage.Damage;
import net.minestom.server.instance.block.Block;
import net.minestom.server.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/** A typed value a roll may be given, named as vanilla's {@code LootContextParams}. */
public record LootParam<T>(Key key) {

    public static final LootParam<Entity> THIS_ENTITY = of("this_entity");
    public static final LootParam<Entity> ATTACKING_ENTITY = of("attacking_entity");
    public static final LootParam<Entity> DIRECT_ATTACKING_ENTITY = of("direct_attacking_entity");
    public static final LootParam<Player> LAST_DAMAGE_PLAYER = of("last_damage_player");
    public static final LootParam<Entity> TARGET_ENTITY = of("target_entity");
    public static final LootParam<Entity> INTERACTING_ENTITY = of("interacting_entity");
    public static final LootParam<Damage> DAMAGE_SOURCE = of("damage_source");
    public static final LootParam<Point> ORIGIN = of("origin");
    public static final LootParam<ItemStack> TOOL = of("tool");
    public static final LootParam<Block> BLOCK_STATE = of("block_state");
    /** What {@code copy_components} with source {@code block_entity} reads. */
    public static final LootParam<DataComponentMap> BLOCK_ENTITY = of("block_entity");
    public static final LootParam<Float> EXPLOSION_RADIUS = of("explosion_radius");
    /** Not vanilla: the bobber's open-water check, which {@code type_specific} {@code fishing_hook} reads. */
    public static final LootParam<Boolean> IN_OPEN_WATER = new LootParam<>(Key.key("polyp", "in_open_water"));

    private static <T> LootParam<T> of(String name) {
        return new LootParam<>(Key.key(name));
    }

    /** An {@code entity} field's value ({@code LootContext.EntityTarget}). */
    public static @Nullable LootParam<? extends Entity> entity(String target) {
        return switch (target) {
            case "this" -> THIS_ENTITY;
            case "attacker" -> ATTACKING_ENTITY;
            case "direct_attacker" -> DIRECT_ATTACKING_ENTITY;
            case "attacking_player" -> LAST_DAMAGE_PLAYER;
            case "target_entity" -> TARGET_ENTITY;
            case "interacting_entity" -> INTERACTING_ENTITY;
            default -> null;
        };
    }
}
