package io.github.term4.polyp.mechanics.blocks;

import io.github.term4.polyp.testsupport.HeadlessServerTest;
import net.minestom.server.coordinate.BlockVec;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.coordinate.Vec;
import net.minestom.server.instance.block.Block;
import net.minestom.server.instance.block.BlockFace;
import net.minestom.server.instance.block.rule.BlockPlacementRule.PlacementState;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Our rails against 1.8's {@code BlockRailBase.Rail}, transcribed branch by branch, over random tangles of rails. */
class LegacyRailParityTest extends HeadlessServerTest {

    private static final String[] SHAPES = {"north_south", "east_west", "ascending_east", "ascending_west", "ascending_north",
            "ascending_south", "south_east", "south_west", "north_west", "north_east"};
    private static final Block[] KINDS = {Block.RAIL, Block.RAIL, Block.POWERED_RAIL, Block.DETECTOR_RAIL, Block.ACTIVATOR_RAIL};

    static final class World implements Block.Getter, Block.Setter {
        final Map<BlockVec, Block> blocks = new HashMap<>();
        @Override public Block getBlock(int x, int y, int z, Condition condition) { return blocks.getOrDefault(new BlockVec(x, y, z), Block.AIR); }
        @Override public void setBlock(int x, int y, int z, Block block) { blocks.put(new BlockVec(x, y, z), block); }
        Block get(BlockVec at) { return blocks.getOrDefault(at, Block.AIR); }

        /** World.setBlockState, flags 3: the neighbors hear of the OLD block. */
        void turned(BlockVec at, Block now) {
            Block old = blocks.put(at, now);
            if (now.equals(old) || !old.compare(Block.DETECTOR_RAIL)) return;
            for (BlockVec next : List.of(at.add(-1, 0, 0), at.add(1, 0, 0), at.add(0, -1, 0), at.add(0, 1, 0), at.add(0, 0, -1), at.add(0, 0, 1))) if (powerTold(next)) retold++;
        }

        /** BlockRail.onNeighborChangedInternal. */
        boolean powerTold(BlockVec at) {
            if (!get(at).compare(Block.RAIL)) return false;
            Rail rail = new Rail(this, at, get(at));
            if (rail.neighbors() != 3) return false;
            rail.turn(LegacyPower.at(this, at), false);
            return true;
        }

        int retold;
    }

    private static boolean rail(World w, BlockVec at) { return LegacyRailPlacement.isRail(w.get(at)); }

    private static final class Rail {
        final World world;
        final BlockVec pos;
        Block state;
        final boolean isPowered;
        final List<BlockVec> list = new ArrayList<>();

        Rail(World world, BlockVec pos, Block state) {
            this.world = world;
            this.pos = pos;
            this.state = state;
            this.isPowered = !state.compare(Block.RAIL);
            connect(state.getProperty("shape"));
        }

        void connect(String shape) {
            BlockVec n = pos.add(0, 0, -1), s = pos.add(0, 0, 1), w = pos.add(-1, 0, 0), e = pos.add(1, 0, 0);
            list.clear();
            switch (shape) {
                case "north_south" -> { list.add(n); list.add(s); }
                case "east_west" -> { list.add(w); list.add(e); }
                case "ascending_east" -> { list.add(w); list.add(e.add(0, 1, 0)); }
                case "ascending_west" -> { list.add(w.add(0, 1, 0)); list.add(e); }
                case "ascending_north" -> { list.add(n.add(0, 1, 0)); list.add(s); }
                case "ascending_south" -> { list.add(n); list.add(s.add(0, 1, 0)); }
                case "south_east" -> { list.add(e); list.add(s); }
                case "south_west" -> { list.add(w); list.add(s); }
                case "north_west" -> { list.add(w); list.add(n); }
                case "north_east" -> { list.add(e); list.add(n); }
                default -> throw new AssertionError(shape);
            }
        }

        void prune() {
            for (int i = 0; i < list.size(); ++i) {
                Rail rail = find(list.get(i));
                if (rail != null && rail.has(pos)) list.set(i, rail.pos);
                else list.remove(i--);
            }
        }

        Rail find(BlockVec at) {
            if (rail(world, at)) return new Rail(world, at, world.get(at));
            BlockVec up = at.add(0, 1, 0), down = at.add(0, -1, 0);
            if (rail(world, up)) return new Rail(world, up, world.get(up));
            return rail(world, down) ? new Rail(world, down, world.get(down)) : null;
        }

        int neighbors() {
            int i = 0;
            for (BlockVec side : List.of(pos.add(0, 0, -1), pos.add(0, 0, 1), pos.add(-1, 0, 0), pos.add(1, 0, 0))) if (find(side) != null) ++i;
            return i;
        }

        boolean has(BlockVec at) {
            for (BlockVec p : list) if (p.blockX() == at.blockX() && p.blockZ() == at.blockZ()) return true;
            return false;
        }

        boolean canConnect(Rail rail) { return has(rail.pos) || list.size() != 2; }

        String slope(String shape) {
            if (shape == "north_south") {
                if (rail(world, pos.add(0, 1, -1))) shape = "ascending_north";
                if (rail(world, pos.add(0, 1, 1))) shape = "ascending_south";
            }
            if (shape == "east_west") {
                if (rail(world, pos.add(1, 1, 0))) shape = "ascending_east";
                if (rail(world, pos.add(-1, 1, 0))) shape = "ascending_west";
            }
            return shape == null ? "north_south" : shape;
        }

        static String curve(String shape, boolean n, boolean s, boolean w, boolean e) {
            if (s && e && !n && !w) shape = "south_east";
            if (s && w && !n && !e) shape = "south_west";
            if (n && w && !s && !e) shape = "north_west";
            if (n && e && !s && !w) shape = "north_east";
            return shape;
        }

        void connectTo(Rail rail) {
            list.add(rail.pos);
            boolean n = has(pos.add(0, 0, -1)), s = has(pos.add(0, 0, 1)), w = has(pos.add(-1, 0, 0)), e = has(pos.add(1, 0, 0));
            String shape = null;
            if (n || s) shape = "north_south";
            if (w || e) shape = "east_west";
            if (!isPowered) shape = curve(shape, n, s, w, e);
            state = state.withProperty("shape", slope(shape));
            world.turned(pos, state);
        }

        boolean open(BlockVec at) {
            Rail rail = find(at);
            if (rail == null) return false;
            rail.prune();
            return rail.canConnect(this);
        }

        void place(boolean powered) { turn(powered, true); }

        void turn(boolean powered, boolean placing) {
            boolean n = open(pos.add(0, 0, -1)), s = open(pos.add(0, 0, 1)), w = open(pos.add(-1, 0, 0)), e = open(pos.add(1, 0, 0));
            String shape = null;
            if ((n || s) && !w && !e) shape = "north_south";
            if ((w || e) && !n && !s) shape = "east_west";
            if (!isPowered) shape = curve(shape, n, s, w, e);
            if (shape == null) {
                if (n || s) shape = "north_south";
                if (w || e) shape = "east_west";
                if (!isPowered && powered) {
                    if (s && e) shape = "south_east";
                    if (w && s) shape = "south_west";
                    if (e && n) shape = "north_east";
                    if (n && w) shape = "north_west";
                } else if (!isPowered) {
                    if (n && w) shape = "north_west";
                    if (e && n) shape = "north_east";
                    if (w && s) shape = "south_west";
                    if (s && e) shape = "south_east";
                }
            }
            shape = slope(shape);
            connect(shape);
            state = state.withProperty("shape", shape);
            if (!placing && world.get(pos).equals(state)) return;
            world.turned(pos, state);
            for (BlockVec end : List.copyOf(list)) {
                Rail rail = find(end);
                if (rail == null) continue;
                rail.prune();
                if (rail.canConnect(this)) rail.connectTo(this);
            }
        }
    }

    @Test
    void tangles() {
        Random random = new Random(18);
        BlockVec at = new BlockVec(0, 64, 0);
        int retold = 0;
        for (int i = 0; i < 60_000; i++) {
            World ours = new World();
            double share = 0.15 + random.nextDouble() * 0.5;
            for (int x = -2; x <= 2; x++) for (int y = 62; y <= 66; y++) for (int z = -2; z <= 2; z++) {
                if (random.nextDouble() < share) ours.setBlock(x, y, z, KINDS[random.nextInt(5)].withProperty("shape", SHAPES[random.nextInt(random.nextBoolean() ? 6 : 10) % 6]));
            }
            ours.blocks.replaceAll((p, b) -> b.compare(Block.RAIL) ? b.withProperty("shape", SHAPES[random.nextInt(10)]) : b);
            ours.blocks.remove(at);
            World theirs = new World();
            theirs.blocks.putAll(ours.blocks);
            Block placing = KINDS[random.nextInt(5)];

            Block placed = placing.withProperty("shape", "north_south");
            theirs.blocks.put(at, placed);
            boolean powered = random.nextInt(3) == 0;
            if (powered) for (World world : List.of(ours, theirs)) world.blocks.put(at.add(0, 1, 0), Block.REDSTONE_BLOCK);
            new Rail(theirs, at, placed).place(powered);

            ours.blocks.put(at, new LegacyRailPlacement().place(new PlacementState(ours, placing, BlockFace.TOP, at, new Vec(0.5), new Pos(0, 64, 0, 90, 0), null, false), null));
            assertEquals(theirs.blocks, ours.blocks, "tangle " + i);

            // the same tangle under a rail that lay there already, as its power comes on
            Block laid = Block.RAIL.withProperty("shape", SHAPES[random.nextInt(10)]);
            for (World world : List.of(ours, theirs)) {
                world.blocks.put(at, laid);
                world.blocks.put(at.add(0, 1, 0), Block.REDSTONE_BLOCK);
            }
            theirs.powerTold(at);
            ours.blocks.putAll(LegacyRailPlacement.turned(ours, List.of(at)));
            assertEquals(theirs.blocks, ours.blocks, "powered tangle " + i);
            retold += theirs.retold;
        }
        assertTrue(retold > 1000, "detector rails told " + retold);
    }
}
