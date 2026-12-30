package io.github.term4.polyp.mechanics.blocks;

import io.github.term4.polyp.MechanicsKeys;
import io.github.term4.polyp.MechanicsProfile;
import io.github.term4.polyp.mechanics.blocks.BlocksConfig.Placement;
import io.github.term4.polyp.platform.clientmods.Capability;
import io.github.term4.polyp.presets.vanilla18.Blocks;
import io.github.term4.polyp.testsupport.FakePlayer;
import io.github.term4.polyp.testsupport.HeadlessServerTest;
import io.github.term4.polyp.world.MechanicsWorld;
import net.minestom.server.MinecraftServer;
import net.minestom.server.coordinate.BlockVec;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.coordinate.Vec;
import net.minestom.server.instance.InstanceContainer;
import net.minestom.server.instance.InstanceContainer;
import net.minestom.server.instance.block.Block;
import net.minestom.server.instance.block.BlockFace;
import net.minestom.server.instance.block.rule.BlockPlacementRule.PlacementState;
import net.minestom.server.instance.block.rule.BlockPlacementRule.UpdateState;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

class LegacyPlacementTest extends HeadlessServerTest {

    private static final BlockVec AT = new BlockVec(8, 80, 8);
    private static InstanceContainer world;
    private static BlocksSystem blocks;

    @BeforeAll
    static void world() {
        blocks = BlocksSystem.install(polyp);
        world = flatInstance(MechanicsProfile.builder().set(MechanicsKeys.BLOCKS, Blocks.config()).build());
        world.loadChunk(0, 0).join();
    }

    @AfterEach
    void clear() { clearAll(); }

    private static void clearAll() {
        for (int x = -2; x <= 2; x++) for (int y = -2; y <= 2; y++) for (int z = -2; z <= 2; z++) world.setBlock(AT.add(x, y, z), Block.AIR);
    }

    private static Block place(Block block, BlockFace side, Pos player, double cursorY) {
        return MinecraftServer.getBlockManager().getBlockPlacementRule(block)
                .blockPlace(new PlacementState(world, block, side, AT, new Vec(0.5, cursorY, 0.5), player, null, false));
    }

    private static Block place(Block block, BlockFace side, float yaw) { return place(block, side, new Pos(8.5, 80, 11, yaw, 0), 0.5); }

    private static Block place(Block block, BlockFace side) { return place(block, side, 0); }

    private static Block updated(BlockVec at) {
        Block block = world.getBlock(at);
        if (block.air()) return block; // the block change beside it already took it
        return MinecraftServer.getBlockManager().getBlockPlacementRule(block).blockUpdate(new UpdateState(world, at, block, BlockFace.TOP));
    }

    private static void around(Block block, BlockFace... sides) { for (BlockFace side : sides) world.setBlock(AT.relative(side), block); }

    private static void lands(Block want, Block got) {
        assertNotNull(got, want + " was refused");
        assertEquals(want.name(), got.name());
        want.properties().forEach((name, value) -> assertEquals(value, got.getProperty(name), got + " " + name));
    }

    @Test
    void eraPerFamily() {
        assertEquals(Placement.LEGACY, blocks.placement(MechanicsWorld.of(world), Block.VINE));
        assertEquals(Placement.MODERN, blocks.placement(MechanicsWorld.of(instance), Block.VINE));
        assertEquals(Placement.MODERN, blocks.placement(MechanicsWorld.of(world), Block.OAK_STAIRS));
    }

    @Test
    void asksForPredictions() {
        assertEquals(Set.of(Capability.LEGACY_CHESTS, Capability.LEGACY_RAILS, Capability.LEGACY_FACING, Capability.LEGACY_ATTACH,
                Capability.LEGACY_GROUND), blocks.predictions(MechanicsWorld.of(world)));
        assertEquals(Set.of(), blocks.predictions(MechanicsWorld.of(instance)));
    }

    @Test
    void loneRail() {
        assertNull(place(Block.RAIL, BlockFace.TOP));
        around(Block.STONE, BlockFace.BOTTOM);
        lands(Block.RAIL.withProperty("shape", "north_south"), place(Block.RAIL, BlockFace.TOP, 90));
        for (Block no : new Block[]{Block.GLASS, Block.STONE_SLAB, Block.TNT, Block.OAK_LEAVES, Block.SNOW.withProperty("layers", "8")}) {
            around(no, BlockFace.BOTTOM);
            assertNull(place(Block.RAIL, BlockFace.TOP), no.name());
        }
        for (Block yes : new Block[]{Block.HOPPER, Block.STONE_SLAB.withProperty("type", "top"), Block.SOUL_SAND, Block.OAK_STAIRS.withProperty("half", "top")}) {
            around(yes, BlockFace.BOTTOM);
            assertNotNull(place(Block.RAIL, BlockFace.TOP), yes.name());
        }
    }

    @Test
    void railTurnsNeighbor() {
        around(Block.STONE, BlockFace.BOTTOM);
        around(Block.RAIL, BlockFace.EAST);
        lands(Block.RAIL.withProperty("shape", "east_west"), place(Block.RAIL, BlockFace.TOP));
        lands(Block.RAIL.withProperty("shape", "east_west"), world.getBlock(AT.relative(BlockFace.EAST)));
    }

    /** Rails north, south and east of one at AT. */
    private static void junction() {
        for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) world.setBlock(AT.add(x, -1, z), Block.STONE);
        around(Block.RAIL, BlockFace.NORTH, BlockFace.SOUTH);
        around(Block.RAIL.withProperty("shape", "east_west"), BlockFace.EAST);
        world.setBlock(AT, place(Block.RAIL, BlockFace.TOP));
        curves("south_east");
    }

    private static void curves(String shape) { assertEquals(shape, world.getBlock(AT).getProperty("shape")); }

    private static Block lever(String powered) { return Block.LEVER.withProperties(Map.of("face", "floor", "facing", "north", "powered", powered)); }

    private static Block onWall(String powered) { return Block.LEVER.withProperties(Map.of("face", "wall", "facing", "west", "powered", powered)); }

    @Test
    void leverFlipsJunction() {
        junction();
        around(Block.STONE, BlockFace.WEST);
        curves("south_east");
        around(lever("false"), BlockFace.WEST);
        curves("south_east");
        around(lever("true"), BlockFace.WEST);
        curves("north_east");
        around(lever("false"), BlockFace.WEST);
        curves("south_east");
        around(lever("true"), BlockFace.WEST);
        around(Block.AIR, BlockFace.WEST);
        curves("south_east");
    }

    @Test
    void newBlockGoesUnheard() {
        for (Block source : new Block[]{Block.REDSTONE_BLOCK, Block.REDSTONE_TORCH}) {
            junction();
            around(source, BlockFace.WEST);
            curves("south_east");
            world.setBlock(AT.add(0, 1, 0), lever("false"));
            world.setBlock(AT.add(0, 1, 0), Block.AIR); // the next change beside the rail
            curves("north_east");
            around(Block.AIR, BlockFace.WEST);
            curves("south_east");
            clearAll();
        }
    }

    @Test
    void powerThroughBlock() {
        junction();
        around(Block.STONE, BlockFace.WEST);
        world.setBlock(AT.add(-2, 0, 0), onWall("false"));
        world.setBlock(AT.add(-2, 0, 0), onWall("true"));
        curves("north_east");
        world.setBlock(AT.add(-2, 0, 0), Block.AIR);
        curves("south_east");
        world.setBlock(AT.add(0, -2, 0), Block.REDSTONE_TORCH);
        curves("north_east");
    }

    @Test
    void mapSourceRemoved() {
        InstanceContainer loaded = MinecraftServer.getInstanceManager().createInstanceContainer();
        loaded.setGenerator(unit -> {
            unit.modifier().fillHeight(63, 64, Block.STONE);
            unit.modifier().setAll((x, y, z) -> y == 64 && x == 8 && (z == 7 || z == 9) ? Block.RAIL
                    : y != 64 || z != 8 ? y == 63 ? Block.STONE : Block.AIR
                    : x == 7 ? Block.REDSTONE_BLOCK : x == 8 ? Block.RAIL.withProperty("shape", "north_east")
                    : x == 9 ? Block.RAIL.withProperty("shape", "east_west") : Block.AIR);
        });
        loaded.loadChunk(0, 0).join();
        var chunk = loaded.getChunk(0, 0);
        chunk.lockReadLock(); // the copy asserts it
        InstanceContainer copied = loaded.copy();
        chunk.unlockReadLock();
        MinecraftServer.getInstanceManager().registerInstance(copied);
        for (InstanceContainer map : new InstanceContainer[]{loaded, copied}) {
            polyp.profiles().setWorld(MechanicsWorld.of(map), MechanicsProfile.builder().set(MechanicsKeys.BLOCKS, Blocks.config()).build());
            map.setBlock(7, 64, 8, Block.AIR);
            assertEquals("south_east", map.getBlock(8, 64, 8).getProperty("shape"));
            MinecraftServer.getInstanceManager().unregisterInstance(map);
        }
    }

    /** A rail set at the junction's side turns the detector rail between them. */
    @Test
    void detectorTurnWakesJunction() {
        junction();
        around(Block.AIR, BlockFace.EAST);
        around(Block.DETECTOR_RAIL, BlockFace.EAST);
        world.setBlock(AT, Block.RAIL.withProperty("shape", "north_east"));
        BlockVec beyond = AT.add(2, 0, 0);
        world.setBlock(beyond.add(0, -1, 0), Block.STONE);
        world.setBlock(beyond, MinecraftServer.getBlockManager().getBlockPlacementRule(Block.RAIL)
                .blockPlace(new PlacementState(world, Block.RAIL, BlockFace.TOP, beyond, new Vec(0.5), new Pos(8.5, 80, 11), null, false)));
        assertEquals("east_west", world.getBlock(AT.relative(BlockFace.EAST)).getProperty("shape"));
        curves("south_east");
    }

    @Test
    void powerSources() {
        for (Block on : new Block[]{Block.STONE_BUTTON.withProperties(Map.of("face", "floor", "powered", "true")), Block.STONE_PRESSURE_PLATE.withProperty("powered", "true"),
                Block.LIGHT_WEIGHTED_PRESSURE_PLATE.withProperty("power", "3"), Block.REDSTONE_WIRE.withProperty("power", "1"), Block.REDSTONE_TORCH, Block.REDSTONE_BLOCK,
                Block.REPEATER.withProperties(Map.of("facing", "west", "powered", "true"))}) assertEquals(true, powers(on), on.name());
        for (Block off : new Block[]{Block.REDSTONE_TORCH.withProperty("lit", "false"), Block.STONE_BUTTON, Block.REDSTONE_WIRE, Block.STONE,
                Block.REPEATER.withProperties(Map.of("facing", "east", "powered", "true")), Block.REDSTONE_WALL_TORCH.withProperty("facing", "west")})
            assertEquals(false, powers(off), off.name());
    }

    private static boolean powers(Block west) {
        LegacyRailParityTest.World cell = new LegacyRailParityTest.World();
        cell.setBlock(-1, 64, 0, west);
        return LegacyPower.at(cell, new BlockVec(0, 64, 0));
    }

    @Test
    void placedPowered() {
        junction();
        world.setBlock(AT, Block.AIR);
        around(Block.REDSTONE_BLOCK, BlockFace.WEST);
        lands(Block.RAIL.withProperty("shape", "north_east"), place(Block.RAIL, BlockFace.TOP));
    }

    @Test
    void slopeFallsWithItsStep() {
        around(Block.STONE, BlockFace.BOTTOM, BlockFace.EAST);
        world.setBlock(AT, Block.RAIL.withProperty("shape", "ascending_east"));
        lands(world.getBlock(AT), updated(AT));
        around(Block.AIR, BlockFace.EAST);
        assertEquals(Block.AIR, updated(AT));
    }

    @Test
    void facesByStanding() {
        for (Block block : new Block[]{Block.PISTON, Block.STICKY_PISTON, Block.DISPENSER, Block.DROPPER}) {
            lands(block.withProperty("facing", "up"), place(block, BlockFace.TOP, new Pos(8.5, 80.5, 9.5, 180, 0), 0));
            lands(block.withProperty("facing", "south"), place(block, BlockFace.TOP, new Pos(8.5, 80, 9.5, 180, 90), 0));
            lands(block.withProperty("facing", "down"), place(block, BlockFace.TOP, new Pos(8.5, 78, 9.5, 180, 0), 0));
            lands(block.withProperty("facing", "south"), place(block, BlockFace.TOP, new Pos(8.5, 82, 10, 180, 0), 0));
            // measured from the corner: 1.9 west of it is near, 2 east is not
            lands(block.withProperty("facing", "up"), place(block, BlockFace.TOP, new Pos(6.1, 82, 8.5, 270, 0), 0));
            lands(block.withProperty("facing", "east"), place(block, BlockFace.TOP, new Pos(10, 82, 8.5, 90, 0), 0));
        }
    }

    @Test
    void torches() {
        assertNull(place(Block.TORCH, BlockFace.TOP));
        around(Block.STONE, BlockFace.NORTH, BlockFace.EAST);
        lands(Block.WALL_TORCH.withProperty("facing", "west"), place(Block.TORCH, BlockFace.WEST));
        // the first that holds: north has no block behind it, nor has east
        lands(Block.WALL_TORCH.withProperty("facing", "south"), place(Block.TORCH, BlockFace.TOP));
        lands(Block.REDSTONE_WALL_TORCH.withProperty("facing", "south"), place(Block.REDSTONE_TORCH, BlockFace.BOTTOM));
        around(Block.GLASS, BlockFace.NORTH, BlockFace.EAST, BlockFace.BOTTOM);
        lands(Block.TORCH, place(Block.TORCH, BlockFace.WEST));
        around(Block.REDSTONE_BLOCK, BlockFace.NORTH);
        lands(Block.WALL_TORCH.withProperty("facing", "south"), place(Block.TORCH, BlockFace.SOUTH));
        around(Block.ICE, BlockFace.BOTTOM);
        around(Block.AIR, BlockFace.NORTH);
        assertNull(place(Block.TORCH, BlockFace.TOP));
    }

    @Test
    void ladders() {
        around(Block.STONE, BlockFace.SOUTH, BlockFace.WEST);
        lands(Block.LADDER.withProperty("facing", "east"), place(Block.LADDER, BlockFace.EAST));
        lands(Block.LADDER.withProperty("facing", "north"), place(Block.LADDER, BlockFace.TOP));
        around(Block.GLOWSTONE, BlockFace.SOUTH, BlockFace.WEST);
        assertNull(place(Block.LADDER, BlockFace.EAST));
        around(Block.REDSTONE_BLOCK, BlockFace.SOUTH);
        assertNull(place(Block.LADDER, BlockFace.NORTH));
    }

    @Test
    void buttonsAndLevers() {
        around(Block.STONE, BlockFace.BOTTOM, BlockFace.TOP);
        Map<String, String> floor = Map.of("face", "floor", "facing", "north"), ceiling = Map.of("face", "ceiling", "facing", "north");
        lands(Block.STONE_BUTTON.withProperties(floor), place(Block.STONE_BUTTON, BlockFace.TOP, 90));
        lands(Block.OAK_BUTTON.withProperties(ceiling), place(Block.OAK_BUTTON, BlockFace.BOTTOM, 90));
        lands(Block.LEVER.withProperties(floor), place(Block.LEVER, BlockFace.TOP, 0));
        lands(Block.LEVER.withProperties(Map.of("face", "ceiling", "facing", "west")), place(Block.LEVER, BlockFace.BOTTOM, 270));
        assertNull(place(Block.STONE_BUTTON, BlockFace.NORTH));
        assertNull(place(Block.LEVER, BlockFace.NORTH));
        around(Block.GLOWSTONE, BlockFace.SOUTH);
        assertNull(place(Block.LEVER, BlockFace.NORTH));
        around(Block.STONE, BlockFace.SOUTH);
        lands(Block.LEVER.withProperties(Map.of("face", "wall", "facing", "north")), place(Block.LEVER, BlockFace.NORTH));
        lands(Block.TRIPWIRE_HOOK.withProperty("facing", "north"), place(Block.TRIPWIRE_HOOK, BlockFace.NORTH));
        assertNull(place(Block.TRIPWIRE_HOOK, BlockFace.TOP));
    }

    @Test
    void signsAndHeads() {
        around(Block.GLASS, BlockFace.TOP, BlockFace.BOTTOM, BlockFace.SOUTH);
        lands(Block.OAK_SIGN.withProperty("rotation", "8"), place(Block.OAK_SIGN, BlockFace.TOP));
        lands(Block.DARK_OAK_WALL_SIGN.withProperty("facing", "north"), place(Block.DARK_OAK_SIGN, BlockFace.NORTH));
        lands(Block.PLAYER_HEAD.withProperty("rotation", "4"), place(Block.PLAYER_HEAD, BlockFace.TOP, 90));
        lands(Block.WITHER_SKELETON_WALL_SKULL.withProperty("facing", "north"), place(Block.WITHER_SKELETON_SKULL, BlockFace.NORTH));
        assertNull(place(Block.OAK_SIGN, BlockFace.BOTTOM));
        assertNull(place(Block.PLAYER_HEAD, BlockFace.BOTTOM));
        around(Block.TORCH, BlockFace.BOTTOM);
        assertNull(place(Block.OAK_SIGN, BlockFace.TOP));
        assertNull(place(Block.PLAYER_HEAD, BlockFace.TOP));
    }

    @Test
    void vines() {
        around(Block.OAK_LEAVES, BlockFace.SOUTH);
        world.setBlock(AT, Block.VINE.withProperty("west", "true"));
        lands(Block.VINE.withProperty("south", "true"), place(Block.VINE, BlockFace.NORTH));
        assertNull(place(Block.VINE, BlockFace.TOP));
        around(Block.STONE, BlockFace.TOP);
        lands(Block.VINE.withProperty("up", "true"), place(Block.VINE, BlockFace.TOP));
        assertNull(place(Block.VINE, BlockFace.BOTTOM));

        around(Block.AIR, BlockFace.TOP);
        world.setBlock(AT, Block.VINE.withProperties(Map.of("south", "true", "west", "true")));
        lands(Block.VINE.withProperty("south", "true"), updated(AT));
        around(Block.AIR, BlockFace.SOUTH);
        assertEquals(Block.AIR, updated(AT));
        world.setBlock(AT.add(-1, 1, 0), Block.STONE);
        around(Block.VINE.withProperty("west", "true"), BlockFace.TOP);
        world.setBlock(AT, Block.VINE.withProperty("west", "true"));
        lands(Block.VINE.withProperty("west", "true"), updated(AT));
    }

    @Test
    void grounded() {
        around(Block.STONE, BlockFace.SOUTH);
        lands(Block.IRON_TRAPDOOR.withProperties(Map.of("facing", "north", "half", "top")), place(Block.IRON_TRAPDOOR, BlockFace.NORTH, new Pos(8, 80, 8, 90, 0), 0.7));
        assertNull(place(Block.OAK_TRAPDOOR, BlockFace.WEST));
        for (Block no : new Block[]{Block.OAK_FENCE_GATE, Block.PUMPKIN, Block.CARVED_PUMPKIN, Block.RED_BED}) assertNull(place(no, BlockFace.NORTH), no.name());
        around(Block.STONE, BlockFace.BOTTOM);
        assertNull(place(Block.OAK_TRAPDOOR, BlockFace.TOP));
        assertNotNull(place(Block.OAK_FENCE_GATE, BlockFace.NORTH));
        assertNotNull(place(Block.JACK_O_LANTERN, BlockFace.NORTH));
        assertNull(place(Block.RED_BED, BlockFace.TOP));
        world.setBlock(AT.add(0, -1, 1), Block.STONE);
        assertNotNull(place(Block.RED_BED, BlockFace.TOP));
        assertNull(place(Block.RED_BED, BlockFace.NORTH));
        around(Block.GLASS, BlockFace.BOTTOM);
        assertNotNull(place(Block.OAK_FENCE_GATE, BlockFace.TOP));
        assertNull(place(Block.PUMPKIN, BlockFace.TOP));
    }

    @Test
    void mapDecorStays() {
        around(Block.GLOWSTONE, BlockFace.SOUTH);
        world.setBlock(AT, Block.LADDER.withProperty("facing", "north"));
        lands(world.getBlock(AT), updated(AT));
        world.setBlock(AT, Block.OAK_TRAPDOOR);
        around(Block.AIR, BlockFace.SOUTH);
        lands(world.getBlock(AT), updated(AT));
        world.setBlock(AT, Block.LADDER.withProperty("facing", "north"));
        assertEquals(Block.AIR, updated(AT));
    }
}
