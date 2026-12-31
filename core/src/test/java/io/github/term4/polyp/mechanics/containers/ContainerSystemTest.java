package io.github.term4.polyp.mechanics.containers;

import io.github.term4.polyp.MechanicsKeys;
import io.github.term4.polyp.MechanicsProfile;
import io.github.term4.polyp.api.event.container.ContainerInsertEvent;
import io.github.term4.polyp.api.event.container.ContainerOpenEvent;
import io.github.term4.polyp.api.event.item.ItemSpawnEvent;
import io.github.term4.polyp.entity.DroppedItemEntity;
import net.minestom.server.event.player.PlayerBlockPlaceEvent;
import io.github.term4.polyp.config.FieldValue;
import io.github.term4.polyp.presets.vanilla18.Containers;
import io.github.term4.polyp.testsupport.FakePlayer;
import io.github.term4.polyp.testsupport.HeadlessServerTest;
import io.github.term4.polyp.world.MechanicsWorld;
import net.minestom.server.component.DataComponents;
import net.minestom.server.MinecraftServer;
import net.minestom.server.coordinate.BlockVec;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.coordinate.Vec;
import net.minestom.server.entity.Entity;
import net.minestom.server.entity.GameMode;
import net.minestom.server.entity.PlayerHand;
import net.minestom.server.event.Event;
import net.minestom.server.event.EventDispatcher;
import net.minestom.server.event.EventListener;
import net.minestom.server.event.EventNode;
import net.minestom.server.event.inventory.InventoryPreClickEvent;
import net.minestom.server.event.player.PlayerBlockBreakEvent;
import net.minestom.server.event.player.PlayerBlockInteractEvent;
import net.minestom.server.instance.block.Block;
import net.minestom.server.instance.InstanceContainer;
import net.minestom.server.instance.block.BlockFace;
import net.minestom.server.inventory.AbstractInventory;
import net.minestom.server.inventory.Inventory;
import net.minestom.server.inventory.PlayerInventory;
import net.minestom.server.inventory.click.Click;
import net.minestom.server.item.ItemStack;
import net.minestom.server.item.Material;
import net.minestom.server.network.packet.server.play.BlockActionPacket;
import net.minestom.server.network.packet.server.play.OpenWindowPacket;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** A chest opens on its own contents, keeps them between windows, pairs, and spills on break; the rest is kinds. */
class ContainerSystemTest extends HeadlessServerTest {

    private static final int Y = 64, Z = 700;
    private static ContainerSystem containers;
    private static MechanicsWorld world;

    @BeforeAll
    static void install() {
        containers = ContainerSystem.install(polyp, Containers.config());
        world = MechanicsWorld.of(instance);
        for (int cx = 0; cx <= 4; cx++) instance.loadChunk(cx, Z >> 4).join();
    }

    private static PlayerBlockInteractEvent click(FakePlayer p, BlockVec pos) {
        var e = new PlayerBlockInteractEvent(p.player, PlayerHand.MAIN, instance, instance.getBlock(pos), pos,
                new Vec(0.5, 0.5, 0.5), BlockFace.NORTH);
        EventDispatcher.call(e);
        return e;
    }

    private static Inventory window(FakePlayer p) {
        return (Inventory) p.player.getOpenInventory();
    }

    private static String key(BlockVec pos) {
        return "block:" + pos.blockX() + "," + pos.blockY() + "," + pos.blockZ();
    }

    @Test
    void aChestKeepsItsContents() {
        BlockVec pos = new BlockVec(10, Y, Z);
        FakePlayer p = FakePlayer.connect(instance, new Pos(10.5, Y, Z + 2.5), "ChestOpener");
        try {
            instance.setBlock(pos, Block.CHEST.withProperty("facing", "north"));
            assertTrue(click(p, pos).isBlockingItemUse(), "the click is the chest's");
            Inventory first = window(p);
            assertNotNull(first);
            assertEquals(27, first.getSize());
            assertEquals(1, p.sent(OpenWindowPacket.class).size());
            assertEquals(1, p.sent(BlockActionPacket.class).size(), "the lid goes up");

            first.setItemStack(4, ItemStack.of(Material.DIAMOND, 3));
            assertEquals(3, containers.contents(world, key(pos))[4].amount(), "written through to the world's store");

            p.player.closeInventory();
            assertNull(p.player.getOpenInventory());
            click(p, pos);
            Inventory second = window(p);
            assertTrue(second != first, "a closed window is gone; the contents are not");
            assertEquals(Material.DIAMOND, second.getItemStack(4).material());

            second.setItemStack(4, ItemStack.AIR);
            assertNull(containers.contents(world, key(pos)), "an emptied chest holds no entry");
        } finally {
            p.player.closeInventory();
            instance.setBlock(pos, Block.AIR);
            p.player.remove();
        }
    }

    @Test
    void offNothingOpens() {
        BlockVec pos = new BlockVec(12, Y, Z);
        FakePlayer p = FakePlayer.connect(instance, new Pos(12.5, Y, Z + 2.5), "ChestRefused");
        try {
            instance.setBlock(pos, Block.CHEST);
            polyp.profiles().setInstance(instance, MechanicsKeys.CONTAINERS, Containers.config().toBuilder().enabled(false).build());
            assertFalse(click(p, pos).isBlockingItemUse());
            assertNull(p.player.getOpenInventory());
        } finally {
            polyp.profiles().setInstance(instance, MechanicsKeys.CONTAINERS, null);
            instance.setBlock(pos, Block.AIR);
            p.player.remove();
        }
    }

    @Test
    void sneakingWithAnItemPlaces() {
        BlockVec pos = new BlockVec(14, Y, Z);
        FakePlayer p = FakePlayer.connect(instance, new Pos(14.5, Y, Z + 2.5), "SneakPlacer");
        try {
            instance.setBlock(pos, Block.CHEST);
            p.player.setItemInMainHand(ItemStack.of(Material.STONE));
            p.player.setSneaking(true);
            assertFalse(click(p, pos).isBlockingItemUse(), "vanilla: a sneaked click with an item places");
            assertNull(p.player.getOpenInventory());
        } finally {
            instance.setBlock(pos, Block.AIR);
            p.player.remove();
        }
    }

    @Test
    void aPairIsOneWindow() {
        BlockVec left = new BlockVec(20, Y, Z), right = new BlockVec(21, Y, Z);
        FakePlayer p = FakePlayer.connect(instance, new Pos(20.5, Y, Z + 2.5), "PairOpener");
        try {
            // facing north: the left half's partner sits east of it
            instance.setBlock(left, Block.CHEST.withProperties(Map.of("facing", "north", "type", "left")));
            instance.setBlock(right, Block.CHEST.withProperties(Map.of("facing", "north", "type", "right")));
            click(p, right);
            Inventory window = window(p);
            assertEquals(54, window.getSize());
            assertEquals(2, p.sent(BlockActionPacket.class).size(), "both lids");

            window.setItemStack(3, ItemStack.of(Material.APPLE));  // the upper rows: the west half
            window.setItemStack(30, ItemStack.of(Material.BREAD)); // the lower rows: the east half
            assertEquals(Material.APPLE, containers.contents(world, key(left))[3].material());
            assertEquals(Material.BREAD, containers.contents(world, key(right))[3].material());
        } finally {
            p.player.closeInventory();
            instance.setBlock(left, Block.AIR);
            instance.setBlock(right, Block.AIR);
            p.player.remove();
        }
    }

    /** The modern order: the right half on top, whichever way the pair faces. */
    @Test
    void modernPairPutsTheRightHalfOnTop() {
        InstanceContainer modern = flatInstance(MechanicsProfile.builder()
                .set(MechanicsKeys.CONTAINERS, io.github.term4.polyp.presets.vanilla.Containers.config()).build());
        modern.loadChunk(1, Z >> 4).join();
        BlockVec left = new BlockVec(24, Y, Z), right = new BlockVec(25, Y, Z);
        FakePlayer p = FakePlayer.connect(modern, new Pos(24.5, Y, Z + 2.5), "ModernPair");
        try {
            modern.setBlock(left, Block.CHEST.withProperties(Map.of("facing", "north", "type", "left")));
            modern.setBlock(right, Block.CHEST.withProperties(Map.of("facing", "north", "type", "right")));
            var e = new PlayerBlockInteractEvent(p.player, PlayerHand.MAIN, modern, modern.getBlock(left), left,
                    new Vec(0.5, 0.5, 0.5), BlockFace.NORTH);
            EventDispatcher.call(e);
            Inventory window = window(p);
            window.setItemStack(0, ItemStack.of(Material.APPLE));
            assertEquals(Material.APPLE, containers.contents(MechanicsWorld.of(modern), key(right))[0].material(),
                    "the upper rows are the right half's");
        } finally {
            p.player.closeInventory();
            p.player.remove();
        }
    }

    @Test
    void creativeCloneTakesAFullStack() {
        BlockVec pos = new BlockVec(60, Y, Z);
        FakePlayer p = FakePlayer.connect(instance, new Pos(60.5, Y, Z + 2.5), "Cloner");
        try {
            p.player.setGameMode(GameMode.CREATIVE);
            instance.setBlock(pos, Block.CHEST);
            click(p, pos);
            Inventory window = window(p);
            window.setItemStack(4, ItemStack.of(Material.DIAMOND, 3));
            assertTrue(window.middleClick(p.player, 4));
            assertEquals(64, p.player.getInventory().getCursorItem().amount(), "a full stack, the slot untouched");
            assertEquals(3, window.getItemStack(4).amount());
            assertFalse(window.middleClick(p.player, 4), "a held cursor clones nothing");
        } finally {
            p.player.closeInventory();
            instance.setBlock(pos, Block.AIR);
            p.player.remove();
        }
    }

    @Test
    void cloneDragFillsEachSlot() {
        BlockVec pos = new BlockVec(64, Y, Z);
        FakePlayer p = FakePlayer.connect(instance, new Pos(64.5, Y, Z + 2.5), "CloneDragger");
        try {
            p.player.setGameMode(GameMode.CREATIVE);
            instance.setBlock(pos, Block.CHEST);
            click(p, pos);
            Inventory window = window(p);
            window.setItemStack(2, ItemStack.of(Material.DIAMOND, 10));
            p.player.getInventory().setCursorItem(ItemStack.of(Material.DIAMOND, 1));
            assertTrue(window.dragging(p.player, List.of(1, 2, 3), 10));
            assertEquals(64, window.getItemStack(1).amount());
            assertEquals(64, window.getItemStack(2).amount(), "topped up, not stacked past a stack");
            assertEquals(64, window.getItemStack(3).amount());
            assertTrue(p.player.getInventory().getCursorItem().isAir(), "the clone drag spends the cursor");
        } finally {
            p.player.closeInventory();
            instance.setBlock(pos, Block.AIR);
            p.player.remove();
        }
    }

    @Test
    void breakingScattersAndForgets() {
        BlockVec pos = new BlockVec(30, Y, Z);
        FakePlayer p = FakePlayer.connect(instance, new Pos(30.5, Y, Z + 2.5), "ChestBreaker");
        List<Entity> spawned = new CopyOnWriteArrayList<>();
        EventNode<Event> count = EventNode.all("count-drops");
        count.addListener(ItemSpawnEvent.class, e -> spawned.add(e.item()));
        MinecraftServer.getGlobalEventHandler().addChild(count);
        try {
            instance.setBlock(pos, Block.CHEST);
            click(p, pos);
            window(p).setItemStack(0, ItemStack.of(Material.IRON_INGOT));
            window(p).setItemStack(26, ItemStack.of(Material.GOLD_INGOT));
            p.player.closeInventory();

            EventDispatcher.call(new PlayerBlockBreakEvent(p.player, instance, Block.CHEST, Block.AIR, pos, BlockFace.TOP));
            MinecraftServer.getSchedulerManager().processTickEnd();
            assertEquals(2, spawned.size(), "each stack scatters");
            assertNull(containers.contents(world, key(pos)));
        } finally {
            MinecraftServer.getGlobalEventHandler().removeChild(count);
            spawned.forEach(Entity::remove); // other classes count the shared instance's items
            instance.setBlock(pos, Block.AIR);
            p.player.remove();
        }
    }

    /** Player.remove pulls the viewer with no close event, so the window would stay listed and be handed on. */
    @Test
    void disconnectDropsTheWindow() {
        BlockVec pos = new BlockVec(34, Y, Z);
        FakePlayer leaver = FakePlayer.connect(instance, new Pos(34.5, Y, Z + 2.5), "ChestLeaver");
        FakePlayer next = FakePlayer.connect(instance, new Pos(34.5, Y, Z + 3.5), "ChestNext");
        try {
            instance.setBlock(pos, Block.CHEST);
            click(leaver, pos);
            Inventory abandoned = window(leaver);
            leaver.player.remove();

            click(next, pos);
            assertNotSame(abandoned, window(next), "a fresh window, not the leaver's");
        } finally {
            instance.setBlock(pos, Block.AIR);
            leaver.player.remove();
            next.player.remove();
        }
    }

    @Test
    void anEnderChestIsTheOpeners() {
        BlockVec pos = new BlockVec(40, Y, Z);
        FakePlayer p = FakePlayer.connect(instance, new Pos(40.5, Y, Z + 2.5), "EnderOwner");
        try {
            instance.setBlock(pos, Block.ENDER_CHEST);
            click(p, pos);
            window(p).setItemStack(0, ItemStack.of(Material.EMERALD));
            p.player.closeInventory();
            assertEquals(Material.EMERALD, containers.contents(world, "player:EnderOwner")[0].material());

            EventDispatcher.call(new PlayerBlockBreakEvent(p.player, instance, Block.ENDER_CHEST, Block.AIR, pos, BlockFace.TOP));
            MinecraftServer.getSchedulerManager().processTickEnd();
            assertNotNull(containers.contents(world, "player:EnderOwner"), "KEEP: the contents outlive the block");
        } finally {
            instance.setBlock(pos, Block.AIR);
            p.player.remove();
        }
    }

    @Test
    void aDeclaredBlockFillsOnce() {
        BlockVec pos = new BlockVec(50, Y, Z);
        FakePlayer p = FakePlayer.connect(instance, new Pos(50.5, Y, Z + 2.5), "DirtOpener");
        AtomicInteger fills = new AtomicInteger();
        try {
            instance.setBlock(pos, Block.DIRT);
            containers.declare(world, pos, ContainerTypeConfig.builder()
                    .fill((ctx, slots) -> {
                        fills.incrementAndGet();
                        return new ItemStack[]{ItemStack.of(Material.COOKIE, 8)};
                    })
                    .build());
            assertTrue(click(p, pos).isBlockingItemUse(), "a declared dirt block is a chest");
            assertEquals(8, window(p).getItemStack(0).amount(), "filled on first open");
            p.player.closeInventory();
            click(p, pos);
            assertEquals(1, fills.get(), "and only then");
            window(p).setItemStack(0, ItemStack.AIR);
            p.player.closeInventory();
            click(p, pos);
            assertTrue(window(p).getItemStack(0).isAir(), "an emptied container stays empty");
            assertEquals(1, fills.get());
        } finally {
            p.player.closeInventory();
            containers.undeclare(world, pos);
            instance.setBlock(pos, Block.AIR);
            p.player.remove();
        }
    }
    @Test
    void anOpeningCanBeRefused() {
        BlockVec pos = new BlockVec(44, Y, Z);
        FakePlayer p = FakePlayer.connect(instance, new Pos(44.5, Y, Z + 2.5), "ChestRefused");
        var refuse = EventListener.of(ContainerOpenEvent.class,
                e -> { if (e.getPlayer() == p.player) e.setCancelled(true); });
        MinecraftServer.getGlobalEventHandler().addListener(refuse);
        try {
            instance.setBlock(pos, Block.CHEST.withProperty("facing", "north"));
            assertTrue(click(p, pos).isBlockingItemUse(), "the click is still spent");
            assertNull(p.player.getOpenInventory(), "nothing opens");
        } finally {
            MinecraftServer.getGlobalEventHandler().removeListener(refuse);
            instance.setBlock(pos, Block.AIR);
            p.player.remove();
        }
    }

    @Test
    void anItemCanBeRefused() {
        BlockVec pos = new BlockVec(70, Y, Z);
        FakePlayer p = FakePlayer.connect(instance, new Pos(70.5, Y, Z + 2.5), "ChestGuard");
        var refuse = EventListener.of(ContainerInsertEvent.class, e -> {
            if (e.getPlayer() == p.player && e.item().material() == Material.SHEARS) e.setCancelled(true);
        });
        MinecraftServer.getGlobalEventHandler().addListener(refuse);
        try {
            instance.setBlock(pos, Block.CHEST.withProperty("facing", "north"));
            click(p, pos);
            PlayerInventory inv = p.player.getInventory();
            inv.setItemStack(0, ItemStack.of(Material.SHEARS));
            inv.setItemStack(1, ItemStack.of(Material.STICK));
            assertTrue(preClick(inv, p, new Click.LeftShift(0)).isCancelled(), "shifted in from the player's half");
            assertFalse(preClick(inv, p, new Click.LeftShift(1)).isCancelled());
            assertTrue(preClick(window(p), p, new Click.HotbarSwap(0, 5)).isCancelled(), "a number key over a chest slot");
            inv.setCursorItem(ItemStack.of(Material.SHEARS));
            assertTrue(preClick(window(p), p, new Click.Left(3)).isCancelled(), "put down off the cursor");
            assertFalse(preClick(inv, p, new Click.Left(9)).isCancelled(), "the player's own half is theirs");
        } finally {
            p.player.getInventory().setCursorItem(ItemStack.AIR);
            p.player.closeInventory();
            MinecraftServer.getGlobalEventHandler().removeListener(refuse);
            instance.setBlock(pos, Block.AIR);
            p.player.remove();
        }
    }

    @Test
    void shulkersRefuseShulkers() {
        BlockVec box = new BlockVec(78, Y, Z), chest = new BlockVec(82, Y, Z);
        FakePlayer p = FakePlayer.connect(instance, new Pos(80.5, Y, Z + 2.5), "ShulkerNest");
        try {
            instance.setBlock(box, Block.SHULKER_BOX);
            containers.declare(world, box, ContainerTypeConfig.builder().nesting(0).build());
            instance.setBlock(chest, Block.CHEST.withProperty("facing", "north"));
            PlayerInventory inv = p.player.getInventory();
            ItemStack packed = ItemStack.of(Material.RED_SHULKER_BOX)
                    .with(DataComponents.CONTAINER, List.of(ItemStack.of(Material.STICK)));
            click(p, box);
            inv.setCursorItem(ItemStack.of(Material.SHULKER_BOX));
            assertTrue(preClick(window(p), p, new Click.Left(0)).isCancelled(), "an empty one");
            inv.setCursorItem(packed);
            assertTrue(preClick(window(p), p, new Click.Left(0)).isCancelled(), "a packed one");
            inv.setCursorItem(ItemStack.of(Material.STICK));
            assertFalse(preClick(window(p), p, new Click.Left(0)).isCancelled());
            inv.setCursorItem(ItemStack.AIR);
            p.player.closeInventory();
            click(p, chest);
            inv.setCursorItem(packed);
            assertFalse(preClick(window(p), p, new Click.Left(0)).isCancelled(), "a chest takes one");
        } finally {
            p.player.getInventory().setCursorItem(ItemStack.AIR);
            p.player.closeInventory();
            containers.undeclare(world, box);
            instance.setBlock(box, Block.AIR);
            instance.setBlock(chest, Block.AIR);
            p.player.remove();
        }
    }

    @Test
    void shulkerKeepsContents() {
        BlockVec pos = new BlockVec(86, Y, Z);
        FakePlayer p = FakePlayer.connect(instance, new Pos(86.5, Y, Z + 2.5), "ShulkerKeeper");
        try {
            containers.declare(world, pos, io.github.term4.polyp.presets.vanilla.Containers.config().typeConfig(Block.BLUE_SHULKER_BOX));
            p.player.setItemInMainHand(ItemStack.of(Material.BLUE_SHULKER_BOX)
                    .with(DataComponents.CONTAINER, List.of(ItemStack.of(Material.STICK), ItemStack.of(Material.DIAMOND, 3))));
            EventDispatcher.call(new PlayerBlockPlaceEvent(p.player, instance, Block.BLUE_SHULKER_BOX, BlockFace.TOP,
                    pos, new Pos(0.5, 1, 0.5), PlayerHand.MAIN));
            instance.setBlock(pos, Block.BLUE_SHULKER_BOX);
            MinecraftServer.getSchedulerManager().processTickEnd();
            ItemStack[] placed = containers.contents(world, key(pos));
            assertNotNull(placed);
            assertEquals(Material.DIAMOND, placed[1].material());

            // a drop rule whose end-of-tick task runs before the system's
            EventDispatcher.call(new PlayerBlockBreakEvent(p.player, instance, Block.BLUE_SHULKER_BOX, Block.AIR, pos, BlockFace.TOP));
            var drop = DroppedItemEntity.spawn(world, pos.add(0.5, 0.5, 0.5).asPos(), Vec.ZERO,
                    ItemStack.of(Material.BLUE_SHULKER_BOX), null, 10, ItemSpawnEvent.Cause.BLOCK_DROP, p.player);
            MinecraftServer.getSchedulerManager().processTickEnd();
            assertNotNull(drop);
            List<ItemStack> packed = drop.getItemStack().get(DataComponents.CONTAINER);
            assertNotNull(packed);
            assertEquals(3, packed.get(1).amount());
            assertNull(containers.contents(world, key(pos)));
            drop.remove();
        } finally {
            instance.setBlock(pos, Block.AIR);
            p.player.remove();
        }
    }

    @Test
    void modernShulkersNestNothing() {
        var shulker = io.github.term4.polyp.presets.vanilla.Containers.config().typeConfig(Block.SHULKER_BOX);
        assertNotNull(shulker);
        assertEquals(0, FieldValue.resolve(shulker.nesting, null, Integer.MAX_VALUE));
    }

    private static InventoryPreClickEvent preClick(AbstractInventory inventory, FakePlayer p, Click click) {
        InventoryPreClickEvent e = new InventoryPreClickEvent(inventory, p.player, click);
        EventDispatcher.call(e);
        return e;
    }

    @Test
    void setAndInsertReachAnOpenWindow() {
        BlockVec pos = new BlockVec(54, Y, Z);
        FakePlayer p = FakePlayer.connect(instance, new Pos(54.5, Y, Z + 2.5), "ChestFiller");
        try {
            instance.setBlock(pos, Block.CHEST.withProperty("facing", "north"));
            assertEquals(key(pos), containers.keyAt(world, pos, p.player));
            containers.set(world, key(pos), 0, 27, ItemStack.of(Material.IRON_INGOT, 60));
            ItemStack left = containers.insert(world, key(pos), 27, ItemStack.of(Material.IRON_INGOT, 10));
            assertTrue(left.isAir());
            assertEquals(64, containers.contents(world, key(pos))[0].amount(), "onto the like stack first");
            assertEquals(6, containers.contents(world, key(pos))[1].amount(), "then the first empty slot");

            click(p, pos);
            containers.set(world, key(pos), 2, 27, ItemStack.of(Material.GOLD_INGOT, 3));
            assertEquals(Material.GOLD_INGOT, window(p).getItemStack(2).material(), "live in the open window");
            assertEquals(3, containers.contents(world, key(pos))[2].amount());
        } finally {
            p.player.closeInventory();
            containers.restore(world, key(pos), new ItemStack[0]);
            instance.setBlock(pos, Block.AIR);
            p.player.remove();
        }
    }
}
