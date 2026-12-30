package io.github.term4.polyp.mechanics.blocks;

import net.minestom.server.coordinate.Point;
import net.minestom.server.instance.block.Block;
import net.minestom.server.instance.block.BlockFace;
import net.minestom.server.instance.block.rule.BlockPlacementRule;
import net.minestom.server.instance.block.rule.BlockPlacementRule.PlacementState;
import net.minestom.server.instance.block.rule.BlockPlacementRule.UpdateState;
import net.minestom.server.utils.Direction;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Locale;

/** What hangs on another block: 1.8 tries the clicked side, and only torches and ladders look for one more. */
final class LegacyAttachPlacement implements LegacyPlacement {

    private static final List<BlockFace> AROUND = List.of(BlockFace.NORTH, BlockFace.EAST, BlockFace.SOUTH, BlockFace.WEST);

    private enum Kind {
        TORCH, LADDER, BUTTON, LEVER, HOOK, SIGN, HEAD, VINE;

        static @Nullable Kind of(String name) {
            if (name.endsWith("torch")) return TORCH;
            if (name.endsWith("_button")) return BUTTON;
            if (name.endsWith("_sign")) return name.endsWith("hanging_sign") ? null : SIGN;
            if (name.endsWith("_head") || name.endsWith("_skull")) return name.equals("piston_head") ? null : HEAD;
            return switch (name) {
                case "ladder" -> LADDER;
                case "lever" -> LEVER;
                case "tripwire_hook" -> HOOK;
                case "vine" -> VINE;
                default -> null;
            };
        }
    }

    static boolean has(String name) { return Kind.of(name) != null; }

    @Override
    public boolean allows(Block.Getter world, Point at, BlockFace side, float yaw, Block placing) {
        return side(world, at, side, Kind.of(LegacySupport.name(placing))) != null;
    }

    /** The side of its support the block lands on. */
    private static @Nullable BlockFace side(Block.Getter world, Point at, BlockFace clicked, Kind kind) {
        if (holds(world, at, clicked, kind)) return clicked;
        if (kind != Kind.TORCH && kind != Kind.LADDER) return null;
        for (BlockFace side : AROUND) if (holds(world, at, side, kind)) return side;
        return holds(world, at, BlockFace.TOP, kind) ? BlockFace.TOP : null;
    }

    private static boolean holds(Block.Getter world, Point at, BlockFace side, Kind kind) {
        Block support = world.getBlock(at.relative(side.getOppositeFace()));
        boolean wall = side.toDirection().horizontal();
        return switch (kind) {
            case TORCH -> wall ? LegacySupport.cube(support) : side == BlockFace.TOP && holdsTorch(support);
            case LADDER, HOOK -> wall && LegacySupport.unpoweredCube(support);
            case BUTTON, LEVER -> side == BlockFace.TOP ? LegacySupport.top(support) : LegacySupport.unpoweredCube(support);
            case SIGN, HEAD -> side != BlockFace.BOTTOM && support.solid();
            // clicked from above it wants a ceiling, not a floor
            case VINE -> wall ? holdsVine(support) : side == BlockFace.TOP && holdsVine(world.getBlock(at.add(0, 1, 0)));
        };
    }

    private static boolean holdsTorch(Block below) {
        String name = LegacySupport.name(below);
        return LegacySupport.top(below) || name.endsWith("_fence") || name.endsWith("glass") || name.endsWith("_wall");
    }

    private static boolean holdsVine(Block block) { return LegacySupport.whole(block) && block.solid(); }

    @Override
    public Block place(PlacementState state, @Nullable BlockPlacementRule modern) {
        Block block = state.block();
        Kind kind = Kind.of(LegacySupport.name(block));
        BlockFace clicked = state.blockFace() != null ? state.blockFace() : BlockFace.TOP;
        BlockFace side = side(state.instance(), state.placePosition(), clicked, kind);
        if (kind == Kind.VINE) return vine(state, side);

        float yaw = LegacyPlacement.yaw(state);
        boolean wall = side.toDirection().horizontal();
        Block placed = switch (kind) {
            case TORCH -> wall ? facing(onWall(block), side) : block;
            case SIGN -> wall ? facing(onWall(block), side) : block.withProperty("rotation", sixteenth(yaw + 180));
            case HEAD -> wall ? facing(onWall(block), side) : block.withProperty("rotation", sixteenth(yaw));
            case BUTTON -> attached(block, side, BlockFace.NORTH);
            case LEVER -> attached(block, side, LegacyChestPlacement.horizontal(yaw).normalZ() != 0 ? BlockFace.NORTH : BlockFace.WEST);
            default -> facing(block, side);
        };
        // the app's rule still says what the item brings along, and whether a hook has its wire
        Block app = modern == null ? null : modern.blockPlace(new PlacementState(state.instance(), block, side, state.placePosition(),
                state.cursorPosition(), state.playerPosition(), state.usedItemStack(), state.isPlayerShifting()));
        if (app != null && kind == Kind.HOOK) placed = placed.withProperty("attached", app.getProperty("attached"));
        Block data = app != null ? app : block;
        return LegacyPlacement.waterlogged(state, placed.withNbt(data.nbt()).withHandler(data.handler()));
    }

    private static Block facing(Block block, BlockFace side) {
        return block.withProperty("facing", side.name().toLowerCase(Locale.ROOT));
    }

    // 1.8 has one floor and one ceiling button, and a lever there only along one axis or the other
    private static Block attached(Block block, BlockFace side, BlockFace lying) {
        if (side.toDirection().horizontal()) return facing(block.withProperty("face", "wall"), side);
        return facing(block.withProperty("face", side == BlockFace.TOP ? "floor" : "ceiling"), lying);
    }

    private static String sixteenth(float yaw) {
        return String.valueOf((int) Math.floor(yaw * 16.0F / 360.0F + 0.5) & 15);
    }

    /** {@code oak_sign} to {@code oak_wall_sign}. */
    private static Block onWall(Block block) {
        String name = LegacySupport.name(block);
        if (name.contains("wall_")) return block;
        int last = name.lastIndexOf('_') + 1;
        Block wall = Block.fromKey("minecraft:" + name.substring(0, last) + "wall_" + name.substring(last));
        return block.getProperty("lit") != null ? wall.withProperty("lit", block.getProperty("lit")) : wall;
    }

    private static Block vine(PlacementState state, BlockFace side) {
        boolean wall = side.toDirection().horizontal();
        Block vine = wall ? state.block().withProperty(side.getOppositeFace().name().toLowerCase(Locale.ROOT), "true") : state.block();
        // 1.8 draws the top under any whole block by itself
        boolean up = !wall || LegacySupport.cube(state.instance().getBlock(state.placePosition().add(0, 1, 0)));
        return vine.withProperty("up", String.valueOf(up));
    }

    @Override
    public @Nullable Block update(UpdateState state, @Nullable BlockPlacementRule modern) {
        Block block = state.currentBlock();
        Kind kind = Kind.of(LegacySupport.name(block));
        if (kind == Kind.HEAD) return block;
        if (kind == Kind.VINE) return grown(state);
        BlockFace side = sideOf(block);
        boolean whole = state.instance().getBlock(state.blockPosition().relative(side.getOppositeFace())).collisionShape().isFaceFull(side);
        // a map can hang things 1.8 would not: they stay up while anything is behind them
        if (!whole && !holds(state.instance(), state.blockPosition(), side, kind)) return null;
        // the app's hook rule drops a hook off a face it finds short
        return kind == Kind.HOOK && whole && modern != null ? modern.blockUpdate(state) : block;
    }

    private static BlockFace sideOf(Block block) {
        String face = block.getProperty("face"), facing = block.getProperty("facing");
        if ("floor".equals(face) || facing == null) return BlockFace.TOP;
        return "ceiling".equals(face) ? BlockFace.BOTTOM : BlockFace.valueOf(facing.toUpperCase(Locale.ROOT));
    }

    /** {@code BlockVine.recheckGrownSides}: a side holds on to its wall or to the same side of the vine above. */
    private static @Nullable Block grown(UpdateState state) {
        Block vine = state.currentBlock();
        Block above = state.instance().getBlock(state.blockPosition().add(0, 1, 0));
        boolean any = false;
        for (Direction side : Direction.HORIZONTAL) {
            String name = side.name().toLowerCase(Locale.ROOT);
            if (!"true".equals(vine.getProperty(name))) continue;
            Block wall = state.instance().getBlock(state.blockPosition().add(side.normalX(), 0, side.normalZ()));
            if (holdsVine(wall) || above.compare(Block.VINE) && "true".equals(above.getProperty(name))) any = true;
            else vine = vine.withProperty(name, "false");
        }
        if ("true".equals(vine.getProperty("up"))) {
            if (holdsVine(above)) any = true;
            else vine = vine.withProperty("up", "false");
        }
        return any ? vine : null;
    }
}
