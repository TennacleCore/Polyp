package io.github.term4.polyp.loot;

import io.github.term4.polyp.mechanics.containers.ContainerFill;
import io.github.term4.polyp.mechanics.fishing.FishLoot;
import io.github.term4.polyp.mechanics.mobs.MobDrops;
import io.github.term4.polyp.mechanics.mobs.MobEntity;
import io.github.term4.polyp.vri.BlockDrops;
import io.github.term4.polyp.world.MechanicsWorld;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.nbt.CompoundBinaryTag;
import net.minestom.server.entity.Entity;
import net.minestom.server.entity.LivingEntity;
import net.minestom.server.entity.attribute.Attribute;
import net.minestom.server.instance.block.Block;
import net.minestom.server.item.ItemStack;
import net.minestom.server.item.Material;
import org.jetbrains.annotations.Nullable;

import java.util.function.Function;

/** Tables behind Polyp's loot hooks, each filling the context vanilla's own caller does. */
public final class LootHooks {

    private LootHooks() {}

    /** {@code FishingHook.retrieve}. */
    public static FishLoot fishing(LootTables tables, Key table) {
        return (c, random) -> {
            Entity angler = c.angler();
            LootContext ctx = LootContext.builder(tables).random(random).luck(c.luck() + luck(angler))
                    .world(c.bobber().getInstance() == null ? null : MechanicsWorld.of(c.bobber()))
                    .with(LootParam.ORIGIN, c.bobber().getPosition())
                    .with(LootParam.TOOL, rod(angler))
                    .with(LootParam.THIS_ENTITY, c.bobber())
                    .with(LootParam.IN_OPEN_WATER, c.openWater())
                    .build();
            return tables.get(table).roll(ctx);
        };
    }

    /** Each mob's {@code minecraft:entities/<type>}. */
    public static MobDrops mobs(LootTables tables) {
        return mobs(tables, mob -> Key.key("minecraft", "entities/" + mob.getEntityType().key().value()));
    }

    /** {@code LivingEntity.dropFromLootTable}. */
    public static MobDrops mobs(LootTables tables, Function<MobEntity, Key> table) {
        return (death, random) -> {
            MobEntity mob = death.mob();
            var damage = mob.getLastDamageSource();
            LootContext ctx = LootContext.builder(tables).random(random).luck(luck(death.player()))
                    .world(mob.getInstance() == null ? null : MechanicsWorld.of(mob))
                    .with(LootParam.THIS_ENTITY, mob)
                    .with(LootParam.ORIGIN, mob.getPosition())
                    .with(LootParam.DAMAGE_SOURCE, damage)
                    .with(LootParam.ATTACKING_ENTITY, damage != null && damage.getAttacker() != null ? damage.getAttacker() : death.killer())
                    .with(LootParam.DIRECT_ATTACKING_ENTITY, damage != null ? damage.getSource() : null)
                    .with(LootParam.LAST_DAMAGE_PLAYER, death.player())
                    .build();
            return tables.get(table.apply(mob)).roll(ctx);
        };
    }

    /** Correct-tool gate, then {@link #blocks(LootTables)}. */
    public static BlockDrops.DropRule vanillaBlocks(LootTables tables) {
        return BlockDrops.chain(BlockDrops.REQUIRE_CORRECT_TOOL, blocks(tables));
    }

    /** {@link #vanillaBlocks} with 1.8's own drops where they differed. */
    public static BlockDrops.DropRule vanilla18Blocks(LootTables tables) {
        return BlockDrops.chain(BlockDrops.REQUIRE_CORRECT_TOOL, LegacyBlockDrops.rule(tables), blocks(tables));
    }

    /** Each block's {@code minecraft:blocks/<id>}; null for a block with no table, so a chain can go on. */
    public static BlockDrops.DropRule blocks(LootTables tables) {
        return blocks(tables, block -> table(tables, block));
    }

    // Blocks.wallVariant: a wall block with no table of its own uses its standing block's
    private static Key table(LootTables tables, Block block) {
        String id = block.key().value();
        Key own = Key.key("minecraft", "blocks/" + id);
        if (tables.find(own) != null || !id.contains("wall_")) return own;
        return Key.key("minecraft", "blocks/" + id.replaceFirst("wall_", ""));
    }

    /** {@code Block.getDrops}. */
    public static BlockDrops.DropRule blocks(LootTables tables, Function<Block, Key> table) {
        return drop -> {
            LootTable found = tables.find(table.apply(drop.block()));
            if (found == null) return null;
            LootContext ctx = LootContext.builder(tables)
                    .world(drop.world())
                    .with(LootParam.BLOCK_STATE, drop.block())
                    .with(LootParam.ORIGIN, drop.pos() == null ? null : drop.pos().add(0.5, 0.5, 0.5))
                    .with(LootParam.TOOL, drop.tool())
                    .with(LootParam.THIS_ENTITY, drop.player())
                    .build();
            return found.roll(ctx);
        };
    }

    /**
     * A loot chest as vanilla marks one: the block's {@code LootTable} and {@code LootTableSeed} tags, rolled when
     * it is first opened or broken. A container without the tag fills empty, so a crafted chest is never loot.
     */
    public static ContainerFill containers(LootTables tables) {
        return (c, slots) -> {
            CompoundBinaryTag nbt = c.block().nbt();
            if (nbt == null || !nbt.keySet().contains("LootTable")) return null;
            LootContext ctx = LootContext.builder(tables).seed(nbt.getLong("LootTableSeed")).luck(luck(c.viewer()))
                    .world(c.world())
                    .with(LootParam.ORIGIN, c.pos().add(0.5, 0.5, 0.5))
                    .with(LootParam.THIS_ENTITY, c.viewer())
                    .build();
            ItemStack[] out = new ItemStack[slots];
            tables.get(Key.key(nbt.getString("LootTable"))).fill(out, ctx);
            for (int i = 0; i < out.length; i++) if (out[i] == null) out[i] = ItemStack.AIR;
            return out;
        };
    }

    private static float luck(@Nullable Entity entity) {
        return entity instanceof LivingEntity living ? (float) living.getAttributeValue(Attribute.LUCK) : 0;
    }

    // FishingHook: the hand that holds the rod
    private static @Nullable ItemStack rod(@Nullable Entity angler) {
        if (!(angler instanceof LivingEntity living)) return null;
        ItemStack main = living.getItemInMainHand();
        return main.material() == Material.FISHING_ROD ? main : living.getItemInOffHand();
    }
}
